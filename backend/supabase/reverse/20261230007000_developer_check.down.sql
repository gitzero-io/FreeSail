-- Undoes 20261230007000_developer_check.sql. Badges go back to the per-person rule; waiting requests are lost.
select cron.unschedule('freesail-developer-checks');
drop trigger apps_queue_developer_check on public.apps;
drop function private.queue_developer_check();
drop function private.request_developer_checks();
drop function public.my_developer_claims();
drop function public.start_developer_claim(uuid, uuid);
drop function public.record_developer_check(uuid, uuid, boolean, jsonb);
drop function public.claim_developer_check();
drop function private.alert_developer(uuid);

create table private.verified_developers (
  user_id     uuid primary key references public.users (id) on delete cascade,
  verified_by uuid,
  verified_at timestamptz not null default now()
);
alter table private.verified_developers enable row level security; -- no policies: definer functions only
revoke all on private.verified_developers from public, anon, authenticated;
insert into private.verified_developers (user_id, verified_by, verified_at)
select distinct on (user_id) user_id, decided_by, decided_at from private.developer_claims
where state = 'confirmed' and method = 'github_owner' order by user_id, decided_at;

create or replace function public.app_badge(p_app_id uuid)
returns text
language sql
stable
security definer
set search_path = ''
as $$
  select case
    when private.github_login(a.owner_id) is null then null
    when exists (select 1 from private.verified_developers d where d.user_id = a.owner_id)
         and private.posted_by_repo_owner(a.id) then 'developer'
    else 'user'
  end
  from public.apps a
  where a.id = p_app_id and a.status = 'live';
$$;

drop function public.developer_candidates();
create or replace function public.developer_candidates()
returns table (app_id uuid, app_name text, short_code text, github text, source_url text, posted_at timestamptz)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  return query
    select a.id, a.name, a.short_code::text, private.github_login(a.owner_id), a.source_url, a.created_at
    from public.apps a
    where a.status = 'live' and a.owner_id is not null
      and not exists (select 1 from private.verified_developers d where d.user_id = a.owner_id)
      and private.posted_by_repo_owner(a.id)
    order by a.created_at;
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
  if not private.posted_by_repo_owner(p_app_id) then
    raise exception using errcode = 'P0001', message = 'not_repo_owner',
      detail = 'The poster''s GitHub account doesn''t own this app''s repository.';
  end if;
  insert into private.verified_developers (user_id, verified_by)
  select a.owner_id, auth.uid() from public.apps a where a.id = p_app_id
  on conflict (user_id) do nothing;
end;
$$;

create or replace function public.unverify_developer(p_app_id uuid)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  delete from private.verified_developers d using public.apps a where a.id = p_app_id and d.user_id = a.owner_id;
end;
$$;

revoke execute on function public.developer_candidates() from public, anon;
grant execute on function public.developer_candidates() to authenticated, service_role;
drop table private.developer_claims;
drop function private.developer_copy_signs(uuid);
drop function private.developer_route(uuid);
