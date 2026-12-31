-- How miles are earned, changed by the owner on 2026-12-31 (decision 0031):
--   first_aboard  50   your rating (it was: your favorite) was one of an app's first three, and by now it has at least six
--                      with 3.5 stars or more
--   shared        10   you shared an app; this replaces right_report, which nobody had earned
--   shipmate      50   someone who opened the link you shared rated the app
--   installed      5   you installed an app with FreeSail
-- good_post is unchanged. Each still counts once per app, and miles already earned stay.

alter table private.miles drop constraint miles_kind_check;
alter table private.miles add constraint miles_kind_check check (kind in ('first_aboard', 'good_post', 'right_report', 'shared', 'shipmate', 'installed'));

-- Who came to an app through whose link. Written when they rate it, never for just opening a link.
create table private.share_credits (
  app_id     uuid not null references public.apps (id) on delete cascade,
  friend_id  uuid not null references public.users (id) on delete cascade,
  sharer_id  uuid not null references public.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (app_id, friend_id)
);
create index share_credits_sharer on private.share_credits (sharer_id);
revoke all on private.share_credits from public, anon, authenticated;

-- The website calls this right after a rating, in a browser that opened a shared link in the last 30 days. It answers
-- nothing, so codes can't be probed: only a new rating counts, of an app that person shared, and never your own link.
create function public.credit_share(p_code text, p_ref text)
returns void
language sql
volatile
security definer
set search_path = ''
as $$
  insert into private.share_credits (app_id, friend_id, sharer_id)
  select a.id, r.user_id, u.id
  from public.apps a
  join public.reviews r on r.app_id = a.id and r.user_id = (select auth.uid()) and r.created_at > now() - interval '10 minutes'
  join public.users u on u.ref_code = p_ref and u.id <> r.user_id
  where a.short_code::text = p_code and a.status = 'live' and not a.is_adult
    and exists (select 1 from public.shares s where s.user_id = u.id and s.app_id = a.id and s.created_at < r.created_at)
  on conflict do nothing;
$$;
revoke execute on function public.credit_share(text, text) from public, anon;
grant execute on function public.credit_share(text, text) to authenticated;

-- The TV asks for these miles itself after an install. public.installs stays without accounts: this keeps only that the
-- account earned miles for the app, not the device, the version or anything past the five a week that pay.
create function public.earn_install(p_app_id uuid)
returns void
language sql
volatile
security definer
set search_path = ''
as $$
  insert into private.miles (user_id, kind, app_id, miles)
  select u.id, 'installed', a.id, 5
  from public.users u, public.apps a
  where u.id = (select auth.uid()) and a.id = p_app_id and a.status = 'live' and not a.is_adult and a.owner_id is distinct from u.id
    and (select count(*) from private.miles m where m.user_id = u.id and m.kind = 'installed'
         and m.earned_at >= date_trunc('week', now() at time zone 'UTC') at time zone 'UTC') < 5
  on conflict do nothing;
$$;
revoke execute on function public.earn_install(uuid) from public, anon;
grant execute on function public.earn_install(uuid) to authenticated;

create or replace function private.award_miles()
returns int
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  given int := 0;
  n int;
begin
  -- Rating everything new must not pay: only someone's first five ratings of a week (from Monday, UTC) count, of those
  -- they still have. How many stars they gave makes no difference, so nobody is paid for a kind rating.
  insert into private.miles (user_id, kind, app_id, miles)
  select l.user_id, 'first_aboard', l.app_id, 50
  from (
    select k.user_id, k.app_id,
      row_number() over (partition by k.app_id order by k.created_at, k.user_id) as place,
      count(*) over (partition by k.app_id) as everyone,
      row_number() over (partition by k.user_id, date_trunc('week', k.created_at at time zone 'UTC') order by k.created_at, k.app_id) as pick
    from public.reviews k
    -- Not the ones a moderator took down.
    where not exists (select 1 from private.review_locks x where x.user_id = k.user_id and x.app_id = k.app_id)
  ) l
  join public.apps a on a.id = l.app_id
  where l.place <= 3 and l.everyone >= 6 and l.pick <= 5 and a.rating_avg >= 3.5
    and a.status = 'live' and not a.is_adult and a.owner_id is distinct from l.user_id
  on conflict do nothing;
  get diagnostics n = row_count; given := given + n;

  insert into private.miles (user_id, kind, app_id, miles)
  select a.owner_id, 'good_post', a.id, 100
  from public.apps a
  where a.owner_id is not null and a.status = 'live' and not a.is_adult
    and (select count(distinct i.device_id) from public.installs i where i.app_id = a.id and i.user_id is distinct from a.owner_id) >= 10
  on conflict do nothing;
  get diagnostics n = row_count; given := given + n;

  -- Sharing an app is enough; only the first five different ones of a week count.
  insert into private.miles (user_id, kind, app_id, miles)
  select f.user_id, 'shared', f.app_id, 10
  from (
    select k.user_id, k.app_id,
      row_number() over (partition by k.user_id, date_trunc('week', k.first_at at time zone 'UTC') order by k.first_at, k.app_id) as pick
    from (select h.user_id, h.app_id, min(h.created_at) as first_at from public.shares h where h.app_id is not null group by 1, 2) k
  ) f
  join public.apps a on a.id = f.app_id
  where f.pick <= 5 and a.status = 'live' and not a.is_adult
  on conflict do nothing;
  get diagnostics n = row_count; given := given + n;

  -- Once per app, however many friends come; again five apps a week. The friend's rating has to be there still.
  insert into private.miles (user_id, kind, app_id, miles)
  select f.sharer_id, 'shipmate', f.app_id, 50
  from (
    select k.sharer_id, k.app_id,
      row_number() over (partition by k.sharer_id, date_trunc('week', k.first_at at time zone 'UTC') order by k.first_at, k.app_id) as pick
    from (
      select c.sharer_id, c.app_id, min(c.created_at) as first_at
      from private.share_credits c join public.reviews r on r.app_id = c.app_id and r.user_id = c.friend_id
      where not exists (select 1 from private.review_locks x where x.user_id = r.user_id and x.app_id = r.app_id)
      group by 1, 2
    ) k
  ) f
  join public.apps a on a.id = f.app_id
  where f.pick <= 5 and a.status = 'live' and not a.is_adult
  on conflict do nothing;
  get diagnostics n = row_count; given := given + n;
  return given;
end;
$$;
