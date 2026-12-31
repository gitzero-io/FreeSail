-- Is the poster really the app's developer? (decision 0029, replaces the per-person rule of 0018)
--
-- 1. The poster proves they control where the listed file comes from: their GitHub account owns the
--    repository, or they put a one-time code in the repository or on the website that serves the file.
-- 2. FreeSail notes signs of a copy, and tells the owner by phone alert.
-- 3. A person confirms each app. The badge is tied to the app's signing key.
--
-- Checks need the network, so the Edge Function makes them (/ingest/developer, /ingest/developer/pending).
-- Reverse script: backend/supabase/reverse/20261230007000_developer_check.down.sql

create table private.developer_claims (
  app_id       uuid primary key references public.apps (id) on delete cascade,
  user_id      uuid not null references public.users (id) on delete cascade,
  cert_sha256  public.sha256_hex not null,     -- the signing key the proof and the badge are for
  method       text not null check (method in ('github_owner', 'repo_file', 'website')),
  origin       text not null,                  -- owner/repo, or the website's name
  token        text not null default 'freesail-' || replace(gen_random_uuid()::text, '-', ''),
  -- queued: to be checked by the job; proof: the code wasn't found yet; waiting: proved, a person decides
  state        text not null check (state in ('queued', 'proof', 'waiting', 'confirmed', 'refused')),
  facts        jsonb not null default '{}',
  checks       int not null default 0,         -- on the day of checked_at
  checked_at   timestamptz,
  proved_at    timestamptz,
  decided_by   uuid,
  decided_at   timestamptz,
  created_at   timestamptz not null default now()
);
alter table private.developer_claims enable row level security; -- no policies: definer functions only
revoke all on private.developer_claims from public, anon, authenticated;

-- Where the listed file comes from, and how its owner can prove it. No row: not possible for this app.
-- Shared hosts are left out: whoever posts there can't put a file at the top of the site.
create function private.developer_route(p_app_id uuid)
returns table (user_id uuid, cert_sha256 text, method text, origin text)
language sql
stable
security definer
set search_path = ''
as $$
  with a as (
    select a.owner_id, v.cert_sha256::text as cert, v.apk_url, private.github_login(a.owner_id) as login,
           (regexp_match(v.apk_url, '^https://github\.com/([A-Za-z0-9-]+/[A-Za-z0-9._-]+)/', 'i'))[1] as repo,
           lower((regexp_match(v.apk_url, '^https://([A-Za-z0-9.-]+\.[A-Za-z][A-Za-z0-9-]+)/'))[1]) as host
    from public.apps a join public.versions v on v.id = a.latest_version_id and v.status = 'live'
    where a.id = p_app_id and a.status = 'live' and a.modified_of_app_id is null
  )
  select a.owner_id, a.cert,
         case when a.repo is null then 'website' when private.posted_by_repo_owner(p_app_id) then 'github_owner' else 'repo_file' end,
         coalesce(a.repo, a.host)
  from a
  where a.login is not null and coalesce(a.repo, a.host) is not null
    and (a.repo is not null or a.host !~ ('(^|\.)(github\.com|githubusercontent\.com|gitlab\.com|codeberg\.org|bitbucket\.org|sourceforge\.net|'
      || 'supabase\.co|googleapis\.com|google\.com|dropbox\.com|dropboxusercontent\.com|mediafire\.com|mega\.nz|archive\.org|f-droid\.org|'
      || 'apkmirror\.com|apkpure\.com|uptodown\.com|amazonaws\.com|jsdelivr\.net)$'));
$$;

-- Signs of a copy that the catalog itself knows about. GitHub's are added by the Edge Function.
create function private.developer_copy_signs(p_app_id uuid)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'same_package_other_key', (select coalesce(jsonb_agg(o.name), '[]') from public.apps o
      where o.package_name = a.package_name and o.id <> a.id and o.cert_sha256 <> a.cert_sha256 and o.status <> 'draft'),
    'same_key_other_poster', (select coalesce(jsonb_agg(o.name), '[]') from public.apps o
      where o.cert_sha256 = a.cert_sha256 and o.id <> a.id and o.owner_id is distinct from a.owner_id and o.status = 'live'),
    'looks_like_another', exists (select 1 from public.posts p where p.app_id = a.id and 'lookalike' = any (p.review_reasons)))
  from public.apps a where a.id = p_app_id;
$$;

-- The poster asks for the badge. Answers where things stand, and which code to put where.
create function public.start_developer_claim(p_user_id uuid, p_app_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  r record;
  c private.developer_claims;
begin
  if private.github_login(p_user_id) is null then
    raise exception using errcode = 'P0001', message = 'developer_sign_in';
  end if;
  if not exists (select 1 from public.apps a where a.id = p_app_id and a.owner_id = p_user_id and a.status = 'live') then
    raise exception using errcode = 'P0001', message = 'developer_not_your_app';
  end if;
  select * into r from private.developer_route(p_app_id);
  if not found then
    raise exception using errcode = 'P0001', message = 'developer_no_proof_possible';
  end if;

  select * into c from private.developer_claims where app_id = p_app_id for update;
  -- Another account, or another signing key: the old proof says nothing about this one.
  if found and (c.user_id <> p_user_id or c.cert_sha256 <> r.cert_sha256) then
    delete from private.developer_claims where app_id = p_app_id;
    c := null;
  end if;
  if c.app_id is null then
    insert into private.developer_claims (app_id, user_id, cert_sha256, method, origin, state)
    values (p_app_id, p_user_id, r.cert_sha256, r.method, r.origin, 'proof') returning * into c;
  elsif c.state in ('queued', 'proof') then
    if c.checked_at > date_trunc('day', now()) and c.checks >= 20 then
      raise exception using errcode = 'P0001', message = 'developer_rate_limited';
    end if;
    -- The app may have moved since.
    update private.developer_claims set method = r.method, origin = r.origin, state = 'proof',
      checks = case when checked_at > date_trunc('day', now()) then checks + 1 else 1 end, checked_at = now()
    where app_id = p_app_id returning * into c;
  end if;
  return jsonb_build_object('app_id', c.app_id, 'state', c.state, 'method', c.method, 'origin', c.origin, 'token', c.token,
    'github_id', (select i.provider_id from auth.identities i where i.user_id = p_user_id and i.provider = 'github' limit 1));
end;
$$;

-- Tell the owner that someone is waiting. Best effort, like the review alert.
create function private.alert_developer(p_app_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  topic text;
  d     record;
begin
  select decrypted_secret into topic from vault.decrypted_secrets where name = 'freesail_ntfy_topic';
  if topic is null then
    return;
  end if;
  select a.name, a.short_code, c.* into d from private.developer_claims c join public.apps a on a.id = c.app_id where c.app_id = p_app_id;
  perform net.http_post(
    url := 'https://ntfy.sh',
    headers := jsonb_build_object('content-type', 'application/json'),
    body := jsonb_build_object(
      'topic', topic,
      'title', 'FreeSail: developer to confirm',
      'message', format(E'%s (%s) by %s. Proof: %s %s.%s', d.name, d.short_code, private.github_login(d.user_id),
        case d.method when 'github_owner' then 'owns' when 'repo_file' then 'code in' else 'code on' end, d.origin,
        case when (d.facts ->> 'fork')::boolean or (d.facts ->> 'looks_like_another')::boolean
               or jsonb_array_length(d.facts -> 'same_package_other_key') > 0 or jsonb_array_length(d.facts -> 'same_key_other_poster') > 0
             then E'\nSigns of a copy: check it first.' else '' end),
      'tags', jsonb_build_array('technologist')
    ),
    timeout_milliseconds := 10000
  );
exception when others then
  raise warning 'developer alert not sent: %', sqlerrm;
end;
$$;

-- The Edge Function looked. Proved: a person decides. Not proved: the poster can try again.
create function public.record_developer_check(p_app_id uuid, p_user_id uuid, p_proved boolean, p_facts jsonb default '{}')
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare
  r record;
  s text;
begin
  select * into r from private.developer_route(p_app_id);
  update private.developer_claims c
  set state = case when p_proved then 'waiting' else 'proof' end,
      proved_at = case when p_proved then now() end,
      facts = coalesce(p_facts, '{}') || private.developer_copy_signs(p_app_id)
  -- Nothing may have changed while it looked.
  where c.app_id = p_app_id and c.user_id = p_user_id and c.state in ('queued', 'proof')
    and r.user_id = c.user_id and r.cert_sha256 = c.cert_sha256 and r.method = c.method and r.origin = c.origin
  returning c.state into s;
  if s = 'waiting' then
    perform private.alert_developer(p_app_id);
  end if;
  return s;
end;
$$;

-- What My posts shows: your live Android apps and where each stands.
create function public.my_developer_claims()
returns table (app_id uuid, name text, short_code text, icon_url text, state text, method text, origin text, token text)
language sql
stable
security definer
set search_path = ''
as $$
  select a.id, a.name, a.short_code::text, a.icon_url,
         coalesce(case c.state when 'queued' then 'none' else c.state end, 'none'), r.method, r.origin, c.token
  from public.apps a
  cross join lateral private.developer_route(a.id) r
  left join private.developer_claims c on c.app_id = a.id and c.user_id = a.owner_id and c.cert_sha256 = r.cert_sha256
  where a.owner_id = auth.uid() and a.status = 'live'
  order by a.created_at desc;
$$;

-- ---------------------------------------------------------------- noticed by itself
-- An app goes live from its poster's own GitHub repository: no need to ask, the check is queued.
create function private.queue_developer_check()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into private.developer_claims (app_id, user_id, cert_sha256, method, origin, state)
  select new.id, r.user_id, r.cert_sha256, r.method, r.origin, 'queued'
  from private.developer_route(new.id) r where r.method = 'github_owner'
  on conflict (app_id) do nothing;
  return null;
exception when others then
  -- A badge never stands in the way of publishing.
  raise warning 'developer check not queued: %', sqlerrm;
  return null;
end;
$$;
create trigger apps_queue_developer_check after update of status, latest_version_id on public.apps
  for each row when (new.status = 'live' and new.latest_version_id is not null and new.owner_id is not null)
  execute function private.queue_developer_check();

-- One queued check for the job, at most 5 tries, 10 minutes apart.
create function public.claim_developer_check()
returns table (app_id uuid, user_id uuid, method text, origin text, token text, github_id text)
language sql
security definer
set search_path = ''
as $$
  update private.developer_claims c set checks = c.checks + 1, checked_at = now()
  where c.app_id = (
    select x.app_id from private.developer_claims x
    where x.state = 'queued' and x.checks < 5 and (x.checked_at is null or x.checked_at < now() - interval '10 minutes')
    order by x.checked_at nulls first, x.created_at limit 1 for update skip locked)
  returning c.app_id, c.user_id, c.method, c.origin, c.token,
    (select i.provider_id from auth.identities i where i.user_id = c.user_id and i.provider = 'github' limit 1);
$$;

create function private.request_developer_checks()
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
  if not exists (select 1 from private.developer_claims where state = 'queued' and checks < 5) then
    return;
  end if;
  select decrypted_secret into base   from vault.decrypted_secrets where name = 'freesail_url';
  select decrypted_secret into anon   from vault.decrypted_secrets where name = 'freesail_anon_key';
  select decrypted_secret into secret from vault.decrypted_secrets where name = 'freesail_scan_secret';
  if base is null or anon is null or secret is null then
    return;
  end if;
  perform net.http_post(
    url := base || '/functions/v1/ingest/developer/pending',
    headers := jsonb_build_object('content-type', 'application/json',
      'authorization', 'Bearer ' || anon, 'apikey', anon, 'x-freesail-scan-secret', secret),
    body := '{}'::jsonb,
    timeout_milliseconds := 30000
  );
end;
$$;
select cron.schedule('freesail-developer-checks', '*/10 * * * *', $$ select private.request_developer_checks() $$);

-- ---------------------------------------------------------------- the badge, per app and key
create or replace function public.app_badge(p_app_id uuid)
returns text
language sql
stable
security definer
set search_path = ''
as $$
  select case
    when private.github_login(a.owner_id) is null then null
    when a.modified_of_app_id is null and exists (
      select 1 from private.developer_claims c join public.versions v on v.id = a.latest_version_id
      where c.app_id = a.id and c.state = 'confirmed' and c.user_id = a.owner_id and c.cert_sha256 = v.cert_sha256) then 'developer'
    else 'user'
  end
  from public.apps a
  where a.id = p_app_id and a.status = 'live';
$$;

-- For moderators: proved and waiting for a decision, with what to look at.
drop function public.developer_candidates();
create function public.developer_candidates()
returns table (app_id uuid, app_name text, short_code text, github text, method text, origin text, facts jsonb,
               source_url text, proved_at timestamptz)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  return query
    select a.id, a.name, a.short_code::text, private.github_login(c.user_id), c.method, c.origin, c.facts, a.source_url, c.proved_at
    from private.developer_claims c join public.apps a on a.id = c.app_id
    where c.state = 'waiting' and a.status = 'live' and a.owner_id = c.user_id
    order by c.proved_at;
end;
$$;

create or replace function public.verify_developer(p_app_id uuid)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  update private.developer_claims c
  set state = 'confirmed', decided_by = auth.uid(), decided_at = now()
  from public.apps a join public.versions v on v.id = a.latest_version_id
  where c.app_id = p_app_id and a.id = c.app_id and a.status = 'live' and a.modified_of_app_id is null
    and a.owner_id = c.user_id and v.cert_sha256 = c.cert_sha256 and c.proved_at is not null
    and c.state in ('waiting', 'confirmed', 'refused');
  if not found then
    raise exception using errcode = 'P0001', message = 'developer_not_proved',
      detail = 'The poster hasn''t proved that this app is theirs.';
  end if;
end;
$$;

-- Says no, or takes the badge back.
create or replace function public.unverify_developer(p_app_id uuid)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  update private.developer_claims set state = 'refused', decided_by = auth.uid(), decided_at = now() where app_id = p_app_id;
end;
$$;

-- Developers confirmed under the old rule keep the badge, for the apps that have it today.
insert into private.developer_claims (app_id, user_id, cert_sha256, method, origin, state, proved_at, decided_by, decided_at)
select a.id, r.user_id, r.cert_sha256, r.method, r.origin, 'confirmed', d.verified_at, d.verified_by, d.verified_at
from private.verified_developers d join public.apps a on a.owner_id = d.user_id
cross join lateral private.developer_route(a.id) r
where r.method = 'github_owner';
drop table private.verified_developers;

-- The others that already qualify are checked by the job.
insert into private.developer_claims (app_id, user_id, cert_sha256, method, origin, state)
select a.id, r.user_id, r.cert_sha256, r.method, r.origin, 'queued'
from public.apps a cross join lateral private.developer_route(a.id) r
where r.method = 'github_owner'
on conflict (app_id) do nothing;

revoke execute on function private.developer_route(uuid), private.developer_copy_signs(uuid), private.alert_developer(uuid),
  private.queue_developer_check(), private.request_developer_checks() from public, anon, authenticated;
revoke execute on function public.start_developer_claim(uuid, uuid), public.record_developer_check(uuid, uuid, boolean, jsonb),
  public.claim_developer_check() from public, anon, authenticated;
grant execute on function public.start_developer_claim(uuid, uuid), public.record_developer_check(uuid, uuid, boolean, jsonb),
  public.claim_developer_check() to service_role;
revoke execute on function public.my_developer_claims() from public, anon;
grant execute on function public.my_developer_claims() to authenticated;
revoke execute on function public.developer_candidates() from public, anon;
grant execute on function public.developer_candidates() to authenticated, service_role;
