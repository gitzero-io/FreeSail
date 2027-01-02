-- Undo 20270101004000. Updates waiting for a moderator stop waiting; what was published stays. Sources added for apps
-- on GitHub and F-Droid stay (enabled = false switches one off); the others go.
-- Undeploy the Edge Function updates as well: supabase functions delete updates.
begin;
select cron.unschedule('freesail-updates');
select cron.unschedule('freesail-update-digest');
drop function public.check_app_now(uuid), public.skip_updates(uuid[], uuid[]), public.publish_updates(uuid[], uuid[]), public.update_center();
drop function private.send_update_digest(), private.update_problems(), private.waiting_updates();
create or replace function public.app_source(p_app_id uuid)
returns table (kind text, domain text)
language sql
stable
security definer
set search_path = ''
as $$
  select s.kind,
         case s.kind
           when 'github_release' then 'github.com'
           when 'fdroid' then 'f-droid.org'
           else lower(substring(s.locator from '^https://([^/:]+)'))
         end
  from public.app_sources s
  where s.app_id = p_app_id and s.enabled and public.is_public_app(p_app_id)
  order by s.created_at
  limit 1;
$$;
drop function private.link_is_fixed(text, text), private.request_updates(), private.download_scan_policy(public.downloads);
create or replace function private.download_scan_due(d public.downloads)
returns boolean language sql stable set search_path = '' as $$
  select d.kind = 'file'
    and ((d.status = 'review' and d.post_id is not null)
      or (d.status = 'draft' and d.post_id is null
        and exists (select 1 from public.apps a where a.id = d.app_id and a.owner_id is null)))
    and (
    (d.scan_status = 'pending' and d.scan_attempts < 8
      and (d.scan_checked_at is null
        or d.scan_checked_at < now() - interval '10 minutes' * power(2, greatest(d.scan_attempts - 1, 0))))
    or (d.scan_status = 'clean' and d.scan_unseen
      and d.scan_checked_at < now() - interval '30 minutes'
      and not private.download_scan_confirmed(d.id)
      and (select count(*) < 4 and min(r.checked_at) <= now() - interval '60 minutes'
           from private.download_scan_results r where r.download_id = d.id and r.status = 'clean')));
$$;
update public.downloads d set status = 'rejected' from private.file_updates u where u.new_id = d.id and u.status = 'waiting' and d.status = 'draft';
drop function public.record_file_read(uuid, jsonb, text, boolean), public.claim_file_read(), public.record_download_check(uuid, text, text, text, text),
  public.claim_download_checks(integer), private.download_checks_due();
drop table private.file_updates, private.download_checks;
delete from public.app_sources where kind = 'url_rolling' and created_at >= (select min(created_at) from public.app_sources s where s.kind = 'url_rolling'
  and s.app_id = (select id from public.apps where package_name = 'org.videolan.vlc'));
CREATE OR REPLACE FUNCTION public.record_source_check(p_source_id uuid, p_seen text, p_etag text, p_not_modified boolean, p_hold text, p_detail jsonb, p_error text)
 RETURNS text
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  s       public.app_sources;
  outcome text;
  v_would text;
  v_url   text;
begin
  select * into s from public.app_sources where id = p_source_id for update;
  if not found then
    raise exception using errcode = 'P0002', message = 'source_not_found';
  end if;

  if p_error is not null then
    outcome := 'error';
  elsif coalesce(p_not_modified, false) then
    outcome := 'unchanged';
  elsif p_seen is null then
    outcome := 'unknown';
  elsif s.last_seen is null then
    outcome := 'baseline';
  elsif p_seen = s.last_seen then
    outcome := 'unchanged';
  else
    outcome := 'changed';
  end if;
  v_would := case
    when outcome = 'changed' and p_hold is not null then 'hold'
    when outcome in ('changed', 'unknown') then 'inspect'
    -- The file behind a latest-only link may have changed since it was listed.
    when outcome = 'baseline' and s.kind = 'url_rolling' then 'inspect'
  end;

  insert into private.source_checks (source_id, outcome, seen, would, detail, error)
  values (s.id, outcome, left(p_seen, 500), v_would,
    coalesce(p_detail, '{}'::jsonb) || case when p_hold is null then '{}'::jsonb else jsonb_build_object('hold', p_hold) end,
    left(p_error, 300));

  if outcome = 'error' then
    update public.app_sources
    set last_checked_at = now(), last_error = left(p_error, 300), consecutive_failures = s.consecutive_failures + 1,
        next_check_at = now() + least(s.check_interval * power(2, least(s.consecutive_failures, 6)), interval '1 day')
    where id = s.id;
  else
    update public.app_sources
    set last_checked_at = now(), last_error = null, consecutive_failures = 0,
        last_seen = case when outcome in ('baseline', 'changed') then left(p_seen, 500) else s.last_seen end,
        etag = coalesce(left(p_etag, 300), s.etag),
        next_check_at = now() + case when outcome = 'unknown' then greatest(s.check_interval, interval '1 day') else s.check_interval end
    where id = s.id;
  end if;

  -- Queue the file. A lower F-Droid version is never fetched.
  v_url := coalesce(p_detail ->> 'apk_url', case when s.kind = 'url_rolling' then s.locator end);
  if v_would is not null and coalesce(p_hold, '') <> 'lower_version'
     and v_url ~ '^https://' and char_length(v_url) <= 2048 then
    insert into private.tracker_inspections (source_id, apk_url, expected, hold)
    values (s.id, v_url, coalesce(p_detail, '{}'::jsonb), p_hold)
    on conflict (source_id) where status = 'queued'
    do update set apk_url = excluded.apk_url, expected = excluded.expected, hold = excluded.hold,
                  attempts = 0, next_attempt_at = now(), error = null;
  end if;
  return outcome;
end;
$function$;
create or replace function private.follow_app(p_app_id uuid)
returns void
language sql
security definer
set search_path = ''
as $$
  insert into public.app_sources (app_id, kind, locator, asset_name, last_seen)
  select a.id, s.kind, s.locator, s.asset, s.seen
  from public.apps a
  join public.versions v on v.id = a.latest_version_id
  cross join lateral (
    select 'github_release' as kind, m[1] || '/' || m[2] as locator, m[4] as asset, m[3] as seen
    from regexp_match(v.apk_url, '^https://github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/releases/download/([^/?#]+)/([^/?#]+)$') m
    where m is not null
    union all
    select 'fdroid', m[1], null, m[2]
    from regexp_match(v.apk_url, '^https://f-droid\.org/repo/([A-Za-z0-9_.]+)_([0-9]+)\.apk$') m
    where m[1] = a.package_name
  ) s
  where a.id = p_app_id and a.status = 'live' and a.owner_id is not null and a.source_type in ('apk_url', 'github')
    and not exists (select 1 from public.app_sources x where x.app_id = a.id)
  on conflict do nothing;
$$;
create or replace function private.apps_follow()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform private.follow_app(new.id);
  return null;
end;
$$;
drop trigger apps_follow on public.apps;
create trigger apps_follow after insert or update of status, latest_version_id on public.apps
  for each row when (new.status = 'live' and new.latest_version_id is not null and new.owner_id is not null)
  execute function private.apps_follow();
commit;
