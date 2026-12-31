-- Nautical Miles (decision 0031): a thank-you for helping others find good apps. Never for merely opening, installing
-- or rating something. Three ways to earn them, each at most once per app:
--   first_aboard  50   your favorite was one of an app's first three, and the app has at least five others by now
--   good_post    100   an app you posted is live and was installed on ten devices
--   right_report 100   you reported a version or app as broken or bad, and it was withdrawn or removed afterwards
-- What was earned stays, also when a favorite is taken back later. No prizes: they only make a rank.

create table private.miles (
  id        bigint generated always as identity primary key,
  user_id   uuid not null references public.users (id) on delete cascade,
  kind      text not null check (kind in ('first_aboard', 'good_post', 'right_report')),
  app_id    uuid not null references public.apps (id) on delete cascade,
  miles     int not null check (miles > 0),
  earned_at timestamptz not null default now(),
  unique (user_id, kind, app_id)
);
alter table private.miles enable row level security;
revoke all on private.miles from public, anon, authenticated;

-- Hands out what's due. Safe to run any number of times.
create function private.award_miles()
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
  -- Favoriting everything new must not pay: only someone's first five favorites of a week (from Monday, UTC) count,
  -- of those they still have.
  insert into private.miles (user_id, kind, app_id, miles)
  select l.user_id, 'first_aboard', l.app_id, 50
  from (
    select k.user_id, k.app_id,
      row_number() over (partition by k.app_id order by k.created_at, k.user_id) as place,
      count(*) over (partition by k.app_id) as everyone,
      row_number() over (partition by k.user_id, date_trunc('week', k.created_at at time zone 'UTC') order by k.created_at, k.app_id) as pick
    from public.likes k
  ) l
  join public.apps a on a.id = l.app_id
  where l.place <= 3 and l.everyone >= 6 and l.pick <= 5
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

  insert into private.miles (user_id, kind, app_id, miles)
  select distinct r.user_id, 'right_report', r.app_id, 100
  from public.reports r join public.apps a on a.id = r.app_id
  where a.owner_id is distinct from r.user_id and (
    (r.kind = 'broken' and exists (select 1 from private.version_withdrawals w where w.version_id = r.version_id and w.withdrawn_at > r.created_at))
    or (r.kind = 'abuse' and a.status = 'removed' and a.updated_at > r.created_at))
  on conflict do nothing;
  get diagnostics n = row_count; given := given + n;
  return given;
end;
$$;

-- The rank for a total, and where the next one starts (null for the highest).
create function private.miles_rank(p_miles bigint)
returns table (rank text, next_rank text, next_at int)
language sql
immutable
set search_path = ''
as $$
  select r.rank, r.next_rank, r.next_at from (values
    (1000, 'captain', null, null), (250, 'navigator', 'captain', 1000), (50, 'sailor', 'navigator', 250), (0, 'deckhand', 'sailor', 50)
  ) r(from_miles, rank, next_rank, next_at)
  where p_miles >= r.from_miles order by r.from_miles desc limit 1
$$;

revoke execute on function private.award_miles(), private.miles_rank(bigint) from public, anon, authenticated;

-- What this account has earned: the total, its rank, and the newest things it was earned for.
create function public.my_miles()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object('total', t.total, 'rank', r.rank, 'next_rank', r.next_rank, 'next_at', r.next_at,
    'latest', coalesce((
      select jsonb_agg(jsonb_build_object('id', m.id, 'kind', m.kind, 'miles', m.miles, 'earned_at', m.earned_at,
        -- An app that's gone keeps its miles but not its name.
        'app_id', case when a.status = 'live' then a.id end, 'app', case when a.status = 'live' then a.name end, 'short_code', case when a.status = 'live' then a.short_code end) order by m.id desc)
      from (select * from private.miles x where x.user_id = auth.uid() order by x.id desc limit 20) m
      join public.apps a on a.id = m.app_id), '[]'::jsonb))
  from (select coalesce(sum(m.miles), 0) as total from private.miles m where m.user_id = auth.uid()) t
  cross join lateral private.miles_rank(t.total) r
$$;
revoke execute on function public.my_miles() from public, anon;
grant execute on function public.my_miles() to authenticated;

select cron.schedule('freesail-miles', '41 * * * *', $$ select private.award_miles() $$);
