-- No Android file goes live without a finished, recorded malware scan (decision 0027).
--
-- 1. create_draft() threw away the result of the VirusTotal lookup made at posting time (hits, time, report link).
--    TubPlayer and FCTV33 looked unscanned for that reason. It now records it.
-- 2. The results missing from older versions are filled in.
-- 3. A trigger refuses any version that goes live without a finished scan, however it is published.
-- 4. FCTV33 is hidden: its download link now serves a file three engines flag.
-- Reverse script: backend/supabase/reverse/20261230006000_scan_gate.down.sql

-- The engines that objected, from a post's reasons ('scanner_hits:2'). None listed = 0.
create function private.scan_hits_in(p_reasons text[])
returns int
language sql
immutable
set search_path = ''
as $$
  select coalesce(max(substring(r from '^scanner_hits:([0-9]+)$')::int), 0) from unnest(p_reasons) r;
$$;

-- As before, plus the recorded scan.
create or replace function public.create_draft(p_user_id uuid, p jsonb)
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

  -- Keep the result of the lookup made at posting time: hits, time, report link and log.
  -- No post exists yet, so this can't publish anything.
  if coalesce(p ->> 'scan_status', 'pending') <> 'pending' then
    perform public.record_scan(v_ver, (p ->> 'scan_status')::public.scan_status, private.scan_hits_in(reasons));
  end if;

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

-- ---------------------------------------------------------------- older versions
-- Clean means no engine objected. For the others the count is in the post's reasons.
-- A result without a time came from the lookup made when the version was posted.
update public.versions v
set scan_hits = coalesce(v.scan_hits, h.hits),
    scan_checked_at = coalesce(v.scan_checked_at, v.created_at),
    scan_report_url = 'https://www.virustotal.com/gui/file/' || v.file_sha256
from (
  select x.id, case when x.scan_status = 'clean' then 0 else (
    select nullif(max(private.scan_hits_in(p.review_reasons)), 0) from public.posts p where p.version_id = x.id) end as hits
  from public.versions x
  where x.scan_status in ('clean', 'unknown') and x.scan_report_url is null
) h
where h.id = v.id and h.hits is not null;

-- ---------------------------------------------------------------- the gate
-- scan_policy: 'publish' = clean, and checked twice if VirusTotal had never seen the file;
-- 'review' = one or two engines object, which the owner allows (decision 0013).
create function private.versions_need_scan()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if public.scan_policy(new.id) not in ('publish', 'review')
     or new.scan_checked_at is null or new.scan_hits is null or new.scan_report_url is null then
    raise exception using errcode = 'P0001',
      message = case when new.scan_status = 'flagged' then 'malware_flagged' else 'scan_not_finished' end,
      detail = 'An Android file needs a finished, recorded malware scan before it goes live.';
  end if;
  return null;
end;
$$;
revoke execute on function private.versions_need_scan(), private.scan_hits_in(text[]) from public, anon, authenticated;

-- After, not before: scan_policy() reads the saved row. A scan being redone on a live version is left alone.
create trigger versions_need_scan_insert after insert on public.versions
  for each row when (new.status = 'live') execute function private.versions_need_scan();
create trigger versions_need_scan_update after update of status on public.versions
  for each row when (new.status = 'live' and old.status is distinct from new.status)
  execute function private.versions_need_scan();

-- ---------------------------------------------------------------- FCTV33
-- 'review' rather than 'removed': hidden everywhere, but the code (69542) is kept, so this can be undone.
update public.apps set status = 'review' where package_name = 'com.fctv77.app' and status = 'live';
