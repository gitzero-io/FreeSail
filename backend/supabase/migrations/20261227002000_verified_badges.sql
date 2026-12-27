-- Verified badges (decision 0018).
--   'user':      the app was posted by someone signed in with an account (GitHub), not a TV's own.
--   'developer': the poster's GitHub account also owns the repository the app and its file
--                come from, and a moderator has confirmed it's their own app.
-- Both are worked out when asked for, so they go away by themselves if that stops being true.

-- Accounts a moderator has confirmed. The GitHub match is still checked for every app.
create table private.verified_developers (
  user_id     uuid primary key references public.users (id) on delete cascade,
  verified_by uuid,
  verified_at timestamptz not null default now()
);
alter table private.verified_developers enable row level security; -- no policies: definer functions only
revoke all on private.verified_developers from public, anon, authenticated;

-- Signed in with GitHub, not a TV's anonymous account. From auth.identities, which GitHub's
-- answer fills in; the user_metadata next to it can be changed by the user.
create function private.github_login(p_user_id uuid)
returns text
language sql
stable
security definer
set search_path = ''
as $$
  select lower(i.identity_data ->> 'user_name')
  from auth.identities i
  join auth.users u on u.id = i.user_id
  where i.user_id = p_user_id and i.provider = 'github' and not coalesce(u.is_anonymous, false)
  limit 1;
$$;

create function private.github_owner(p_url text)
returns text
language sql
immutable
set search_path = ''
as $$
  select lower((regexp_match(p_url, '^https://github\.com/([A-Za-z0-9-]+)/'))[1]);
$$;

-- The poster's GitHub account owns both the listing's repository and the file people install.
create function private.posted_by_repo_owner(p_app_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.apps a
    join public.versions v on v.id = a.latest_version_id
    where a.id = p_app_id and a.modified_of_app_id is null
      and private.github_owner(a.source_url) = private.github_login(a.owner_id)
      and private.github_owner(v.apk_url) = private.github_login(a.owner_id)
  );
$$;

-- 'developer', 'user', or null. Says nothing about who the poster is.
create function public.app_badge(p_app_id uuid)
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

-- For moderators: posters whose GitHub matches their app but who aren't confirmed yet.
create function public.developer_candidates()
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

-- Confirms the poster of an app as its developer. Refused unless their GitHub account owns it.
-- Errors (P0001): not_allowed, not_repo_owner
create function public.verify_developer(p_app_id uuid)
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

create function public.unverify_developer(p_app_id uuid)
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

-- Reviews, as in 20261224005000, plus whether the writer is signed in with an account.
drop function public.app_reviews(uuid, int, timestamptz, uuid);
create function public.app_reviews(
  p_app_id    uuid,
  p_limit     int default 20,
  p_before    timestamptz default null,
  p_before_id uuid default null
)
returns table (id uuid, stars int, body text, created_at timestamptz, updated_at timestamptz, author text, verified boolean)
language sql
stable
security definer
set search_path = ''
as $$
  select r.id, r.stars::int, r.body, r.created_at, r.updated_at, r.author, private.github_login(r.user_id) is not null
  from public.reviews r
  where r.app_id = p_app_id
    and r.body is not null
    and public.is_public_app(p_app_id)
    and not exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)
    and (p_before is null or p_before_id is null or (r.updated_at, r.id) < (p_before, p_before_id))
  order by r.updated_at desc, r.id desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$$;

revoke execute on function private.github_login(uuid) from public, anon, authenticated;
revoke execute on function private.github_owner(text) from public, anon, authenticated;
revoke execute on function private.posted_by_repo_owner(uuid) from public, anon, authenticated;
revoke execute on function public.app_badge(uuid) from public;
revoke execute on function public.developer_candidates() from public, anon;
revoke execute on function public.verify_developer(uuid) from public, anon;
revoke execute on function public.unverify_developer(uuid) from public, anon;
revoke execute on function public.app_reviews(uuid, int, timestamptz, uuid) from public;
grant execute on function public.app_badge(uuid) to anon, authenticated;
grant execute on function public.developer_candidates() to authenticated, service_role;
grant execute on function public.verify_developer(uuid) to authenticated, service_role;
grant execute on function public.unverify_developer(uuid) to authenticated, service_role;
grant execute on function public.app_reviews(uuid, int, timestamptz, uuid) to anon, authenticated;

-- The owner named XDanfr (Aperture) as a verified developer. Only if the GitHub account matches.
insert into private.verified_developers (user_id)
select a.owner_id from public.apps a
where a.package_name = 'cc.xdan.aperture' and a.status = 'live' and private.posted_by_repo_owner(a.id)
on conflict (user_id) do nothing;
