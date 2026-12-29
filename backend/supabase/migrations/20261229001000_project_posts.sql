-- Posting apps for Windows, macOS, Linux, iOS and the web (decision 0021, step 2).
--
-- One post = one project with 1 to 8 downloads, published together. Android posts keep
-- public.versions and their own rules (0013). Posting stays closed to everyone but moderators
-- until: update private.post_settings set other_systems = true;

alter table private.post_settings add column other_systems boolean not null default false;

-- Files added by a post, kept when its draft is discarded: it counts towards the daily limit.
alter table public.posts add column files_added int not null default 0;

alter table public.downloads
  add column post_id         uuid references public.posts (id) on delete set null,
  add column scan_attempts   int not null default 0,
  add column scan_hits       int check (scan_hits >= 0),
  add column scan_unseen     boolean not null default false,
  add column scan_report_url text;
create index downloads_post on public.downloads (post_id);
-- The same file is listed once. A rejected one may be posted again: it is scanned again.
create unique index downloads_one_file on public.downloads (file_sha256)
  where file_sha256 is not null and status <> 'rejected';

create table private.download_scan_results (
  id          bigint generated always as identity primary key,
  download_id uuid not null references public.downloads (id) on delete cascade,
  status      public.scan_status not null check (status <> 'pending'),
  hits        int not null check (hits >= 0),
  checked_at  timestamptz not null default now()
);
create index download_scan_results_download on private.download_scan_results (download_id, checked_at);
alter table private.download_scan_results enable row level security;

-- Other systems share VirusTotal's daily limit with Android, and may use only part of it.
alter table private.scan_usage add column downloads int not null default 0;

-- ---------------------------------------------------------------------------
-- Helpers
-- ---------------------------------------------------------------------------
create function private.github_repo(p_url text)
returns text language sql immutable set search_path = '' as $$
  select lower(regexp_replace((regexp_match(p_url, '^https://github\.com/([A-Za-z0-9-]+/[A-Za-z0-9._-]+)(/|$)', 'i'))[1], '\.git$', ''));
$$;

-- Two links to the same page: without the query, the last slash and, for Apple, the country.
create function private.link_key(p_url text)
returns text language sql immutable set search_path = '' as $$
  select coalesce(
    'apple:' || (regexp_match(p_url, '^https://apps\.apple\.com/.*/id([0-9]+)', 'i'))[1],
    rtrim(regexp_replace(lower(p_url), '[?#].*$', ''), '/'));
$$;

-- The poster's own GitHub account owns the project and the release the file is attached to.
create function private.owns_download(p_user_id uuid, p_source_url text, p_url text)
returns boolean language sql stable security definer set search_path = '' as $$
  select coalesce(
    private.github_login(p_user_id) = split_part(private.github_repo(p_source_url), '/', 1)
    and private.github_login(p_user_id) = split_part(private.github_repo(p_url), '/', 1)
    and p_url ~* '^https://github\.com/[^/]+/[^/]+/releases/download/[^/]+/[^/]+$', false);
$$;

create function private.download_scan_confirmed(p_download_id uuid)
returns boolean language sql stable set search_path = '' as $$
  -- Two clean results at least an hour apart, since the last one that wasn't clean (0003).
  select count(*) >= 2 and max(r.checked_at) - min(r.checked_at) >= interval '60 minutes'
  from private.download_scan_results r
  where r.download_id = p_download_id and r.status = 'clean' and r.checked_at <= now()
    and r.checked_at > coalesce((
      select max(x.checked_at) from private.download_scan_results x
      where x.download_id = p_download_id and x.status <> 'clean' and x.checked_at <= now()), '-infinity');
$$;

create function private.download_scan_due(d public.downloads)
returns boolean language sql stable set search_path = '' as $$
  select d.kind = 'file' and d.status = 'review' and d.post_id is not null and (
    (d.scan_status = 'pending' and d.scan_attempts < 8
      and (d.scan_checked_at is null
        or d.scan_checked_at < now() - interval '10 minutes' * power(2, greatest(d.scan_attempts - 1, 0))))
    or (d.scan_status = 'clean' and d.scan_unseen
      and d.scan_checked_at < now() - interval '30 minutes'
      and not private.download_scan_confirmed(d.id)
      and (select count(*) < 4 and min(r.checked_at) <= now() - interval '60 minutes'
           from private.download_scan_results r where r.download_id = d.id and r.status = 'clean')));
$$;

create function public.take_download_scan_quota(p_n int)
returns boolean language plpgsql security definer set search_path = '' as $$
declare
  today date := (now() at time zone 'utc')::date;
begin
  if p_n is null or p_n < 1 then
    return false;
  end if;
  insert into private.scan_usage (day) values (today) on conflict do nothing;
  update private.scan_usage set used = used + p_n, downloads = downloads + p_n
  where day = today and used + p_n <= 300 and downloads + p_n <= 150;
  return found;
end;
$$;

-- ---------------------------------------------------------------------------
-- May this person post, and add another file? Asked before anything is downloaded, and
-- again when it is saved.
-- ---------------------------------------------------------------------------
create function public.check_project_post(p_user_id uuid, p_post_id uuid default null, p_app_id uuid default null)
returns void language plpgsql stable security definer set search_path = '' as $$
declare
  u  public.users;
  ap public.apps;
begin
  select * into u from public.users where id = p_user_id;
  if not found then
    raise exception using errcode = 'P0001', message = 'user_not_found';
  end if;
  if u.role not in ('moderator', 'admin')
     and not coalesce((select s.other_systems from private.post_settings s), false) then
    raise exception using errcode = 'P0001', message = 'other_systems_closed';
  end if;
  if (select coalesce(sum(po.files_added), 0) from public.posts po
      where po.user_id = p_user_id and po.created_at > now() - interval '24 hours') >= 20 then
    raise exception using errcode = 'P0001', message = 'files_rate_limited';
  end if;

  if p_post_id is not null then
    if not exists (select 1 from public.posts po
                   where po.id = p_post_id and po.user_id = p_user_id and po.status = 'draft'
                     and po.version_id is null and po.files_added > 0) then
      raise exception using errcode = 'P0001', message = 'post_not_found';
    end if;
    if (select count(*) from public.downloads d where d.post_id = p_post_id) >= 8 then
      raise exception using errcode = 'P0001', message = 'too_many_files';
    end if;
  elsif (select count(*) from public.posts po
         where po.user_id = p_user_id and po.created_at > now() - interval '24 hours') >= 10 then
    raise exception using errcode = 'P0001', message = 'rate_limited',
      detail = 'You can post up to 10 times a day.';
  end if;

  if p_app_id is not null then
    select * into ap from public.apps where id = p_app_id;
    if ap.id is null or ap.status = 'draft' then
      raise exception using errcode = 'P0001', message = 'project_not_found';
    elsif ap.status = 'removed' then
      raise exception using errcode = 'P0001', message = 'app_removed';
    end if;
  end if;
end;
$$;

-- ---------------------------------------------------------------------------
-- Drafts
-- ---------------------------------------------------------------------------
-- f: platform, kind, url, version_name, arch, format, file_sha256, file_size, scan_status,
-- scan_hits, scan_unseen, review_reasons.
create function private.add_download(p_post_id uuid, f jsonb)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  po      record;
  ap      record;
  hit     record;
  old     record;
  k       public.download_kind := (f ->> 'kind')::public.download_kind;
  pf      public.platform := (f ->> 'platform')::public.platform;
  scan    public.scan_status := coalesce((f ->> 'scan_status')::public.scan_status, 'pending');
  reasons text[] := private.json_text_array(f -> 'review_reasons');
  v_id    uuid;
begin
  select * into po from public.posts where id = p_post_id and status = 'draft' for update;
  select * into ap from public.apps where id = po.app_id;

  if scan = 'flagged' then
    raise exception using errcode = 'P0001', message = 'malware_flagged';
  end if;

  -- Trying again after leaving the page: the older draft with this file goes.
  for old in
    select distinct o.id from public.downloads d join public.posts o on o.id = d.post_id
    where o.user_id = po.user_id and o.status = 'draft' and o.id <> po.id
      and case when k = 'file' then d.file_sha256 = f ->> 'file_sha256'
               else d.kind = k and private.link_key(d.url) = private.link_key(f ->> 'url') end
  loop
    perform private.discard_draft(old.id, 'replaced_by_new_draft');
  end loop;

  -- Already here: the same file, or a link to the same page.
  select d.status, d.post_id, a.status as app_status, a.is_adult, a.short_code into hit
  from public.downloads d join public.apps a on a.id = d.app_id
  where d.status <> 'rejected'
    and case when k = 'file' then d.file_sha256 = f ->> 'file_sha256'
             else d.kind = k and d.platform = pf and d.status <> 'removed'
               and private.link_key(d.url) = private.link_key(f ->> 'url') end
  limit 1;
  if found then
    raise exception using errcode = 'P0001',
      message = case when hit.post_id = po.id then 'duplicate_download'
                     when hit.status = 'draft' then 'file_pending_elsewhere'
                     when k = 'file' then 'identical_file' else 'identical_link' end,
      detail = jsonb_build_object('existing_code',
        case when hit.app_status = 'live' and not hit.is_adult then hit.short_code end)::text;
  end if;
  if exists (select 1 from public.downloads d
             where d.post_id = po.id and d.platform = pf and d.kind = k
               and d.arch is not distinct from f ->> 'arch' and d.format is not distinct from f ->> 'format') then
    raise exception using errcode = 'P0001', message = 'duplicate_download';
  end if;

  if k <> 'file' then
    reasons := reasons || 'link_only'::text;      -- nothing to scan: a person looks
  else
    if not private.owns_download(po.user_id, ap.source_url, f ->> 'url') then
      reasons := reasons || 'not_project_owner'::text;
    end if;
    if scan = 'unknown' then
      reasons := reasons || ('engines_object:' || coalesce(f ->> 'scan_hits', '?'));
    end if;
    -- Another file under a version that is already listed: replaced by whom?
    if exists (select 1 from public.downloads d
               where d.app_id = ap.id and d.status = 'live' and d.platform = pf and d.kind = k
                 and d.arch = f ->> 'arch' and d.format = f ->> 'format'
                 and d.version_name is not distinct from f ->> 'version_name') then
      reasons := reasons || 'same_version_new_file'::text;
    end if;
  end if;

  insert into public.downloads (
    app_id, post_id, platform, kind, url, version_name, arch, format, file_sha256, file_size,
    scan_status, scan_checked_at, scan_hits, scan_unseen, scan_report_url, status)
  values (
    ap.id, po.id, pf, k, f ->> 'url', f ->> 'version_name', f ->> 'arch', f ->> 'format',
    f ->> 'file_sha256', (f ->> 'file_size')::bigint,
    case when k = 'file' then scan else 'pending' end,
    case when k = 'file' and scan <> 'pending' then now() end,
    case when k = 'file' and scan <> 'pending' then (f ->> 'scan_hits')::int end,
    k = 'file' and coalesce((f ->> 'scan_unseen')::boolean, false),
    case when k = 'file' and scan <> 'pending'
      then 'https://www.virustotal.com/gui/file/' || (f ->> 'file_sha256') end,
    'draft')
  returning id into v_id;
  if k = 'file' and scan <> 'pending' then
    insert into private.download_scan_results (download_id, status, hits)
    values (v_id, scan, coalesce((f ->> 'scan_hits')::int, 0));
  end if;

  update public.posts set files_added = files_added + 1, review_reasons = private.dedup(review_reasons || reasons)
  where id = po.id;
  return v_id;
end;
$$;

create function private.project_draft(p_post_id uuid)
returns jsonb language sql stable set search_path = '' as $$
  select jsonb_build_object('post_id', po.id, 'app_id', po.app_id, 'kind', po.kind,
    'review_reasons', to_jsonb(po.review_reasons),
    'downloads', (select coalesce(jsonb_agg(jsonb_build_object(
        'id', d.id, 'platform', d.platform, 'kind', d.kind, 'url', d.url, 'version_name', d.version_name,
        'arch', d.arch, 'format', d.format, 'file_sha256', d.file_sha256, 'file_size', d.file_size,
        'scan', case when d.kind = 'file' then d.scan_status end) order by d.platform, d.arch, d.format), '[]')
      from public.downloads d where d.post_id = po.id))
  from public.posts po where po.id = p_post_id;
$$;

-- p: app_id (add to a listed project) or the details of a new one: name, description, tags,
-- developer_name, icon_url, cover_url, preview_urls, is_adult, source_url, requested_code,
-- separate (a second project from one repository), review_reasons; and download (see above).
create function public.create_project_draft(p_user_id uuid, p jsonb)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  v_app    uuid := (p ->> 'app_id')::uuid;
  v_post   uuid;
  k        public.post_kind := case when p ->> 'app_id' is null then 'new_app' else 'update' end;
  req_code text := nullif(p ->> 'requested_code', '');
  reasons  text[] := private.json_text_array(p -> 'review_reasons');
  problem  text;
  hit      record;
  ap       record;
  old      record;
begin
  perform pg_advisory_xact_lock(hashtextextended('project_post:' || p_user_id, 0));
  perform public.check_project_post(p_user_id, null, v_app);

  if k = 'update' then
    if req_code is not null then
      raise exception using errcode = 'P0001', message = 'code_not_for_updates';
    end if;
    select * into ap from public.apps where id = v_app;
    if ap.status <> 'live' then
      reasons := reasons || 'app_not_live'::text;
    end if;
  else
    if req_code is not null then
      problem := private.custom_code_problem(req_code, p_user_id);
      if problem is not null then
        raise exception using errcode = 'P0001', message = problem;
      end if;
    end if;

    -- The same person's unconfirmed draft of this repository is replaced.
    for old in
      select po.id from public.posts po join public.apps a on a.id = po.app_id
      where po.user_id = p_user_id and po.status = 'draft' and po.kind = 'new_app' and a.package_name is null
        and private.github_repo(a.source_url) = private.github_repo(p ->> 'source_url')
        and public.normalize_name(a.name) = public.normalize_name(p ->> 'name')
    loop
      perform private.discard_draft(old.id, 'replaced_by_new_draft');
    end loop;

    -- One project, one listing: offer to add the file to the one that is there.
    select a.id, a.name, a.short_code, a.status, a.is_adult, a.owner_id into hit
    from public.apps a
    where a.status in ('review', 'live', 'removed')
      and private.github_repo(a.source_url) = private.github_repo(p ->> 'source_url')
    order by (a.status = 'removed') desc, (public.normalize_name(a.name) = public.normalize_name(p ->> 'name')) desc, a.created_at
    limit 1;
    if found then
      if hit.status = 'removed' then
        raise exception using errcode = 'P0001', message = 'app_removed';
      elsif not coalesce((p ->> 'separate')::boolean, false) then
        raise exception using errcode = 'P0001', message = 'project_exists',
          detail = case when (hit.status = 'live' and not hit.is_adult) or hit.owner_id = p_user_id
            then jsonb_build_object('app_id', hit.id, 'name', hit.name, 'existing_code', hit.short_code)
            else '{}'::jsonb end::text;
      end if;
      reasons := reasons || 'same_repository'::text;
    end if;

    if exists (select 1 from public.find_lookalikes(p ->> 'name', null, null, p_user_id)) then
      reasons := reasons || 'lookalike'::text;
    end if;

    insert into public.apps (
      name, description, tags, developer_name, owner_id, icon_url, cover_url, preview_urls,
      status, is_adult, source_type, source_url)
    values (
      p ->> 'name', coalesce(p ->> 'description', ''), private.json_text_array(p -> 'tags'),
      coalesce(nullif(p ->> 'developer_name', ''), (select u.display_name from public.users u where u.id = p_user_id)),
      p_user_id, p ->> 'icon_url', p ->> 'cover_url', private.json_text_array(p -> 'preview_urls'),
      'draft', coalesce((p ->> 'is_adult')::boolean, false),
      (case when private.github_repo(p ->> 'source_url') is null then 'apk_url' else 'github' end)::public.source_type,
      p ->> 'source_url')
    returning * into ap;
    v_app := ap.id;
  end if;

  -- 18+ projects without an Android version show nowhere yet (0019).
  if ap.is_adult then
    reasons := reasons || 'adult_not_shown'::text;
  end if;

  insert into public.posts (user_id, app_id, kind, status, review_reasons, requested_code)
  values (p_user_id, v_app, k, 'draft', private.dedup(reasons), req_code)
  returning id into v_post;
  perform private.add_download(v_post, p -> 'download');
  return private.project_draft(v_post);
end;
$$;

create function public.add_project_download(p_user_id uuid, p_post_id uuid, p jsonb)
returns jsonb language plpgsql security definer set search_path = '' as $$
begin
  perform pg_advisory_xact_lock(hashtextextended('project_post:' || p_user_id, 0));
  perform public.check_project_post(p_user_id, p_post_id);
  perform private.add_download(p_post_id, p);
  return private.project_draft(p_post_id);
end;
$$;

-- ---------------------------------------------------------------------------
-- Deciding
-- ---------------------------------------------------------------------------
-- Goes live by itself: every download is a file from the poster's own project, scanned with no
-- engine objecting, and nothing holds the post.
create function private.project_ready(p_post_id uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select coalesce((select s.auto_publish from private.post_settings s), false)
    and cardinality(private.review_holds(po.review_reasons)) = 0
    and (po.kind <> 'update' or a.status = 'live')
    and exists (select 1 from public.downloads d where d.post_id = po.id)
    and not exists (
      select 1 from public.downloads d
      where d.post_id = po.id
        and not (d.kind = 'file' and d.scan_status = 'clean'
                 and (not d.scan_unseen or private.download_scan_confirmed(d.id))
                 and private.owns_download(po.user_id, a.source_url, d.url)))
  from public.posts po join public.apps a on a.id = po.app_id
  where po.id = p_post_id;
$$;

create function private.publish_project(p_post_id uuid, p_reviewer uuid default null)
returns void language plpgsql security definer set search_path = '' as $$
declare
  po record;
begin
  select * into po from public.posts where id = p_post_id and status = 'review' for update;
  if not found then
    return;
  end if;
  perform 1 from public.apps where id = po.app_id for update;
  -- The new file takes the place of the one listed for the same system, processor and type.
  update public.downloads o set status = 'removed'
  from public.downloads d
  where d.post_id = po.id and o.id <> d.id and o.app_id = d.app_id and o.status = 'live'
    and o.platform = d.platform and o.kind = d.kind
    and o.arch is not distinct from d.arch and o.format is not distinct from d.format;
  update public.downloads set status = 'live' where post_id = po.id and status = 'review';
  update public.apps set status = 'live' where id = po.app_id and status in ('review', 'rejected');
  update public.posts set status = 'live', reviewed_by = p_reviewer, reviewed_at = now() where id = po.id;
  update public.users set approved_post_count = approved_post_count + 1 where id = po.user_id;
end;
$$;

create function private.reject_project(p_post_id uuid, p_reasons text[], p_reviewer uuid default null)
returns void language plpgsql security definer set search_path = '' as $$
declare
  po record;
begin
  update public.posts
  set status = 'rejected', rejection_reasons = p_reasons, reviewed_by = p_reviewer, reviewed_at = now()
  where id = p_post_id and status = 'review'
  returning * into po;
  if not found then
    return;
  end if;
  update public.downloads set status = 'rejected' where post_id = po.id and status = 'review';
  if po.kind <> 'update' then
    update public.apps set status = 'rejected' where id = po.app_id and status = 'review';
    update public.short_codes c set retired_at = now()
    from public.apps a
    where a.id = po.app_id and c.code = a.short_code and c.retired_at is null;
  end if;
end;
$$;

create function private.confirm_project(p_post_id uuid)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
  po      record;
  ap      record;
  reasons text[];
  code    text;
begin
  select * into po from public.posts where id = p_post_id and status = 'draft' for update;
  select * into ap from public.apps where id = po.app_id for update;
  if ap.status = 'removed' then
    raise exception using errcode = 'P0001', message = 'app_removed';
  end if;
  if exists (select 1 from public.downloads d where d.post_id = po.id and d.scan_status = 'flagged') then
    raise exception using errcode = 'P0001', message = 'malware_flagged';
  end if;

  reasons := po.review_reasons;
  if (select u.approved_post_count from public.users u where u.id = po.user_id) = 0 then
    reasons := reasons || 'first_post'::text;
  end if;
  if exists (select 1 from public.downloads d
             where d.post_id = po.id and d.kind = 'file' and d.scan_status = 'pending') then
    reasons := reasons || 'malware_scan_pending'::text;
  end if;
  reasons := private.dedup(reasons);

  code := ap.short_code;
  if po.kind = 'new_app' and code is null then
    code := case when po.requested_code is not null
      then public.claim_custom_code(po.requested_code, 'app', ap.id, po.user_id)
      else public.allocate_short_code('app', ap.id) end;
  end if;

  update public.downloads set status = 'review' where post_id = po.id;
  if po.kind = 'new_app' then
    update public.apps set status = 'review' where id = ap.id;
  end if;
  update public.posts set status = 'review', review_reasons = reasons where id = po.id;
  if private.project_ready(po.id) then
    perform private.publish_project(po.id);
  end if;

  return jsonb_build_object(
    'status', (select p2.status from public.posts p2 where p2.id = po.id), 'short_code', code,
    'app_id', ap.id, 'kind', po.kind, 'review_reasons', to_jsonb(reasons));
end;
$$;

-- ---------------------------------------------------------------------------
-- Scans
-- ---------------------------------------------------------------------------
create function public.claim_download_scan()
returns table (download_id uuid, file_sha256 text, url text, format text)
language plpgsql security definer set search_path = '' as $$
declare
  cand uuid;
begin
  update public.posts p set review_reasons = p.review_reasons || 'scan_stuck'::text
  where p.status = 'review' and not 'scan_stuck' = any (p.review_reasons)
    and exists (select 1 from public.downloads d
                where d.post_id = p.id and d.kind = 'file' and d.scan_status = 'pending' and d.scan_attempts >= 8);

  select d.id into cand from public.downloads d
  where private.download_scan_due(d)
  order by d.scan_checked_at nulls first, d.created_at
  limit 1 for update skip locked;
  if cand is null or not public.take_download_scan_quota(1) then
    return;
  end if;
  return query
    update public.downloads d set scan_checked_at = now(), scan_attempts = d.scan_attempts + 1
    where d.id = cand
    returning d.id, d.file_sha256::text, d.url, d.format;
end;
$$;

create function public.note_download_unseen(p_download_id uuid)
returns void language sql security definer set search_path = '' as $$
  update public.downloads set scan_unseen = true where id = p_download_id and not scan_unseen;
$$;

create function public.record_download_scan(p_download_id uuid, p_status public.scan_status, p_hits int)
returns void language plpgsql security definer set search_path = '' as $$
declare
  v_post uuid;
begin
  if p_status = 'pending' then
    return;
  end if;
  if p_hits is null or p_hits < 0 then
    raise exception using errcode = '22023', message = 'invalid_scan_hits';
  end if;
  -- The post first, then its files: two results at once must not both see the other as unfinished.
  select d.post_id into v_post from public.downloads d where d.id = p_download_id;
  perform 1 from public.posts where id = v_post for update;
  update public.downloads
  set scan_status = p_status, scan_checked_at = now(), scan_hits = p_hits,
      scan_report_url = 'https://www.virustotal.com/gui/file/' || file_sha256
  where id = p_download_id and kind = 'file';
  if not found then
    return;
  end if;
  insert into private.download_scan_results (download_id, status, hits) values (p_download_id, p_status, p_hits);

  if p_status = 'flagged' then
    perform private.reject_project(v_post, array['malware_flagged:' || p_hits]);
    return;
  end if;
  update public.posts p
  set review_reasons = private.dedup(
    case when exists (select 1 from public.downloads d
                      where d.post_id = v_post and d.kind = 'file' and d.scan_status = 'pending')
      then p.review_reasons
      else array_remove(array_remove(p.review_reasons, 'malware_scan_pending'), 'scan_stuck') end
    || case when p_status = 'unknown' then array['engines_object:' || p_hits] else '{}'::text[] end)
  where p.id = v_post and p.status in ('draft', 'review');
  if private.project_ready(v_post) then
    perform private.publish_project(v_post);
  end if;
end;
$$;

-- For a moderator: try the files of a stuck post again.
create function public.retry_download_scans(p_post_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform private.require_staff();
  update public.downloads set scan_attempts = 0, scan_checked_at = null
  where post_id = p_post_id and kind = 'file' and scan_status = 'pending';
  update public.posts set review_reasons = array_remove(review_reasons, 'scan_stuck')
  where id = p_post_id and status = 'review';
end;
$$;

-- Only the posting service calls these.
revoke execute on function public.take_download_scan_quota(int) from public, anon, authenticated;
revoke execute on function public.check_project_post(uuid, uuid, uuid) from public, anon, authenticated;
revoke execute on function public.create_project_draft(uuid, jsonb) from public, anon, authenticated;
revoke execute on function public.add_project_download(uuid, uuid, jsonb) from public, anon, authenticated;
revoke execute on function public.claim_download_scan() from public, anon, authenticated;
revoke execute on function public.note_download_unseen(uuid) from public, anon, authenticated;
revoke execute on function public.record_download_scan(uuid, public.scan_status, int) from public, anon, authenticated;
revoke execute on function public.retry_download_scans(uuid) from public, anon, authenticated;
grant execute on function public.take_download_scan_quota(int) to service_role;
grant execute on function public.check_project_post(uuid, uuid, uuid) to service_role;
grant execute on function public.create_project_draft(uuid, jsonb) to service_role;
grant execute on function public.add_project_download(uuid, uuid, jsonb) to service_role;
grant execute on function public.claim_download_scan() to service_role;
grant execute on function public.note_download_unseen(uuid) to service_role;
grant execute on function public.record_download_scan(uuid, public.scan_status, int) to service_role;
grant execute on function public.retry_download_scans(uuid) to service_role;
-- Parts inside: nobody.
revoke execute on function private.github_repo(text) from public;
revoke execute on function private.link_key(text) from public;
revoke execute on function private.owns_download(uuid, text, text) from public;
revoke execute on function private.download_scan_confirmed(uuid) from public;
revoke execute on function private.download_scan_due(public.downloads) from public;
revoke execute on function private.add_download(uuid, jsonb) from public;
revoke execute on function private.project_draft(uuid) from public;
revoke execute on function private.project_ready(uuid) from public;
revoke execute on function private.publish_project(uuid, uuid) from public;
revoke execute on function private.reject_project(uuid, text[], uuid) from public;
revoke execute on function private.confirm_project(uuid) from public;

-- ---------------------------------------------------------------------------
-- Existing functions, unchanged except for a branch for project posts.
-- ---------------------------------------------------------------------------
create or replace function public.confirm_post(p_post_id uuid, p_user_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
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

  if exists (select 1 from public.downloads d where d.post_id = po.id) then
    return private.confirm_project(po.id);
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
  if ver.scan_status = 'pending' then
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

  new_status := case when private.may_auto_publish(ver.id, reasons) then 'live' else 'review' end;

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
$function$;

create or replace function private.discard_draft(p_post_id uuid, p_reason text)
 RETURNS void
 LANGUAGE plpgsql
 SET search_path TO ''
AS $function$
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
  delete from public.downloads where post_id = po.id and status = 'draft';
  delete from public.versions where id = po.version_id and status = 'draft';
  if po.kind in ('new_app', 'modified') then
    delete from public.apps where id = po.app_id and status = 'draft';
  end if;
end;
$function$;

create or replace function public.approve_post(p_post_id uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  po record;
  scan public.scan_status;
begin
  perform private.require_staff();
  select * into po from public.posts where id = p_post_id and status = 'review' for update;
  if not found then
    raise exception using errcode = 'P0001', message = 'post_not_in_review';
  end if;

  if exists (select 1 from public.downloads d where d.post_id = po.id) then
    if exists (select 1 from public.downloads d where d.post_id = po.id and d.scan_status = 'flagged') then
      raise exception using errcode = 'P0001', message = 'malware_flagged';
    elsif exists (select 1 from public.downloads d
                  where d.post_id = po.id and d.kind = 'file' and d.scan_status = 'pending') then
      raise exception using errcode = 'P0001', message = 'scan_not_finished',
        detail = 'The malware scan has not finished yet.';
    end if;
    perform private.publish_project(po.id, auth.uid());
    return;
  end if;

  select v.scan_status into scan from public.versions v where v.id = po.version_id;
  if scan = 'flagged' then
    raise exception using errcode = 'P0001', message = 'malware_flagged';
  elsif scan = 'pending' then
    raise exception using errcode = 'P0001', message = 'scan_not_finished',
      detail = 'The malware scan has not finished yet.';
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
$function$;

create or replace function public.reject_post(p_post_id uuid, p_reasons text[])
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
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

  if exists (select 1 from public.downloads d where d.post_id = po.id) then
    perform private.reject_project(po.id, p_reasons, auth.uid());
    return;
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
$function$;

create or replace function private.request_scans()
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  base   text;
  anon   text;
  secret text;
begin
  select decrypted_secret into base   from vault.decrypted_secrets where name = 'freesail_url';
  select decrypted_secret into anon   from vault.decrypted_secrets where name = 'freesail_anon_key';
  select decrypted_secret into secret from vault.decrypted_secrets where name = 'freesail_scan_secret';
  if base is null or anon is null or secret is null then
    return;
  end if;
  -- Nothing waiting: let the worker sleep.
  if not exists (select 1 from public.versions v where private.scan_due(v))
     and not exists (select 1 from public.downloads d where private.download_scan_due(d)) then
    return;
  end if;
  perform net.http_post(
    url := base || '/functions/v1/ingest/scan',
    headers := jsonb_build_object('content-type', 'application/json',
      'authorization', 'Bearer ' || anon, 'apikey', anon, 'x-freesail-scan-secret', secret),
    body := '{}'::jsonb,
    timeout_milliseconds := 120000
  );
end;
$function$;

-- Projects without a package count too, on either side.
create or replace function public.find_lookalikes(p_name text, p_package text, p_icon_phash bigint, p_user_id uuid)
 RETURNS TABLE(app_id uuid, name text, short_code text, match text)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  with candidate as (
    select public.normalize_name(p_name) as n, private.name_words(p_name) as w
  ),
  other as (
    select a.id, a.name, a.short_code::text as short_code, a.icon_phash,
           public.normalize_name(a.name) as n, private.name_words(a.name) as w
    from public.apps a
    where a.status in ('live', 'review')
      and (p_package is null or a.package_name is distinct from p_package)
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
        and (private.name_contains(c.n, c.w, o.n, o.w) or private.name_contains(o.n, o.w, c.n, c.w)))
      as name_match,
      (p_icon_phash is not null and o.icon_phash is not null
        and bit_count((p_icon_phash # o.icon_phash)::bit(64)) <= 8)
      as icon_match
  ) m
  where m.name_match or m.icon_match;
$function$;
