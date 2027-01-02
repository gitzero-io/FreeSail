-- Updates for everything in the catalog (decision 0044).
--
-- 1. Every live Android app is followed, not only those on GitHub and F-Droid. Uploads never are.
-- 2. Files for other systems are watched for new versions. A new file is read by the worker, scanned, and waits for
--    a moderator. Store pages and websites are watched for still being there.
-- 3. A moderator sees all of it in one place and decides: update_center, publish_updates, skip_updates, check_app_now.
--
-- Nothing found here goes live without a person. The tracker's own automatic publishing (0005) is unchanged and off.
-- Reverse script: backend/supabase/reverse/20270101004000_track_everything.down.sql

-- ---------------------------------------------------------------- 1. Android: follow every app
-- As in 20261231011000, for apps without an owner too, and with the file's own link when it isn't on GitHub or
-- F-Droid: the Edge Function asks the developer's site where it knows how, else looks whether the file changed.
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
    select * from (
      select 1 as choice, 'github_release' as kind, m[1] || '/' || m[2] as locator, m[4] as asset, m[3] as seen
      from regexp_match(v.apk_url, '^https://github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/releases/download/([^/?#]+)/([^/?#]+)$') m
      where m is not null
      union all
      select 2, 'fdroid', m[1], null, m[2]
      from regexp_match(v.apk_url, '^https://f-droid\.org/repo/([A-Za-z0-9_.]+)_([0-9]+)\.apk$') m
      where m[1] = a.package_name
      union all
      select 3, 'url_rolling', v.apk_url, null, null
      where v.apk_url ~ '^https://[A-Za-z0-9.-]+/[^[:space:]@]*$' and char_length(v.apk_url) <= 2048
    ) c order by c.choice limit 1
  ) s
  where a.id = p_app_id and a.status = 'live' and a.source_type in ('apk_url', 'github')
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
  -- A version with another link was listed by hand: the old link has nothing more to say.
  if tg_op = 'UPDATE' and new.latest_version_id is distinct from old.latest_version_id then
    update public.app_sources s set locator = n.apk_url, next_check_at = now()
    from public.versions o, public.versions n
    where s.app_id = new.id and s.kind = 'url_rolling' and o.id = old.latest_version_id and n.id = new.latest_version_id
      and s.locator = o.apk_url and n.apk_url <> o.apk_url
      and n.apk_url ~ '^https://[A-Za-z0-9.-]+/[^[:space:]@]*$' and char_length(n.apk_url) <= 2048;
  end if;
  return null;
end;
$$;
drop trigger apps_follow on public.apps;
create trigger apps_follow after insert or update of status, latest_version_id on public.apps
  for each row when (new.status = 'live' and new.latest_version_id is not null)
  execute function private.apps_follow();

-- Unchanged except: the first look at a link doesn't fetch the file when the developer's site names the listed one.
create or replace function public.record_source_check(
  p_source_id uuid, p_seen text, p_etag text, p_not_modified boolean, p_hold text, p_detail jsonb, p_error text)
returns text
language plpgsql
security definer
set search_path = ''
as $$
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
    when outcome = 'baseline' and s.kind = 'url_rolling' and not exists (
      select 1 from public.apps a join public.versions v on v.id = a.latest_version_id
      where a.id = s.app_id and v.apk_url = p_detail ->> 'apk_url') then 'inspect'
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
$$;

-- The etags kept so far belong to a repository's "latest" release, which may be another product's.
update public.app_sources set etag = null where kind = 'github_release';
select private.follow_app(a.id) from public.apps a where a.status = 'live' and a.latest_version_id is not null;

-- ---------------------------------------------------------------- 2. Everything else
-- Made when an entry is first looked at, so whatever is listed is watched. A new version is a new row in downloads.
create table private.download_checks (
  download_id uuid primary key references public.downloads (id) on delete cascade,
  next_at     timestamptz not null,
  checked_at  timestamptz,
  seen        text check (char_length(seen) <= 100),
  note        text check (note in ('file_changed', 'file_missing_in_release')),
  error       text check (char_length(error) <= 300),
  failures    integer not null default 0 check (failures >= 0)
);

-- A newer file. queued: to be read; waiting: read, in downloads as a draft, scanned there, for a moderator to decide.
create table private.file_updates (
  id           uuid primary key default gen_random_uuid(),
  download_id  uuid not null references public.downloads (id) on delete cascade,
  url          text not null check (url ~ '^https://' and char_length(url) <= 2000),
  version_name text check (char_length(version_name) between 1 and 60),
  status       text not null default 'queued' check (status in ('queued', 'waiting', 'published', 'skipped', 'replaced', 'refused')),
  hold         text,
  new_id       uuid references public.downloads (id) on delete set null,
  attempts     integer not null default 0,
  next_at      timestamptz not null default now(),
  error        text check (char_length(error) <= 300),
  created_at   timestamptz not null default now(),
  decided_at   timestamptz,
  decided_by   uuid references public.users (id) on delete set null,
  unique (download_id, url)   -- a skipped one doesn't come back
);
create index file_updates_open on private.file_updates (next_at) where status in ('queued', 'waiting');
create index file_updates_new on private.file_updates (new_id);
alter table private.download_checks enable row level security; -- no policies: definer functions only
alter table private.file_updates enable row level security;
revoke all on private.download_checks, private.file_updates from public, anon, authenticated;

create function private.download_checks_due()
returns table (download_id uuid, kind public.download_kind, url text, version_name text, file_size bigint, next_at timestamptz)
language sql stable security definer set search_path = '' as $$
  select d.id, d.kind, d.url, d.version_name, d.file_size, c.next_at
  from public.downloads d
  join public.apps a on a.id = d.app_id and a.status = 'live'
  left join private.download_checks c on c.download_id = d.id
  where d.status = 'live' and coalesce(c.next_at, '-infinity') <= now();
$$;

-- Leased for 30 minutes. Sorted by link, so that files of one release are asked about together.
create function public.claim_download_checks(p_limit integer default 20)
returns table (download_id uuid, kind public.download_kind, url text, version_name text, file_size bigint)
language plpgsql security definer set search_path = '' as $$
begin
  return query
    with due as (
      select * from private.download_checks_due() x
      order by date_trunc('hour', x.next_at) nulls first, x.url limit greatest(least(coalesce(p_limit, 20), 40), 0)
    ), leased as (
      insert into private.download_checks as c (download_id, next_at)
      select due.download_id, now() + interval '30 minutes' from due
      on conflict on constraint download_checks_pkey do update set next_at = excluded.next_at
      returning c.download_id
    )
    select due.download_id, due.kind, due.url, due.version_name, due.file_size from due join leased using (download_id);
end $$;

-- Returns found (a newer file, now queued), ok, or error.
create function public.record_download_check(p_download_id uuid, p_seen text, p_url text, p_note text, p_error text)
returns text
language plpgsql security definer set search_path = '' as $$
declare
  d     public.downloads;
  every interval;
  v_id  uuid;
begin
  select * into d from public.downloads where id = p_download_id and status = 'live';
  if not found then
    return 'gone';
  end if;
  every := case when d.kind = 'file' then interval '6 hours' else interval '1 day' end;
  update private.download_checks c
  set checked_at = now(), error = left(p_error, 300),
      seen = case when p_error is null then left(p_seen, 100) else c.seen end,
      note = case when p_error is null then p_note else c.note end,
      failures = case when p_error is null then 0 else c.failures + 1 end,
      next_at = now() + case when p_error is null then every else least(every * power(2, least(c.failures, 4)), interval '1 day') end
  where c.download_id = d.id;
  if p_error is not null then
    return 'error';
  elsif p_url is null or p_url = d.url or d.kind <> 'file' then
    return 'ok';
  end if;
  insert into private.file_updates (download_id, url, version_name)
  values (d.id, p_url, nullif(left(p_seen, 60), '')) on conflict do nothing returning id into v_id;
  if v_id is null then
    return 'ok';
  end if;
  update private.file_updates set status = 'replaced', decided_at = now()
  where download_id = d.id and status = 'queued' and id <> v_id;
  return 'found';
end $$;

create function public.claim_file_read()
returns table (update_id uuid, url text)
language plpgsql security definer set search_path = '' as $$
declare v uuid;
begin
  update private.file_updates set status = 'refused', decided_at = now() where status = 'queued' and attempts >= 5 and next_at <= now();
  select u.id into v
  from private.file_updates u
  join public.downloads d on d.id = u.download_id and d.status = 'live'
  join public.apps a on a.id = d.app_id and a.status = 'live'
  where u.status = 'queued' and u.next_at <= now()
  order by u.next_at limit 1 for update of u skip locked;
  if v is null then return; end if;
  return query
    update private.file_updates u set attempts = u.attempts + 1, next_at = now() + interval '30 minutes' * power(2, u.attempts)
    where u.id = v returning u.id, u.url;
end $$;

-- The same kind of file for the same system. Its processor is the listed one's: the name was matched on it, and an
-- installer for 64-bit Windows is often a 32-bit program itself.
create function public.record_file_read(p_update_id uuid, p_facts jsonb, p_error text, p_final boolean)
returns text
language plpgsql security definer set search_path = '' as $$
declare
  u    private.file_updates;
  d    public.downloads;
  arch text := p_facts ->> 'arch';
  why  text;
  made uuid;
begin
  select * into u from private.file_updates where id = p_update_id and status = 'queued' for update;
  if not found then
    raise exception using errcode = 'P0002', message = 'update_not_found';
  end if;
  select * into d from public.downloads where id = u.download_id;
  if p_error is not null and not coalesce(p_final, false) then
    update private.file_updates set error = left(p_error, 300) where id = u.id;
    return 'retry';
  end if;
  why := case
    when p_error is not null then left(p_error, 300)
    when coalesce(p_facts ->> 'file_sha256', '') !~ '^[0-9a-f]{64}$' or coalesce(p_facts ->> 'file_size', '') !~ '^[1-9][0-9]{0,14}$' then 'bad_facts'
    when p_facts ->> 'format' is distinct from d.format or coalesce(p_facts ->> 'platform', d.platform::text) <> d.platform::text then 'wrong_type'
    when exists (select 1 from public.downloads x where x.file_sha256 = p_facts ->> 'file_sha256' and x.status <> 'rejected') then 'known_file'
  end;
  if why is not null then
    update private.file_updates set status = 'refused', error = why, decided_at = now() where id = u.id;
    return why;
  end if;
  insert into public.downloads (app_id, platform, kind, url, version_name, arch, format, file_sha256, file_size, status)
  values (d.app_id, d.platform, 'file', u.url, u.version_name, d.arch, d.format, p_facts ->> 'file_sha256', (p_facts ->> 'file_size')::bigint, 'draft')
  returning id into made;
  update private.file_updates
  set status = 'waiting', new_id = made, error = null,
      hold = case when arch <> d.arch and d.arch <> 'universal' and not (d.format = 'exe' and arch = 'x86') then 'other_processor:' || arch end
  where id = u.id;
  return 'waiting';
end $$;

-- Unchanged except for the files found here, also when somebody owns the app.
create or replace function private.download_scan_due(d public.downloads)
returns boolean language sql stable set search_path = '' as $$
  select d.kind = 'file'
    and ((d.status = 'review' and d.post_id is not null)
      or (d.status = 'draft' and d.post_id is null
        and (exists (select 1 from public.apps a where a.id = d.app_id and a.owner_id is null)
          or exists (select 1 from private.file_updates u where u.new_id = d.id and u.status = 'waiting'))))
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

-- As scan_policy for an APK (0003).
create function private.download_scan_policy(d public.downloads)
returns text language sql stable set search_path = '' as $$
  select case d.scan_status
    when 'pending' then 'wait' when 'flagged' then 'reject' when 'unknown' then 'review'
    else case when d.scan_unseen and not private.download_scan_confirmed(d.id) then 'wait_second_check' else 'publish' end end;
$$;

create function private.request_updates()
returns void
language plpgsql security definer set search_path = '' as $$
declare
  base   text;
  anon   text;
  secret text;
begin
  select decrypted_secret into base   from vault.decrypted_secrets where name = 'freesail_url';
  select decrypted_secret into anon   from vault.decrypted_secrets where name = 'freesail_anon_key';
  select decrypted_secret into secret from vault.decrypted_secrets where name = 'freesail_scan_secret';
  if base is null or anon is null or secret is null or not (
    exists (select 1 from private.download_checks_due())
    or exists (select 1 from private.file_updates where status = 'queued' and next_at <= now())
  ) then
    return;
  end if;
  perform net.http_post(
    url := base || '/functions/v1/updates',
    headers := jsonb_build_object('content-type', 'application/json',
      'authorization', 'Bearer ' || anon, 'apikey', anon, 'x-freesail-scan-secret', secret),
    body := '{}'::jsonb,
    timeout_milliseconds := 150000);
end $$;
select cron.schedule('freesail-updates', '4-59/10 * * * *', $$ select private.request_updates() $$);

-- ---------------------------------------------------------------- 3. One place to decide
-- A link that names its version or commit, or a one-off file host: a new version can't show up there.
create function private.link_is_fixed(p_url text, p_version text)
returns boolean language sql immutable set search_path = '' as $$
  select p_url ~* '^https://([a-z0-9-]+\.)*(pixeldrain|dropbox|mediafire)\.com/' or p_url ~ '[?&]id=[0-9]+' or p_url ~ '/[0-9a-f]{40}/'
    or (char_length(regexp_replace(p_version, '[^0-9]', '', 'g')) >= 2
      and strpos(regexp_replace(regexp_replace(p_url, '^https://[^/]+', ''), '[^0-9]', '', 'g'), regexp_replace(p_version, '[^0-9]', '', 'g')) > 0);
$$;

-- The TV's "a link to the latest version" (app_source, 20261217004000) isn't true for those: they get no source line.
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
  join public.apps a on a.id = s.app_id
  left join public.versions v on v.id = a.latest_version_id
  where s.app_id = p_app_id and s.enabled and public.is_public_app(p_app_id)
    and not (s.kind = 'url_rolling' and private.link_is_fixed(s.locator, coalesce(v.version_name, '')))
  order by s.created_at
  limit 1;
$$;

create function private.waiting_updates()
returns table (kind text, id uuid, app_id uuid, platform public.platform, item jsonb)
language sql stable security definer set search_path = '' as $$
  select 'android', v.id, a.id, 'android'::public.platform, jsonb_build_object(
    'listed', l.version_name, 'version', v.version_name, 'url', v.apk_url, 'size', v.file_size, 'found_at', v.created_at,
    'scan', public.scan_policy(v.id), 'hits', v.scan_hits, 'report', v.scan_report_url,
    'holds', (select coalesce(jsonb_agg(r), '[]') from unnest(p.review_reasons) r where r like 'tracker_hold:%' or r = 'scan_stuck'),
    'new_permissions', (select coalesce(jsonb_agg(x order by x), '[]') from (select unnest(v.permissions) except select unnest(l.permissions)) n(x)
                        where x like 'android.permission.%'))
  from public.posts p
  join public.versions v on v.id = p.version_id and v.status = 'review'
  join public.apps a on a.id = v.app_id and a.status = 'live'
  left join public.versions l on l.id = a.latest_version_id
  where p.user_id = private.tracker_user() and p.kind = 'update' and p.status = 'review'
    and v.version_code > coalesce(l.version_code, 0)
  union all
  select 'file', u.id, a.id, n.platform, jsonb_build_object(
    'listed', o.version_name, 'version', n.version_name, 'url', n.url, 'size', n.file_size, 'found_at', u.created_at,
    'arch', n.arch, 'format', n.format,
    'scan', private.download_scan_policy(n), 'hits', n.scan_hits, 'report', n.scan_report_url,
    'holds', case when u.hold is null then '[]'::jsonb else jsonb_build_array(u.hold) end
             || case when n.scan_status = 'pending' and n.scan_attempts >= 8 then '["scan_stuck"]'::jsonb else '[]'::jsonb end,
    'new_permissions', '[]'::jsonb)
  from private.file_updates u
  join public.downloads n on n.id = u.new_id and n.status = 'draft'
  join public.downloads o on o.id = u.download_id and o.status = 'live'
  join public.apps a on a.id = o.app_id and a.status = 'live'
  where u.status = 'waiting';
$$;

-- What keeps an entry from being followed: a source that fails three times in a row, a file that was refused, a
-- release without the file.
create function private.update_problems()
returns table (app_id uuid, platform public.platform, problem text, url text, since timestamptz)
language sql stable security definer set search_path = '' as $$
  select a.id, 'android'::public.platform, s.last_error, v.apk_url, s.last_checked_at
  from public.app_sources s join public.apps a on a.id = s.app_id and a.status = 'live'
  join public.versions v on v.id = a.latest_version_id
  where s.enabled and s.consecutive_failures >= 3
  union all
  select a.id, 'android', coalesce(nullif(i.decision, 'refused'), i.error, 'refused'), i.apk_url, i.finished_at
  from public.app_sources s join public.apps a on a.id = s.app_id and a.status = 'live'
  cross join lateral (select * from private.tracker_inspections x where x.source_id = s.id order by x.id desc limit 1) i
  where s.enabled and i.decision in ('refused', 'failed', 'wrong_package', 'wrong_signer')
  union all
  select a.id, d.platform, case when c.failures >= 3 then c.error else c.note end, d.url, c.checked_at
  from private.download_checks c join public.downloads d on d.id = c.download_id and d.status = 'live'
  join public.apps a on a.id = d.app_id and a.status = 'live'
  where c.failures >= 3 or c.note is not null
  union all
  select a.id, d.platform, coalesce(u.error, 'refused'), u.url, u.decided_at
  from private.file_updates u join public.downloads d on d.id = u.download_id and d.status = 'live'
  join public.apps a on a.id = d.app_id and a.status = 'live'
  where u.status = 'refused' and u.error is distinct from 'known_file'
    and not exists (select 1 from private.file_updates x where x.download_id = u.download_id and x.created_at > u.created_at);
$$;

create function public.update_center()
returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
  perform private.require_staff();
  return jsonb_build_object(
    'autopublish', (select t.autopublish from private.tracker_settings t),
    'totals', (select jsonb_agg(x) from (
      select 'android' as platform, count(*) as listed,
             count(*) filter (where exists (select 1 from public.app_sources s where s.app_id = a.id and s.enabled and s.last_checked_at > now() - interval '2 days')) as checked
      from public.apps a where a.status = 'live' and a.latest_version_id is not null
      union all
      select d.platform::text, count(*), count(*) filter (where c.checked_at > now() - interval '2 days')
      from public.downloads d join public.apps a on a.id = d.app_id and a.status = 'live'
      left join private.download_checks c on c.download_id = d.id
      where d.status = 'live' group by d.platform order by 1) x),
    'queued', (select count(*) from private.file_updates where status = 'queued') + (select count(*) from private.tracker_inspections where status = 'queued'),
    'waiting', (select coalesce(jsonb_agg(w.item || jsonb_build_object('kind', w.kind, 'id', w.id, 'app_id', w.app_id, 'platform', w.platform,
                  'name', a.name, 'icon_url', a.icon_url) order by lower(a.name), w.platform, w.item ->> 'found_at' desc), '[]')
                from private.waiting_updates() w join public.apps a on a.id = w.app_id),
    'problems', (select coalesce(jsonb_agg(jsonb_build_object('app_id', p.app_id, 'name', a.name, 'platform', p.platform, 'problem', p.problem,
                  'url', p.url, 'since', p.since) order by lower(a.name), p.platform), '[]')
                from private.update_problems() p join public.apps a on a.id = p.app_id),
    'by_hand', (select coalesce(jsonb_agg(jsonb_build_object('app_id', a.id, 'name', a.name, 'version', v.version_name, 'url', v.apk_url,
                  'listed_at', v.created_at) order by v.created_at), '[]')
                from public.apps a join public.versions v on v.id = a.latest_version_id
                where a.status = 'live' and (a.source_type = 'upload'
                  or not exists (select 1 from public.app_sources s where s.app_id = a.id and s.enabled)
                  or exists (select 1 from public.app_sources s where s.app_id = a.id and s.enabled and s.kind = 'url_rolling' and s.last_checked_at is not null
                             and private.link_is_fixed(s.locator, v.version_name)
                             and not exists (select 1 from private.source_checks c where c.source_id = s.id and c.detail ? 'version')))));
end $$;

-- Publishes what a moderator picked. Only with a clean scan, the listed signer and a higher version; what was held
-- because its file changed name may pass, since a person looked. Returns what went live: the rest keeps waiting.
create function public.publish_updates(p_versions uuid[], p_files uuid[])
returns table (name text, version_name text)
language plpgsql security definer set search_path = '' as $$
declare
  c record;
begin
  perform private.require_staff();
  for c in
    select distinct on (v.app_id) p.id as post_id, v.id as version_id, v.app_id, v.version_code, a.name as app, v.version_name as ver
    from public.posts p
    join public.versions v on v.id = p.version_id and v.status = 'review'
    join public.apps a on a.id = v.app_id and a.status = 'live'
    where v.id = any (p_versions) and p.user_id = private.tracker_user() and p.kind = 'update' and p.status = 'review'
      and not exists (select 1 from unnest(p.review_reasons) r
                      where r not in ('tracker_update', 'malware_scan_pending') and r not like 'tracker_hold:%')
      and v.cert_sha256 = a.cert_sha256 and public.scan_policy(v.id) = 'publish'
      and v.version_code > coalesce((select max(x.version_code) from public.versions x where x.app_id = a.id and x.status = 'live'), 0)
    order by v.app_id, v.version_code desc
  loop
    update public.posts set status = 'live', reviewed_by = auth.uid(), reviewed_at = now() where id = c.post_id;
    update public.versions set status = 'live' where id = c.version_id;
    -- Older ones still waiting have nothing left to offer.
    update public.posts p set status = 'rejected', rejection_reasons = array['superseded'], reviewed_by = auth.uid(), reviewed_at = now()
    from public.versions v
    where v.id = p.version_id and v.app_id = c.app_id and v.version_code < c.version_code
      and p.user_id = private.tracker_user() and p.status = 'review';
    update public.versions v set status = 'rejected'
    where v.app_id = c.app_id and v.status = 'review' and v.version_code < c.version_code
      and exists (select 1 from public.posts p where p.version_id = v.id and p.status = 'rejected' and p.user_id = private.tracker_user());
    name := c.app; version_name := c.ver;
    return next;
  end loop;

  for c in
    select u.id as update_id, u.created_at, n.id as new_id, n.app_id, n.platform, n.arch, n.format, a.name as app, n.version_name as ver
    from private.file_updates u
    join public.downloads n on n.id = u.new_id and n.status = 'draft'
    join public.apps a on a.id = n.app_id and a.status = 'live'
    where u.id = any (p_files) and u.status = 'waiting' and private.download_scan_policy(n) = 'publish'
    order by u.created_at
    for update of u
  loop
    update public.downloads o set status = 'removed'
    where o.app_id = c.app_id and o.platform = c.platform and o.kind = 'file' and o.arch = c.arch and o.format = c.format and o.status = 'live';
    update public.downloads set status = 'live' where id = c.new_id;
    update private.file_updates set status = 'published', decided_at = now(), decided_by = auth.uid() where id = c.update_id;
    -- Other versions of the same file: nothing waits behind a listing that is gone.
    with others as (
      update private.file_updates u set status = 'replaced', decided_at = now(), decided_by = auth.uid()
      from public.downloads o
      where o.id = u.download_id and o.app_id = c.app_id and o.platform = c.platform and o.arch = c.arch and o.format = c.format
        and u.status in ('queued', 'waiting') and u.created_at <= c.created_at
      returning u.new_id)
    update public.downloads d set status = 'rejected' from others where d.id = others.new_id and d.status = 'draft';
    name := c.app; version_name := c.ver;
    return next;
  end loop;
end $$;

-- Not this version. The next one is offered again. Returns how many were put aside.
create function public.skip_updates(p_versions uuid[], p_files uuid[])
returns integer
language plpgsql security definer set search_path = '' as $$
declare
  n integer;
  m integer;
begin
  perform private.require_staff();
  with put as (
    update public.posts p set status = 'rejected', rejection_reasons = array['skipped'], reviewed_by = auth.uid(), reviewed_at = now()
    where p.version_id = any (p_versions) and p.user_id = private.tracker_user() and p.kind = 'update' and p.status = 'review'
    returning p.version_id)
  update public.versions v set status = 'rejected' from put where v.id = put.version_id and v.status = 'review';
  get diagnostics n = row_count;
  with put as (
    update private.file_updates u set status = 'skipped', decided_at = now(), decided_by = auth.uid()
    where u.id = any (p_files) and u.status = 'waiting' returning u.new_id)
  update public.downloads d set status = 'rejected' from put where d.id = put.new_id and d.status = 'draft';
  get diagnostics m = row_count;
  return n + m;
end $$;

-- Looks at one app's sources at the next run, instead of in up to a day.
create function public.check_app_now(p_app_id uuid)
returns void
language plpgsql security definer set search_path = '' as $$
begin
  perform private.require_staff();
  update public.app_sources set next_check_at = now() where app_id = p_app_id and enabled;
  update private.download_checks c set next_at = now() from public.downloads d where d.id = c.download_id and d.app_id = p_app_id;
end $$;

-- Once a day, when something is ready or broke since yesterday.
create function private.send_update_digest()
returns void
language plpgsql security definer set search_path = '' as $$
declare
  ready  integer := (select count(*) from private.waiting_updates() w where w.item ->> 'scan' = 'publish');
  apps   integer := (select count(distinct w.app_id) from private.waiting_updates() w where w.item ->> 'scan' = 'publish');
  broken integer := (select count(*) from private.update_problems() p where p.since > now() - interval '1 day');
begin
  if ready > 0 or broken > 0 then
    perform private.alert_tracker('FreeSail updates', format(
      '%s updates for %s apps are ready. %s entries have a problem. https://gitzero-io.github.io/FreeSail/updates/', ready, apps, broken));
  end if;
end $$;
select cron.schedule('freesail-update-digest', '5 15 * * *', $$ select private.send_update_digest() $$);

-- ---------------------------------------------------------------- who may call what
revoke execute on function private.download_checks_due(), private.request_updates(), private.link_is_fixed(text, text), private.waiting_updates(),
  private.update_problems(), private.send_update_digest(), private.download_scan_policy(public.downloads) from public, anon, authenticated;
revoke execute on function public.claim_download_checks(integer), public.record_download_check(uuid, text, text, text, text), public.claim_file_read(),
  public.record_file_read(uuid, jsonb, text, boolean) from public, anon, authenticated;
grant execute on function public.claim_download_checks(integer), public.record_download_check(uuid, text, text, text, text), public.claim_file_read(),
  public.record_file_read(uuid, jsonb, text, boolean) to service_role;
-- Moderators are signed in; the functions check.
revoke execute on function public.update_center(), public.publish_updates(uuid[], uuid[]), public.skip_updates(uuid[], uuid[]), public.check_app_now(uuid) from public, anon;
grant execute on function public.update_center(), public.publish_updates(uuid[], uuid[]), public.skip_updates(uuid[], uuid[]), public.check_app_now(uuid) to authenticated;
