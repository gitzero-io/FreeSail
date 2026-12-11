-- Every submission is scanned by VirusTotal (SPEC §5.5).
--
-- A cron job calls POST /ingest/scan every 5 minutes. It looks up pending
-- files, has the worker upload those VirusTotal has never seen, and records
-- the results. A post can't be approved until its file has a result.

create extension if not exists pg_net;

alter table public.versions add column scan_attempts int not null default 0;

-- VirusTotal requests per UTC day. Its free key allows 500; stop at 400.
create table private.scan_usage (
  day  date primary key,
  used int not null default 0
);

-- Count p_n requests against today's cap. False (nothing counted) if they don't fit.
create function public.take_scan_quota(p_n int)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  today date := (now() at time zone 'utc')::date;
begin
  insert into private.scan_usage (day) values (today) on conflict do nothing;
  update private.scan_usage set used = used + p_n where day = today and used + p_n <= 400;
  return found;
end;
$$;

-- Ready for another try? Waits 10, 20, 40... minutes between tries and gives
-- up after 8 (about 21 hours), so a dead link can't use up the daily cap.
create function private.scan_due(v public.versions)
returns boolean
language sql
stable
set search_path = ''
as $$
  select v.scan_status = 'pending' and v.status in ('draft', 'review') and v.scan_attempts < 8
    and (v.scan_checked_at is null
      or v.scan_checked_at < now() - interval '10 minutes' * power(2, greatest(v.scan_attempts - 1, 0)));
$$;

-- Claim the next file to look up (one request), or nothing once today's cap
-- is reached. Only claimed tries count toward giving up.
create function public.claim_scan()
returns table (version_id uuid, file_sha256 text, apk_url text)
language plpgsql
security definer
set search_path = ''
as $$
declare
  next_id uuid;
begin
  -- Tell the reviewer about files that never finished.
  update public.posts p
  set review_reasons = p.review_reasons || 'scan_stuck'::text
  from public.versions v
  where v.id = p.version_id and v.scan_status = 'pending' and v.scan_attempts >= 8
    and p.status = 'review' and not 'scan_stuck' = any(p.review_reasons);

  select v.id into next_id
  from public.versions v
  where private.scan_due(v)
  order by v.scan_checked_at nulls first, v.created_at
  limit 1
  for update skip locked;
  if next_id is null or not public.take_scan_quota(1) then
    return;
  end if;

  return query
    update public.versions v
    set scan_checked_at = now(), scan_attempts = v.scan_attempts + 1
    where v.id = next_id
    returning v.id, v.file_sha256::text, v.apk_url;
end;
$$;

-- Give a stuck file a fresh set of tries (run by the operator).
create function public.retry_scan(p_version_id uuid)
returns void
language sql
security definer
set search_path = ''
as $$
  update public.versions set scan_attempts = 0, scan_checked_at = null
  where id = p_version_id and scan_status = 'pending';
  update public.posts set review_reasons = array_remove(review_reasons, 'scan_stuck')
  where version_id = p_version_id and status = 'review';
$$;

-- Save a finished result, and show the reviewer what was found.
create function public.record_scan(p_version_id uuid, p_status public.scan_status, p_hits int)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if p_status = 'pending' then
    return;
  end if;
  update public.versions set scan_status = p_status, scan_checked_at = now() where id = p_version_id;
  update public.posts
  set review_reasons = array_remove(array_remove(review_reasons, 'malware_scan_pending'), 'scan_stuck')
    || case p_status
         when 'flagged' then array['malware_flagged:' || p_hits]
         when 'unknown' then array['scanner_hits:' || p_hits]
         else '{}'::text[]
       end
  where version_id = p_version_id and status in ('draft', 'review');
end;
$$;

revoke execute on function public.take_scan_quota(int) from public, anon, authenticated;
revoke execute on function public.claim_scan() from public, anon, authenticated;
revoke execute on function public.retry_scan(uuid) from public, anon, authenticated;
revoke execute on function public.record_scan(uuid, public.scan_status, int) from public, anon, authenticated;
grant execute on function public.take_scan_quota(int) to service_role;
grant execute on function public.claim_scan() to service_role;
grant execute on function public.retry_scan(uuid) to service_role;
grant execute on function public.record_scan(uuid, public.scan_status, int) to service_role;

-- Same as before, plus the scan check.
create or replace function public.approve_post(p_post_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  po record;
  scan public.scan_status;
begin
  perform private.require_staff();
  select * into po from public.posts where id = p_post_id and status = 'review' for update;
  if not found then
    raise exception using errcode = 'P0001', message = 'post_not_in_review';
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
$$;

-- The address and secrets live in Vault, not here. Until they're added
-- (freesail_url, freesail_anon_key, freesail_scan_secret), this does nothing.
create function private.request_scans()
returns void
language plpgsql
security definer
set search_path = ''
as $$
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
  if not exists (select 1 from public.versions v where private.scan_due(v)) then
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
$$;

revoke execute on function private.request_scans() from public, anon, authenticated;

select cron.schedule('freesail-scan-submissions', '*/5 * * * *', $$ select private.request_scans() $$);
