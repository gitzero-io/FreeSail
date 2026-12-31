-- The other builds of a version: one APK per processor (decision 0039, issue #125).
--
-- A version lists one file. Many projects publish several beside it in the same GitHub release (arm64-v8a,
-- armeabi-v7a, universal). They are found here, read by the worker and scanned like any other file, and offered only
-- when all of that is done: a build is public once its status is 'live'. The version's own file is unchanged, and
-- nothing here can publish, change or hide a version.
--
-- A job every 10 minutes calls the Edge Function builds, which does one step of each kind:
--   look  claim_build_looks -> record_build_look     which builds the release has (GitHub's API only)
--   read  claim_build_read  -> record_build_read     package, signer and hash of one build
--   scan  claim_build_scan  -> record_build_scan     VirusTotal, from the quota of files for other systems
-- Reverse script: backend/supabase/reverse/20261231012000_version_builds.down.sql

create table public.version_builds (
  id              uuid primary key default gen_random_uuid(),
  version_id      uuid not null references public.versions (id) on delete cascade,
  abi             text not null check (abi in ('arm64-v8a', 'armeabi-v7a', 'x86_64', 'x86', 'universal')),
  apk_url         text not null check (apk_url ~ '^https://github\.com/' and char_length(apk_url) <= 2048),
  -- Read from the file.
  version_code    bigint check (version_code > 0),
  min_sdk         integer check (min_sdk between 1 and 100),
  file_sha256     public.sha256_hex,
  file_size       bigint check (file_size > 0),
  cert_sha256     public.sha256_hex,
  scan_status     public.scan_status not null default 'pending',
  scan_checked_at timestamptz,
  scan_hits       integer check (scan_hits >= 0),
  -- draft: to be read; review: waits for its scan; live: offered; rejected: not this app, or an engine objects
  status          public.listing_status not null default 'draft',
  created_at      timestamptz not null default now(),
  unique (version_id, abi),
  constraint version_builds_live_is_checked check (status <> 'live' or
    (version_code is not null and file_sha256 is not null and file_size is not null and cert_sha256 is not null
      and scan_status = 'clean' and scan_hits is not null and scan_checked_at is not null))
);
alter table public.version_builds enable row level security;
revoke all on public.version_builds from public, anon, authenticated;
grant select on public.version_builds to anon, authenticated;
-- The versions in here are filtered by their own policy: hidden with the version, its app, and 18+.
create policy version_builds_read on public.version_builds for select to anon, authenticated
  using (status = 'live' and exists (select 1 from public.versions v where v.id = version_id and v.status = 'live'));

-- The work left, apart from what the public can read.
create table private.build_looks (
  version_id uuid primary key references public.versions (id) on delete cascade,
  attempts   integer not null default 0,
  next_at    timestamptz not null default now(),
  done_at    timestamptz,
  error      text check (char_length(error) <= 300)
);
create table private.build_work (
  build_id      uuid primary key references public.version_builds (id) on delete cascade,
  reads         integer not null default 0,
  scans         integer not null default 0,
  next_at       timestamptz not null default now(),
  unseen        boolean not null default false,   -- new to VirusTotal: needs two clean results an hour apart (0003)
  first_clean   timestamptz,
  error         text check (char_length(error) <= 300)
);
alter table private.build_looks enable row level security;
alter table private.build_work enable row level security;
revoke all on private.build_looks, private.build_work from public, anon, authenticated;

-- ---------------------------------------------------------------- look
-- The listed version of live apps whose file is on a GitHub release.
create function private.builds_to_look_at()
returns table (version_id uuid, apk_url text, next_at timestamptz, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
  select v.id, v.apk_url, coalesce(l.next_at, '-infinity'), v.created_at
  from public.apps a
  join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  left join private.build_looks l on l.version_id = v.id
  where a.status = 'live' and a.source_type in ('apk_url', 'github')
    and v.apk_url ~ '^https://github\.com/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/releases/download/[^/?#]+/[^/?#]+$'
    and l.done_at is null and coalesce(l.attempts, 0) < 5;
$$;

create function public.claim_build_looks(p_limit integer default 10)
returns table (version_id uuid, apk_url text)
language plpgsql security definer set search_path = '' as $$
begin
  return query
    with due as (
      select b.version_id, b.apk_url from private.builds_to_look_at() b where b.next_at <= now()
      order by b.created_at desc limit greatest(least(coalesce(p_limit, 10), 20), 0)
    ), leased as (
      insert into private.build_looks as l (version_id, attempts, next_at)
      select d.version_id, 1, now() + interval '1 hour' from due d
      on conflict on constraint build_looks_pkey do update set attempts = l.attempts + 1, next_at = now() + interval '1 hour' * power(2, l.attempts)
      returning l.version_id
    )
    select d.version_id, d.apk_url from due d join leased using (version_id);
end $$;

-- p_builds: [{"abi", "url"}], empty when the release has only the listed file.
create function public.record_build_look(p_version_id uuid, p_builds jsonb, p_error text)
returns integer
language plpgsql security definer set search_path = '' as $$
declare n integer := 0;
begin
  if p_error is not null then
    update private.build_looks set error = left(p_error, 300) where version_id = p_version_id;
    return 0;
  end if;
  with added as (
    insert into public.version_builds (version_id, abi, apk_url)
    select p_version_id, b ->> 'abi', b ->> 'url' from jsonb_array_elements(p_builds) b
    on conflict (version_id, abi) do nothing returning id
  ), work as (
    insert into private.build_work (build_id) select id from added returning 1
  )
  select count(*) into n from work;
  update private.build_looks set done_at = now(), error = null where version_id = p_version_id;
  return n;
end $$;

-- ---------------------------------------------------------------- read
create function public.claim_build_read()
returns table (build_id uuid, apk_url text)
language plpgsql security definer set search_path = '' as $$
declare v uuid;
begin
  select b.id into v
  from public.version_builds b
  join private.build_work w on w.build_id = b.id
  join public.apps a on a.latest_version_id = b.version_id and a.status = 'live'
  where b.status = 'draft' and w.reads < 5 and w.next_at <= now()
  order by w.next_at limit 1 for update of w skip locked;
  if v is null then return; end if;
  update private.build_work w set reads = w.reads + 1, next_at = now() + interval '30 minutes' * power(2, w.reads) where w.build_id = v;
  return query select b.id, b.apk_url from public.version_builds b where b.id = v;
end $$;

-- The same app, from the same signer, and not a file FreeSail lists already. Returns the decision.
create function public.record_build_read(p_build_id uuid, p_facts jsonb, p_error text, p_final boolean)
returns text
language plpgsql security definer set search_path = '' as $$
declare
  a public.apps;
  why text;
begin
  select x.* into a from public.apps x
  join public.versions v on v.app_id = x.id
  join public.version_builds b on b.version_id = v.id
  where b.id = p_build_id and b.status = 'draft' for update of b;
  if not found then
    raise exception using errcode = 'P0002', message = 'build_not_found';
  end if;
  if p_error is not null and not coalesce(p_final, false) then
    update private.build_work set error = left(p_error, 300) where build_id = p_build_id;
    return 'retry';
  end if;
  why := case
    when p_error is not null then left(p_error, 300)
    when p_facts ->> 'package_name' is distinct from a.package_name then 'wrong_package'
    when p_facts ->> 'cert_sha256' is distinct from a.cert_sha256::text then 'wrong_signer'
    when coalesce(p_facts ->> 'file_sha256', '') !~ '^[0-9a-f]{64}$'
      or coalesce(p_facts ->> 'version_code', '') !~ '^[1-9][0-9]{0,17}$'
      or coalesce(p_facts ->> 'file_size', '') !~ '^[1-9][0-9]{0,14}$' then 'bad_facts'
    when exists (select 1 from public.versions v where v.file_sha256 = p_facts ->> 'file_sha256') then 'known_file'
  end;
  if why is not null then
    update public.version_builds set status = 'rejected' where id = p_build_id;
    update private.build_work set error = why where build_id = p_build_id;
    return why;
  end if;
  update public.version_builds
  set status = 'review', version_code = (p_facts ->> 'version_code')::bigint, file_sha256 = p_facts ->> 'file_sha256',
      file_size = (p_facts ->> 'file_size')::bigint, cert_sha256 = p_facts ->> 'cert_sha256',
      min_sdk = case when p_facts ->> 'min_sdk' ~ '^[0-9]{1,2}$' then nullif((p_facts ->> 'min_sdk')::int, 0) end
  where id = p_build_id;
  update private.build_work set next_at = now(), error = null where build_id = p_build_id;
  return 'read';
end $$;

-- ---------------------------------------------------------------- scan
create function public.claim_build_scan()
returns table (build_id uuid, file_sha256 text, apk_url text)
language plpgsql security definer set search_path = '' as $$
declare v uuid;
begin
  select b.id into v
  from public.version_builds b
  join private.build_work w on w.build_id = b.id
  join public.apps a on a.latest_version_id = b.version_id and a.status = 'live'
  where b.status = 'review' and b.scan_status in ('pending', 'clean') and w.scans < 10 and w.next_at <= now()
  order by w.next_at limit 1 for update of w skip locked;
  if v is null or not public.take_download_scan_quota(1) then return; end if;
  update private.build_work w set scans = w.scans + 1, next_at = now() + interval '10 minutes' * power(2, least(w.scans, 5)) where w.build_id = v;
  return query select b.id, b.file_sha256::text, b.apk_url from public.version_builds b where b.id = v;
end $$;

create function public.note_build_unseen(p_build_id uuid)
returns void language sql security definer set search_path = '' as $$
  update private.build_work set unseen = true where build_id = p_build_id;
$$;

-- Only a clean build is offered, stricter than a version: there is another file to install.
create function public.record_build_scan(p_build_id uuid, p_status public.scan_status, p_hits integer)
returns text
language plpgsql security definer set search_path = '' as $$
declare
  w  private.build_work;
  ok boolean;
begin
  if p_status = 'pending' then return 'pending'; end if;
  if p_hits is null or p_hits < 0 then
    raise exception using errcode = '22023', message = 'invalid_scan_hits';
  end if;
  select * into w from private.build_work where build_id = p_build_id for update;
  if not found or not exists (select 1 from public.version_builds where id = p_build_id and status = 'review') then
    return 'not_waiting';
  end if;
  ok := p_status = 'clean' and (not w.unseen or w.first_clean <= now() - interval '60 minutes');
  update public.version_builds
  set scan_status = p_status, scan_hits = p_hits, scan_checked_at = now(),
      status = case when p_status <> 'clean' then 'rejected' when ok then 'live' else 'review' end::public.listing_status
  where id = p_build_id;
  if p_status <> 'clean' then
    update private.build_work set error = p_status || ':' || p_hits where build_id = p_build_id;
    return 'rejected';
  elsif ok then
    return 'live';
  end if;
  update private.build_work set first_clean = coalesce(first_clean, now()), next_at = coalesce(first_clean, now()) + interval '61 minutes' where build_id = p_build_id;
  return 'second_check';
end $$;

-- ---------------------------------------------------------------- the job
create function private.request_builds()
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
    exists (select 1 from private.builds_to_look_at() b where b.next_at <= now())
    or exists (select 1 from private.build_work w join public.version_builds b on b.id = w.build_id
               where w.next_at <= now() and (b.status = 'draft' and w.reads < 5 or b.status = 'review' and w.scans < 10))
  ) then
    return;
  end if;
  perform net.http_post(
    url := base || '/functions/v1/builds',
    headers := jsonb_build_object('content-type', 'application/json',
      'authorization', 'Bearer ' || anon, 'apikey', anon, 'x-freesail-scan-secret', secret),
    body := '{}'::jsonb,
    timeout_milliseconds := 150000);
end $$;

revoke execute on function private.builds_to_look_at(), private.request_builds() from public, anon, authenticated;
revoke execute on function public.claim_build_looks(integer), public.record_build_look(uuid, jsonb, text), public.claim_build_read(),
  public.record_build_read(uuid, jsonb, text, boolean), public.claim_build_scan(), public.note_build_unseen(uuid),
  public.record_build_scan(uuid, public.scan_status, integer) from public, anon, authenticated;
grant execute on function public.claim_build_looks(integer), public.record_build_look(uuid, jsonb, text), public.claim_build_read(),
  public.record_build_read(uuid, jsonb, text, boolean), public.claim_build_scan(), public.note_build_unseen(uuid),
  public.record_build_scan(uuid, public.scan_status, integer) to service_role;

-- Between the scan job's runs (every 5 minutes), so together they stay under VirusTotal's 4 requests a minute.
select cron.schedule('freesail-builds', '7-59/10 * * * *', $$ select private.request_builds() $$);
