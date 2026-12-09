-- FreeSail M2 / migration 06: ingest rules (duplicates, look-alikes, drafts,
-- confirm, moderation).
-- Spec: docs/SPEC.md §5.1 (status), §5.2 (duplicates and fraud), §4.5 (codes).
--
-- The ingest Edge Function (service_role) calls, in order:
--   classify_submission(...)  early, to fail fast before costly checks
--   create_draft(user, json)  re-classifies inside one transaction, writes
--                             app/version/post as 'draft'
--   confirm_post(post, user)  assigns the short code, goes 'live' or 'review'
-- Moderators (or service_role) call approve_post / reject_post / remove_app.
--
-- Errors: SQLSTATE P0001 with a stable key in the message (identical_file,
-- duplicate_version, rate_limited, ...). For classification errors the
-- DETAIL holds the full classification as JSON (e.g. the existing code).

create extension if not exists fuzzystrmatch with schema extensions;

alter table public.apps  add column icon_phash bigint;              -- 64-bit perceptual hash of the icon
alter table public.posts add column requested_code public.short_code; -- custom code asked for at draft time

create index posts_user_draft_idx on public.posts (user_id) where status = 'draft';
create index posts_draft_age_idx  on public.posts (created_at) where status = 'draft';

-- ---------------------------------------------------------------------------
-- Name normalization for look-alike checks
-- ---------------------------------------------------------------------------
-- NFKC folds "fancy" Unicode (fullwidth, ligatures) to plain letters; then we
-- lowercase, map common Cyrillic/Greek look-alike letters and leetspeak to
-- Latin, and drop everything that isn't a-z or 0-9 (spaces, punctuation,
-- emoji). The TypeScript content filter does a fuller version of this.
create function public.normalize_name(p_text text)
returns text
language sql
immutable
strict
set search_path = ''
as $$
  select regexp_replace(
    translate(
      lower(normalize(p_text, NFKC)),
      'аеорсухіјѕкмтвн' || 'οαινκρτ' || '013457@$',
      'aeopcyxijskmtbh' || 'oaivkpt' || 'oieastas'
    ),
    '[^a-z0-9]', '', 'g'
  );
$$;

-- ---------------------------------------------------------------------------
-- Helpers
-- ---------------------------------------------------------------------------

-- Is this version part of the user's own unconfirmed draft? (Re-submitting
-- replaces your own draft, so it must not count as a duplicate.)
create function private.is_own_draft_version(p_version_id uuid, p_user_id uuid)
returns boolean
language sql
stable
set search_path = ''
as $$
  select exists (
    select 1 from public.posts po
    where po.version_id = p_version_id and po.user_id = p_user_id and po.status = 'draft'
  );
$$;

create function private.dedup(p_items text[])
returns text[]
language sql
immutable
set search_path = ''
as $$
  select coalesce(array(select distinct x from unnest(p_items) x where x is not null order by 1), '{}');
$$;

create function private.json_text_array(p_json jsonb)
returns text[]
language sql
immutable
set search_path = ''
as $$
  -- NULL or non-array input -> empty array (the Edge Function validates shapes).
  select case when jsonb_typeof(p_json) = 'array'
              then array(select jsonb_array_elements_text(p_json))
              else '{}'::text[] end;
$$;

-- Caller is a moderator (signed in) or the backend (service_role key).
create function private.require_staff()
returns void
language plpgsql
stable
set search_path = ''
as $$
begin
  if not (
    public.is_moderator()
    or coalesce(nullif(current_setting('request.jwt.claims', true), '')::jsonb ->> 'role', '') = 'service_role'
  ) then
    raise exception using errcode = 'P0001', message = 'not_allowed',
      detail = 'Only moderators can do this.';
  end if;
end;
$$;

-- What would stop this user from using this custom code? NULL = nothing.
-- Shared by the draft-time check and claim_custom_code, so the rules can't drift.
create function private.custom_code_problem(p_code text, p_user_id uuid)
returns text
language sql
stable
set search_path = ''
as $$
  select case
    when p_code is null or p_code !~ '^[0-9]{5,7}$' then 'code_invalid'
    when coalesce((select u.approved_post_count from public.users u where u.id = p_user_id), 0) < 1
      then 'custom_code_not_allowed'
    when public.is_reserved_code(p_code) then 'code_reserved'
    when exists (select 1 from public.short_codes c where c.code = p_code) then 'code_taken'
  end;
$$;

create or replace function public.claim_custom_code(
  p_code    text,
  p_kind    public.code_kind,
  p_ref_id  uuid,
  p_user_id uuid
)
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare
  problem text := private.custom_code_problem(p_code, p_user_id);
begin
  if problem is not null then
    raise exception using errcode = 'P0001', message = problem,
      detail = case problem
        when 'code_invalid'            then 'Codes are 5 to 7 digits.'
        when 'custom_code_not_allowed' then 'Custom codes unlock after your first approved post.'
        when 'code_reserved'           then format('%s is reserved.', p_code)
        else format('%s is already taken.', p_code)
      end;
  end if;

  begin
    perform private.attach_code(p_kind, p_ref_id, p_code, true);
  exception when unique_violation then
    -- Someone claimed it between our check and the insert.
    raise exception using errcode = 'P0001', message = 'code_taken',
      detail = format('%s is already taken.', p_code);
  end;
  return p_code;
end;
$$;

-- ---------------------------------------------------------------------------
-- Duplicate and fraud classification (SPEC §5.2)
-- ---------------------------------------------------------------------------
-- Returns JSON:
--   {"outcome": "new_app"}
--   {"outcome": "update",   "app_id": ..., "review_reasons": [...]}
--   {"outcome": "modified", "modified_of_app_id": ..., "modified_of_name": ..., "review_reasons": ["modified_version"]}
--   {"outcome": "reject",   "reason": <key>, "existing_code": <code or null>, ...}
-- Reject reasons: identical_file, file_pending_elsewhere, app_removed,
-- app_pending_elsewhere, duplicate_version.
-- existing_code is only filled in when that app is publicly visible.
create function public.classify_submission(
  p_package      text,
  p_cert         text,
  p_file_sha256  text,
  p_version_code bigint,
  p_user_id      uuid
)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  hit      record;
  existing record;
  orig     record;
  max_code bigint;
  reasons  text[] := '{}';
begin
  -- 1. Identical file already on FreeSail -> reject.
  select ver.status as version_status, ap.short_code, ap.status as app_status, ap.is_adult
  into hit
  from public.versions ver
  join public.apps ap on ap.id = ver.app_id
  where ver.file_sha256 = p_file_sha256
    and not private.is_own_draft_version(ver.id, p_user_id);
  if found then
    if hit.version_status = 'draft' then
      return jsonb_build_object('outcome', 'reject', 'reason', 'file_pending_elsewhere');
    end if;
    return jsonb_build_object('outcome', 'reject', 'reason', 'identical_file',
      'existing_code', case when hit.app_status = 'live' and not hit.is_adult then hit.short_code end);
  end if;

  -- 2. Same package + same signing cert -> it's this app: update or duplicate.
  select ap.id, ap.status, ap.owner_id, ap.short_code, ap.is_adult
  into existing
  from public.apps ap
  where ap.package_name = p_package and ap.cert_sha256 = p_cert
    and not (ap.status = 'draft' and ap.owner_id = p_user_id);
  if found then
    if existing.status = 'removed' then
      return jsonb_build_object('outcome', 'reject', 'reason', 'app_removed');
    end if;
    if existing.status = 'draft' then
      return jsonb_build_object('outcome', 'reject', 'reason', 'app_pending_elsewhere');
    end if;

    select max(ver.version_code) into max_code
    from public.versions ver
    where ver.app_id = existing.id and ver.status <> 'rejected'
      and not private.is_own_draft_version(ver.id, p_user_id);

    if max_code is not null and p_version_code <= max_code then
      return jsonb_build_object('outcome', 'reject', 'reason', 'duplicate_version',
        'latest_version_code', max_code,
        'existing_code', case when existing.status = 'live' and not existing.is_adult then existing.short_code end);
    end if;

    if existing.owner_id is distinct from p_user_id then
      reasons := reasons || 'update_by_non_owner'::text;
    end if;
    if existing.status <> 'live' then
      reasons := reasons || 'app_not_live'::text;
    end if;
    return jsonb_build_object('outcome', 'update', 'app_id', existing.id,
                              'review_reasons', to_jsonb(reasons));
  end if;

  -- 3. Same package, different cert -> "Modified version of X", always reviewed.
  --    Point at the original listing, not at another modified one.
  select ap.id, ap.name
  into orig
  from public.apps ap
  where ap.package_name = p_package and ap.status <> 'draft'
  order by (ap.modified_of_app_id is null) desc, ap.created_at
  limit 1;
  if found then
    return jsonb_build_object('outcome', 'modified',
      'modified_of_app_id', orig.id, 'modified_of_name', orig.name,
      'review_reasons', '["modified_version"]'::jsonb);
  end if;

  -- 4. Nothing like it yet.
  return jsonb_build_object('outcome', 'new_app', 'review_reasons', '[]'::jsonb);
end;
$$;

-- ---------------------------------------------------------------------------
-- Look-alikes (SPEC §5.2: possible impersonation -> review)
-- ---------------------------------------------------------------------------
-- Compares against live and in-review apps with a DIFFERENT package that the
-- poster doesn't own. On normalized names:
--   * edit distance <= 2 when both names have 5+ characters, <= 1 for 3-4;
--   * containment ("jellyfinremote" contains "jellyfin") when the shorter
--     name has 4+ characters.
-- Short names are treated more strictly because "tv" vs "go" is distance 2.
-- Icons: perceptual hashes differing in <= 8 of 64 bits.
create function public.find_lookalikes(
  p_name       text,
  p_package    text,
  p_icon_phash bigint,
  p_user_id    uuid
)
returns table (app_id uuid, name text, short_code text, match text)
language sql
stable
security definer
set search_path = ''
as $$
  with candidate as (
    select public.normalize_name(p_name) as n
  ),
  other as (
    select a.id, a.name, a.short_code::text as short_code, a.icon_phash,
           public.normalize_name(a.name) as n
    from public.apps a
    where a.status in ('live', 'review')
      and a.package_name <> p_package
      and a.owner_id is distinct from p_user_id
  )
  select o.id, o.name, o.short_code,
         case when name_match then 'name' else 'icon' end
  from other o, candidate c,
  lateral (
    select
      (least(length(c.n), length(o.n)) >= 3
        and extensions.levenshtein(c.n, o.n)
            <= case when least(length(c.n), length(o.n)) >= 5 then 2 else 1 end)
      or
      (least(length(c.n), length(o.n)) >= 4
        and (strpos(c.n, o.n) > 0 or strpos(o.n, c.n) > 0))
      as name_match,
      (p_icon_phash is not null and o.icon_phash is not null
        and bit_count((p_icon_phash # o.icon_phash)::bit(64)) <= 8)
      as icon_match
  ) m
  where m.name_match or m.icon_match;
$$;

-- ---------------------------------------------------------------------------
-- Drafts
-- ---------------------------------------------------------------------------

-- Throw away an unconfirmed draft. The post row stays (audit trail) as
-- 'rejected' with the reason; the draft app/version rows are deleted so they
-- don't block anyone else posting the same file or package.
create function private.discard_draft(p_post_id uuid, p_reason text)
returns void
language plpgsql
set search_path = ''
as $$
declare
  po record;
begin
  select * into po from public.posts where id = p_post_id and status = 'draft' for update;
  if not found then
    return;
  end if;
  update public.posts
  set status = 'rejected', rejection_reasons = rejection_reasons || p_reason
  where id = po.id;
  delete from public.versions where id = po.version_id and status = 'draft';
  if po.kind in ('new_app', 'modified') then
    delete from public.apps where id = po.app_id and status = 'draft';
  end if;
end;
$$;

-- Input JSON (validated by the Edge Function first; table constraints are the
-- backstop):
--   package_name, cert_sha256, file_sha256, file_size, version_code,
--   version_name, min_sdk, apk_url, apk_label, permissions[], scan_status,
--   name, description, tags[], developer_name, cover_url, preview_urls[],
--   icon_url, icon_phash, is_adult, source_type, source_url,
--   requested_code, review_reasons[] (from content filter / image check)
-- For updates, the listing fields are ignored: an update only adds a version.
create function public.create_draft(p_user_id uuid, p jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  c        jsonb;
  k        public.post_kind;
  v_app    uuid;
  v_ver    uuid;
  v_post   uuid;
  reasons  text[];
  problem  text;
  old      record;
  req_code text := nullif(p ->> 'requested_code', '');
begin
  if not exists (select 1 from public.users where id = p_user_id) then
    raise exception using errcode = 'P0001', message = 'user_not_found';
  end if;

  if (select count(*) from public.posts
      where user_id = p_user_id and created_at > now() - interval '24 hours') >= 10 then
    raise exception using errcode = 'P0001', message = 'rate_limited',
      detail = 'You can post up to 10 times a day.';
  end if;

  -- Re-submitting the same package replaces your own unconfirmed draft.
  for old in
    select po.id
    from public.posts po
    join public.versions ver on ver.id = po.version_id
    join public.apps ap on ap.id = ver.app_id
    where po.user_id = p_user_id and po.status = 'draft'
      and ap.package_name = p ->> 'package_name'
  loop
    perform private.discard_draft(old.id, 'replaced_by_new_draft');
  end loop;

  c := public.classify_submission(
         p ->> 'package_name', p ->> 'cert_sha256', p ->> 'file_sha256',
         (p ->> 'version_code')::bigint, p_user_id);
  if c ->> 'outcome' = 'reject' then
    raise exception using errcode = 'P0001', message = c ->> 'reason', detail = c::text;
  end if;
  k := (c ->> 'outcome')::public.post_kind;   -- new_app | update | modified

  if req_code is not null then
    if k = 'update' then
      raise exception using errcode = 'P0001', message = 'code_not_for_updates',
        detail = 'An update keeps the app''s existing code.';
    end if;
    problem := private.custom_code_problem(req_code, p_user_id);
    if problem is not null then
      raise exception using errcode = 'P0001', message = problem;
    end if;
  end if;

  reasons := private.json_text_array(c -> 'review_reasons')
          || private.json_text_array(p -> 'review_reasons');

  if k = 'update' then
    v_app := (c ->> 'app_id')::uuid;
  else
    if exists (select 1 from public.find_lookalikes(
                 p ->> 'name', p ->> 'package_name', (p ->> 'icon_phash')::bigint, p_user_id)) then
      reasons := reasons || 'lookalike'::text;
    end if;

    insert into public.apps (
      package_name, cert_sha256, name, description, tags, developer_name, owner_id,
      cover_url, preview_urls, icon_url, icon_phash, status, is_adult,
      modified_of_app_id, source_type, source_url)
    values (
      p ->> 'package_name', p ->> 'cert_sha256', p ->> 'name',
      coalesce(p ->> 'description', ''),
      private.json_text_array(p -> 'tags'),
      coalesce(nullif(p ->> 'developer_name', ''),
               (select u.display_name from public.users u where u.id = p_user_id)),
      p_user_id,
      p ->> 'cover_url',
      private.json_text_array(p -> 'preview_urls'),
      p ->> 'icon_url',
      (p ->> 'icon_phash')::bigint,
      'draft',
      coalesce((p ->> 'is_adult')::boolean, false),
      (c ->> 'modified_of_app_id')::uuid,
      (p ->> 'source_type')::public.source_type,
      p ->> 'source_url')
    returning id into v_app;
  end if;

  insert into public.versions (
    app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
    cert_sha256, apk_label, permissions, scan_status, status)
  values (
    v_app, (p ->> 'version_code')::bigint, p ->> 'version_name', (p ->> 'min_sdk')::int,
    p ->> 'apk_url', p ->> 'file_sha256', (p ->> 'file_size')::bigint,
    p ->> 'cert_sha256', p ->> 'apk_label',
    private.json_text_array(p -> 'permissions'),
    coalesce((p ->> 'scan_status')::public.scan_status, 'pending'),
    'draft')
  returning id into v_ver;

  insert into public.posts (user_id, app_id, version_id, kind, status, review_reasons, requested_code)
  values (p_user_id, v_app, v_ver, k, 'draft', private.dedup(reasons), req_code)
  returning id into v_post;

  return jsonb_build_object(
    'post_id', v_post, 'app_id', v_app, 'version_id', v_ver, 'kind', k,
    'review_reasons', to_jsonb(private.dedup(reasons)),
    'modified_of_app_id', c -> 'modified_of_app_id',
    'modified_of_name', c -> 'modified_of_name');
end;
$$;

-- Audit trail for submissions rejected before a draft existed (content
-- filter, malware, bad APK...). Counts toward the daily rate limit.
create function public.record_rejected_post(p_user_id uuid, p_reasons text[])
returns uuid
language sql
security definer
set search_path = ''
as $$
  insert into public.posts (user_id, status, rejection_reasons)
  values (p_user_id, 'rejected', coalesce(p_reasons, '{}'))
  returning id;
$$;

-- ---------------------------------------------------------------------------
-- Confirm (SPEC §5.1)
-- ---------------------------------------------------------------------------
-- Goes to review when: first post, any stored review reason (content filter,
-- look-alike, modified, update by non-owner), or malware scan not clean.
-- Otherwise live. New apps get their short code here, not at draft time, so
-- abandoned drafts don't burn codes (codes are never reused).
create function public.confirm_post(p_post_id uuid, p_user_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  po         record;
  ver        record;
  ap         record;
  other      record;
  reasons    text[];
  new_status public.listing_status;
  code       text;
  k          public.post_kind;
begin
  select * into po from public.posts where id = p_post_id for update;
  if not found or po.user_id <> p_user_id then
    raise exception using errcode = 'P0001', message = 'post_not_found';
  end if;
  if po.status <> 'draft' then
    raise exception using errcode = 'P0001', message = 'post_not_draft',
      detail = format('This post is already %s.', po.status);
  end if;

  select * into ver from public.versions where id = po.version_id;
  select * into ap  from public.apps where id = po.app_id for update;
  if ver.id is null or ap.id is null then
    raise exception using errcode = 'P0001', message = 'post_not_found';
  end if;
  if ver.scan_status = 'flagged' then
    raise exception using errcode = 'P0001', message = 'malware_flagged';
  end if;

  k := po.kind;
  reasons := po.review_reasons;

  if (select u.approved_post_count from public.users u where u.id = p_user_id) = 0 then
    reasons := reasons || 'first_post'::text;
  end if;
  if ver.scan_status in ('pending', 'unknown') then
    reasons := reasons || 'malware_scan_pending'::text;
  end if;

  -- Race: another listing with this package went public after our draft was
  -- classified as new. Then this one is a modified version of it.
  if k = 'new_app' then
    select a2.id into other
    from public.apps a2
    where a2.package_name = ap.package_name and a2.id <> ap.id and a2.status <> 'draft'
    order by (a2.modified_of_app_id is null) desc, a2.created_at
    limit 1;
    if found then
      update public.apps set modified_of_app_id = other.id where id = ap.id;
      k := 'modified';
      reasons := reasons || 'modified_version'::text;
    end if;
  end if;

  reasons := private.dedup(reasons);

  if k <> 'update' and ap.short_code is null then
    if po.requested_code is not null then
      code := public.claim_custom_code(po.requested_code, 'app', ap.id, p_user_id);
    else
      code := public.allocate_short_code('app', ap.id);
    end if;
  else
    code := ap.short_code;
  end if;

  new_status := case when cardinality(reasons) > 0 then 'review' else 'live' end;

  update public.posts set status = new_status, kind = k, review_reasons = reasons where id = po.id;
  update public.versions set status = new_status where id = ver.id;
  if k <> 'update' then
    update public.apps set status = new_status where id = ap.id;
  end if;
  if new_status = 'live' then
    update public.users set approved_post_count = approved_post_count + 1 where id = p_user_id;
  end if;

  return jsonb_build_object('status', new_status, 'short_code', code, 'app_id', ap.id,
                            'kind', k, 'review_reasons', to_jsonb(reasons));
end;
$$;

-- ---------------------------------------------------------------------------
-- Moderation
-- ---------------------------------------------------------------------------

create function public.approve_post(p_post_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  po record;
begin
  perform private.require_staff();
  select * into po from public.posts where id = p_post_id and status = 'review' for update;
  if not found then
    raise exception using errcode = 'P0001', message = 'post_not_in_review';
  end if;

  update public.posts
  set status = 'live', reviewed_by = auth.uid(), reviewed_at = now()
  where id = po.id;
  update public.versions set status = 'live' where id = po.version_id;
  -- New listings go live; an update to an app that isn't live yet brings it live too.
  update public.apps set status = 'live'
  where id = po.app_id and (po.kind <> 'update' or status in ('review', 'rejected'));
  update public.users set approved_post_count = approved_post_count + 1 where id = po.user_id;
end;
$$;

create function public.reject_post(p_post_id uuid, p_reasons text[])
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  po record;
begin
  perform private.require_staff();
  if coalesce(cardinality(p_reasons), 0) = 0 then
    raise exception using errcode = 'P0001', message = 'reason_required',
      detail = 'Say why, so the poster can fix it.';
  end if;
  select * into po from public.posts where id = p_post_id and status = 'review' for update;
  if not found then
    raise exception using errcode = 'P0001', message = 'post_not_in_review';
  end if;

  update public.posts
  set status = 'rejected', rejection_reasons = p_reasons, reviewed_by = auth.uid(), reviewed_at = now()
  where id = po.id;
  update public.versions set status = 'rejected' where id = po.version_id;
  if po.kind <> 'update' then
    update public.apps set status = 'rejected' where id = po.app_id;
    -- Its code never opened anything publicly; retire it anyway (never reused).
    update public.short_codes c set retired_at = now()
    from public.apps a
    where a.id = po.app_id and c.code = a.short_code and c.retired_at is null;
  end if;
end;
$$;

-- Take a listing down. Its code is retired by the trigger from migration 02.
create function public.remove_app(p_app_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  update public.apps set status = 'removed'
  where id = p_app_id and status in ('live', 'review');
  if not found then
    raise exception using errcode = 'P0001', message = 'app_not_removable';
  end if;
end;
$$;

-- ---------------------------------------------------------------------------
-- Draft expiry
-- ---------------------------------------------------------------------------
-- Drafts hold a file hash and package/cert pair that would otherwise block
-- other posters, so unconfirmed drafts are discarded after 24 hours.
create function private.expire_drafts()
returns int
language plpgsql
security definer
set search_path = ''
as $$
declare
  po record;
  n  int := 0;
begin
  for po in
    select id from public.posts
    where status = 'draft' and created_at < now() - interval '24 hours'
  loop
    perform private.discard_draft(po.id, 'draft_expired');
    n := n + 1;
  end loop;
  return n;
end;
$$;

select cron.schedule('freesail-expire-drafts', '7 * * * *', $$ select private.expire_drafts() $$);

-- ---------------------------------------------------------------------------
-- Privileges
-- ---------------------------------------------------------------------------
-- Migration 04 made new functions non-executable for clients by default, so
-- classify/create_draft/confirm/record_rejected_post/find_lookalikes are
-- service_role only. Moderation is open to signed-in users and checks the
-- moderator role inside.
grant execute on function public.approve_post(uuid)          to authenticated;
grant execute on function public.reject_post(uuid, text[])   to authenticated;
grant execute on function public.remove_app(uuid)            to authenticated;
grant execute on function public.normalize_name(text)        to anon, authenticated;
