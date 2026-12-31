-- Screenshots for apps that have none, from the app's own GitHub repository (decision 0037).
-- A job hands apps to the "screenshots" Edge Function, which looks for pictures; this decides whether they're used:
-- only for a live app that isn't 18+ and still has none. Pictures someone chose are never replaced.
-- Reverse script: backend/supabase/reverse/20261231010000_auto_screenshots.down.sql

create table private.screenshot_checks (
  app_id        uuid primary key references public.apps (id) on delete cascade,
  repo          text not null,
  -- waiting: being looked at; found; none: no pictures; fork; gone: no such repository; error; removed: taken off by a person
  outcome       text not null default 'waiting' check (outcome in ('waiting', 'found', 'none', 'fork', 'gone', 'error', 'removed')),
  urls          text[] not null default '{}',
  checked_at    timestamptz not null default now(),
  next_check_at timestamptz                 -- null: never again
);
alter table private.screenshot_checks enable row level security; -- no policies: definer functions only
revoke all on private.screenshot_checks from public, anon, authenticated;

-- The apps that need pictures, with their repository. Not when several live apps share it: the pictures could be another's.
create function private.screenshot_candidates()
returns table (app_id uuid, repo text)
language sql
stable
security definer
set search_path = ''
as $$
  with a as (
    select a.id, cardinality(a.preview_urls) = 0 and not a.is_adult as wants,
      regexp_replace(coalesce(
        (regexp_match(v.apk_url, '^https://github\.com/([A-Za-z0-9-]+/[A-Za-z0-9._-]+)/releases/', 'i'))[1],
        (regexp_match(a.source_url, '^https://github\.com/([A-Za-z0-9-]+/[A-Za-z0-9._-]+)', 'i'))[1]), '\.git$', '') as repo
    from public.apps a left join public.versions v on v.id = a.latest_version_id
    where a.status = 'live'
  )
  select a.id, a.repo from a
  where a.wants and a.repo is not null and (select count(*) from a b where lower(b.repo) = lower(a.repo)) = 1;
$$;

create function public.claim_screenshots(p_limit int default 4)
returns table (app_id uuid, repo text)
language sql
volatile
security definer
set search_path = ''
as $$
  insert into private.screenshot_checks as c (app_id, repo, next_check_at)
  select x.app_id, x.repo, now() + interval '1 day'
  from private.screenshot_candidates() x left join private.screenshot_checks k on k.app_id = x.app_id
  where k.app_id is null or k.next_check_at <= now()
  order by k.next_check_at nulls first, x.app_id
  limit greatest(0, least(p_limit, 10))
  on conflict (app_id) do update set repo = excluded.repo, outcome = 'waiting', checked_at = now(), next_check_at = excluded.next_check_at
  returning c.app_id, c.repo;
$$;

-- What was found. Links only from that repository at a fixed commit, or pictures attached on GitHub.
create function public.record_screenshots(p_app_id uuid, p_repo text, p_outcome text, p_urls text[])
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  good text[];
  n int := 0;
begin
  if not exists (select 1 from private.screenshot_checks c where c.app_id = p_app_id and c.repo = p_repo and c.outcome = 'waiting') then
    return;
  end if;
  select coalesce(array_agg(u order by i), '{}') into good
  from unnest(coalesce(p_urls, '{}')) with ordinality x (u, i)
  where i <= 6 and length(u) <= 500 and u !~ '[\s"''<>\\]' and (
    u ~* '^https://raw\.githubusercontent\.com/[^/]+/[^/]+/[0-9a-f]{40}/.+\.(png|jpe?g|webp)$'
    or u ~ '^https://github\.com/user-attachments/assets/[0-9a-f-]{36}$'
    or u ~ '^https://user-images\.githubusercontent\.com/[0-9]+/[A-Za-z0-9._-]+$');
  if p_outcome = 'found' and cardinality(good) > 0 then
    update public.apps a set preview_urls = good
    where a.id = p_app_id and a.status = 'live' and not a.is_adult and cardinality(a.preview_urls) = 0;
    get diagnostics n = row_count;
  end if;
  update private.screenshot_checks c set
    outcome = case when n > 0 then 'found' when p_outcome in ('fork', 'gone', 'error') then p_outcome else 'none' end,
    urls = case when n > 0 then good else '{}' end, checked_at = now(),
    next_check_at = case when n > 0 then null when p_outcome = 'error' then now() + interval '1 day' else now() + interval '30 days' end
  where c.app_id = p_app_id;
end;
$$;

-- For the owner: takes an app's automatic pictures off again, for good.  select private.remove_auto_screenshots('12345');
create function private.remove_auto_screenshots(p_code text)
returns text
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  app uuid;
begin
  update public.apps a set preview_urls = '{}' from private.screenshot_checks c
  where c.app_id = a.id and a.short_code::text = p_code and c.outcome = 'found' and a.preview_urls = c.urls
  returning a.id into app;
  if app is null then
    return 'no automatic pictures';
  end if;
  update private.screenshot_checks c set outcome = 'removed', urls = '{}', next_check_at = null where c.app_id = app;
  return 'removed';
end;
$$;

-- Like the source tracker's: the address and secret are in Vault, and with nothing to do it doesn't wake the function.
create function private.request_screenshots()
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
  if base is null or anon is null or secret is null or not exists (
    select 1 from private.screenshot_candidates() x left join private.screenshot_checks k on k.app_id = x.app_id
    where k.app_id is null or k.next_check_at <= now()
  ) then
    return;
  end if;
  perform net.http_post(
    url := base || '/functions/v1/screenshots',
    headers := jsonb_build_object('content-type', 'application/json',
      'authorization', 'Bearer ' || anon, 'apikey', anon, 'x-freesail-scan-secret', secret),
    body := '{}'::jsonb,
    timeout_milliseconds := 120000
  );
end;
$$;

revoke execute on function public.claim_screenshots(int), public.record_screenshots(uuid, text, text, text[]) from public, anon, authenticated;
revoke execute on function private.screenshot_candidates(), private.remove_auto_screenshots(text), private.request_screenshots() from public, anon, authenticated;
grant execute on function public.claim_screenshots(int), public.record_screenshots(uuid, text, text, text[]) to service_role;

select cron.schedule('freesail-screenshots', '12,42 * * * *', $$ select private.request_screenshots() $$);
