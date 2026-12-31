-- Developers can claim an app FreeSail added itself, and prove things with GitLab too (decision 0041).
--
-- 1. The developer signs in with GitHub and proves they control where the app comes from: their GitHub account owns
--    the repository, or they put a one-time code in the repository (GitHub or GitLab) or on the website.
-- 2. FreeSail notes signs of a copy, and tells the owner by phone alert.
-- 3. A person approves. Only then does the app get that owner, and the Verified Developer badge for its signing key.
-- Somebody else's post can't be claimed, only an app without an owner.
--
-- Deploy the Edge Function ingest BEFORE this: the older one would look for a GitLab project's code on GitHub.
-- Reverse script: backend/supabase/reverse/20261231014000_app_claims.down.sql

-- Where a link leads, if somebody can prove that they control it. No row for shared sites.
-- GitLab: only what comes after the project's own "/-/": files attached to comments come from anyone.
create function private.proof_place(p_url text)
returns table (method text, origin text)
language sql
immutable
set search_path = ''
as $$
  with u as (
    select (regexp_match(p_url, '^https://github\.com/([A-Za-z0-9-]+/[A-Za-z0-9._-]+)(/|$)', 'i'))[1] as github,
           (regexp_match(p_url, '^https://gitlab\.com/([A-Za-z0-9_][A-Za-z0-9_.-]*(?:/[A-Za-z0-9_][A-Za-z0-9_.-]*){1,5})/-/', 'i'))[1] as gitlab,
           lower((regexp_match(p_url, '^https://([A-Za-z0-9.-]+\.[A-Za-z][A-Za-z0-9-]+)(/|$)'))[1]) as host
  )
  select case when github is not null then 'repo_file' when gitlab is not null then 'gitlab_file' else 'website' end,
         coalesce(github, gitlab, host)
  from u
  where coalesce(github, gitlab, host) is not null
    and (github is not null or gitlab is not null
      or host !~ ('(^|\.)(github\.com|githubusercontent\.com|gitlab\.com|codeberg\.org|bitbucket\.org|sourceforge\.net|'
      || 'supabase\.co|googleapis\.com|google\.com|dropbox\.com|dropboxusercontent\.com|mediafire\.com|mega\.nz|archive\.org|f-droid\.org|'
      || 'apkmirror\.com|apkpure\.com|uptodown\.com|amazonaws\.com|jsdelivr\.net|apple\.com|mozilla\.org|microsoft\.com|itch\.io)$'));
$$;

alter table private.developer_claims drop constraint developer_claims_method_check,
  add constraint developer_claims_method_check check (method in ('github_owner', 'repo_file', 'gitlab_file', 'website'));

-- As in 20261230007000, with GitLab.
create or replace function private.developer_route(p_app_id uuid)
returns table (user_id uuid, cert_sha256 text, method text, origin text)
language sql
stable
security definer
set search_path = ''
as $$
  select a.owner_id, v.cert_sha256::text,
         case when p.method = 'repo_file' and private.posted_by_repo_owner(p_app_id) then 'github_owner' else p.method end, p.origin
  from public.apps a
  join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  cross join lateral private.proof_place(v.apk_url) p
  where a.id = p_app_id and a.status = 'live' and a.modified_of_app_id is null and private.github_login(a.owner_id) is not null;
$$;

-- ---------------------------------------------------------------- claims
create table private.app_claims (
  app_id       uuid not null references public.apps (id) on delete cascade,
  user_id      uuid not null references public.users (id) on delete cascade,
  cert_sha256  public.sha256_hex,              -- the signing key when it was proved; null: no Android version
  method       text not null check (method in ('github_owner', 'repo_file', 'gitlab_file', 'website')),
  origin       text not null,
  token        text not null default 'freesail-' || replace(gen_random_uuid()::text, '-', ''),
  -- proof: the code wasn't found yet; waiting: proved, a person decides
  state        text not null default 'proof' check (state in ('proof', 'waiting', 'approved', 'refused')),
  facts        jsonb not null default '{}',
  checks       int not null default 1,         -- on the day of checked_at
  checked_at   timestamptz not null default now(),
  proved_at    timestamptz,
  decided_by   uuid,
  decided_at   timestamptz,
  created_at   timestamptz not null default now(),
  primary key (app_id, user_id)
);
alter table private.app_claims enable row level security; -- no policies: definer functions only
revoke all on private.app_claims from public, anon, authenticated;

-- An app without an owner, and how this person can prove it is theirs: by the listed file, or for F-Droid's builds,
-- games and other systems by the project page FreeSail noted when it added the app.
create function private.claim_route(p_app_id uuid, p_user_id uuid)
returns table (cert_sha256 text, method text, origin text)
language sql
stable
security definer
set search_path = ''
as $$
  select v.cert_sha256::text,
         case when p.method = 'repo_file' and lower(split_part(p.origin, '/', 1)) = private.github_login(p_user_id) then 'github_owner' else p.method end,
         p.origin
  from public.apps a
  left join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  cross join lateral (
    select x.method, x.origin from (values (1, v.apk_url), (2, a.source_url)) u(n, url)
    cross join lateral private.proof_place(u.url) x order by u.n limit 1) p
  where a.id = p_app_id and a.status = 'live' and a.owner_id is null and a.modified_of_app_id is null;
$$;

-- What the claim page shows: open, impossible, taken, yours, or where your own claim stands. Null: no such app.
create function public.app_claim(p_app_id uuid)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select case
    when a.owner_id = auth.uid() then jsonb_build_object('state', 'yours')
    when a.owner_id is not null then jsonb_build_object('state', 'taken')
    when r.method is null then jsonb_build_object('state', 'impossible')
    -- Proved with another signing key or in another place: that says nothing about the app as it is now.
    when c.state = 'refused' or c.cert_sha256 is not distinct from r.cert_sha256 and c.origin = r.origin and c.method = r.method
      then jsonb_build_object('state', c.state, 'method', c.method, 'origin', c.origin, 'token', c.token)
    else jsonb_build_object('state', 'open', 'method', r.method, 'origin', r.origin)
  end
  from public.apps a
  left join lateral private.claim_route(a.id, auth.uid()) r on true
  left join private.app_claims c on c.app_id = a.id and c.user_id = auth.uid()
  where a.id = p_app_id and a.status = 'live';
$$;

-- Somebody claims an app, or asks to look again. Answers where things stand, and which code to put where.
create function public.start_app_claim(p_user_id uuid, p_app_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  r record;
  c private.app_claims;
begin
  if private.github_login(p_user_id) is null then
    raise exception using errcode = 'P0001', message = 'claim_sign_in';
  end if;
  perform 1 from public.users where id = p_user_id for update;  -- one at a time per account
  if not exists (select 1 from public.apps where id = p_app_id and status = 'live' and owner_id is null) then
    raise exception using errcode = 'P0001', message = 'claim_taken';
  end if;
  select * into r from private.claim_route(p_app_id, p_user_id);
  if not found then
    raise exception using errcode = 'P0001', message = 'claim_no_proof_possible';
  end if;

  select * into c from private.app_claims where app_id = p_app_id and user_id = p_user_id for update;
  if not found then
    if (select count(*) from private.app_claims where user_id = p_user_id and created_at > now() - interval '1 day') >= 10 then
      raise exception using errcode = 'P0001', message = 'claim_too_many';
    end if;
    insert into private.app_claims (app_id, user_id, cert_sha256, method, origin)
    values (p_app_id, p_user_id, r.cert_sha256, r.method, r.origin) returning * into c;
  elsif c.state = 'proof' or c.state = 'waiting' and (c.cert_sha256 is distinct from r.cert_sha256 or c.origin <> r.origin or c.method <> r.method) then
    if c.checked_at > date_trunc('day', now()) and c.checks >= 20 then
      raise exception using errcode = 'P0001', message = 'developer_rate_limited';
    end if;
    update private.app_claims set cert_sha256 = r.cert_sha256, method = r.method, origin = r.origin, state = 'proof', proved_at = null,
      checks = case when checked_at > date_trunc('day', now()) then checks + 1 else 1 end, checked_at = now()
    where app_id = p_app_id and user_id = p_user_id returning * into c;
  end if;
  return jsonb_build_object('state', c.state, 'method', c.method, 'origin', c.origin, 'token', c.token,
    'github_id', (select i.provider_id from auth.identities i where i.user_id = p_user_id and i.provider = 'github' limit 1));
end;
$$;

-- Tell the owner that someone is waiting. Best effort, like the other alerts.
create function private.alert_app_claim(p_app_id uuid, p_user_id uuid)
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
  select a.name, a.short_code, c.* into d from private.app_claims c join public.apps a on a.id = c.app_id
  where c.app_id = p_app_id and c.user_id = p_user_id;
  perform net.http_post(
    url := 'https://ntfy.sh',
    headers := jsonb_build_object('content-type', 'application/json'),
    body := jsonb_build_object(
      'topic', topic,
      'title', 'FreeSail: app claimed',
      'message', format(E'%s (%s) by %s. Proof: %s %s.%s', d.name, d.short_code, private.github_login(d.user_id),
        case d.method when 'github_owner' then 'owns' when 'website' then 'code on' else 'code in' end, d.origin,
        case when (d.facts ->> 'fork')::boolean or (d.facts ->> 'looks_like_another')::boolean
               or jsonb_array_length(d.facts -> 'same_package_other_key') > 0
             then E'\nSigns of a copy: check it first.' else '' end),
      'tags', jsonb_build_array('technologist')),
    timeout_milliseconds := 10000);
exception when others then
  raise warning 'claim alert not sent: %', sqlerrm;
end;
$$;

-- The Edge Function looked. Proved: a person decides. Not proved: they can try again.
create function public.record_app_claim(p_app_id uuid, p_user_id uuid, p_proved boolean, p_facts jsonb default '{}')
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare
  r record;
  s text;
begin
  select * into r from private.claim_route(p_app_id, p_user_id);
  update private.app_claims c
  set state = case when p_proved then 'waiting' else 'proof' end,
      proved_at = case when p_proved then now() end,
      facts = coalesce(p_facts, '{}') || private.developer_copy_signs(p_app_id)
  -- Nothing may have changed while it looked.
  where c.app_id = p_app_id and c.user_id = p_user_id and c.state = 'proof'
    and r.cert_sha256 is not distinct from c.cert_sha256::text and r.method = c.method and r.origin = c.origin
  returning c.state into s;
  if s = 'waiting' then
    perform private.alert_app_claim(p_app_id, p_user_id);
  end if;
  return s;
end;
$$;

-- ---------------------------------------------------------------- for moderators
create function public.app_claims_waiting()
returns table (app_id uuid, user_id uuid, app_name text, short_code text, developer_name text, github text, method text, origin text,
               facts jsonb, proved_at timestamptz)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  return query
    select a.id, c.user_id, a.name, a.short_code::text, a.developer_name, private.github_login(c.user_id), c.method, c.origin, c.facts, c.proved_at
    from private.app_claims c join public.apps a on a.id = c.app_id
    where c.state = 'waiting' and a.status = 'live' and a.owner_id is null
    order by c.proved_at;
end;
$$;

-- Yes: the app is theirs from now on. An Android app gets the badge too, for the signing key that was proved.
create function public.approve_app_claim(p_app_id uuid, p_user_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  c private.app_claims;
  r record;
begin
  perform private.require_staff();
  perform 1 from public.apps where id = p_app_id for update;
  select * into c from private.app_claims where app_id = p_app_id and user_id = p_user_id and state = 'waiting' for update;
  if not found then
    raise exception using errcode = 'P0001', message = 'claim_not_proved';
  end if;
  select * into r from private.claim_route(p_app_id, p_user_id);
  if not found or r.cert_sha256 is distinct from c.cert_sha256::text or r.method <> c.method or r.origin <> c.origin then
    raise exception using errcode = 'P0001', message = 'claim_changed',
      detail = 'The app has another owner, file or signing key since. They have to prove it again.';
  end if;
  update public.apps set owner_id = p_user_id where id = p_app_id;
  update private.app_claims set state = 'approved', decided_by = auth.uid(), decided_at = now() where app_id = p_app_id and user_id = p_user_id;
  if c.cert_sha256 is not null then
    insert into private.developer_claims (app_id, user_id, cert_sha256, method, origin, token, state, facts, proved_at, decided_by, decided_at)
    values (p_app_id, p_user_id, c.cert_sha256, c.method, c.origin, c.token, 'confirmed', c.facts, c.proved_at, auth.uid(), now())
    on conflict (app_id) do update set user_id = excluded.user_id, cert_sha256 = excluded.cert_sha256, method = excluded.method, origin = excluded.origin,
      token = excluded.token, state = excluded.state, facts = excluded.facts, proved_at = excluded.proved_at, decided_by = excluded.decided_by, decided_at = excluded.decided_at;
  end if;
end;
$$;

-- No. They can't ask again for this app.
create function public.refuse_app_claim(p_app_id uuid, p_user_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  update private.app_claims set state = 'refused', decided_by = auth.uid(), decided_at = now()
  where app_id = p_app_id and user_id = p_user_id and state in ('proof', 'waiting');
  if not found then
    raise exception using errcode = 'P0001', message = 'claim_not_found';
  end if;
end;
$$;

revoke execute on function private.proof_place(text), private.claim_route(uuid, uuid), private.alert_app_claim(uuid, uuid) from public, anon, authenticated;
revoke execute on function public.app_claim(uuid), public.start_app_claim(uuid, uuid), public.record_app_claim(uuid, uuid, boolean, jsonb),
  public.app_claims_waiting(), public.approve_app_claim(uuid, uuid), public.refuse_app_claim(uuid, uuid) from public, anon, authenticated;
grant execute on function public.app_claim(uuid) to anon, authenticated;
grant execute on function public.start_app_claim(uuid, uuid), public.record_app_claim(uuid, uuid, boolean, jsonb) to service_role;
grant execute on function public.app_claims_waiting(), public.approve_app_claim(uuid, uuid), public.refuse_app_claim(uuid, uuid) to authenticated, service_role;
