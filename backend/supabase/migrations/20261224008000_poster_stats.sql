-- Statistics for people who post apps (decision 0016): each poster sees how
-- their own live apps are doing. Built from what is already recorded; nothing
-- new is collected.
--
-- my_app_stats() answers only for the signed-in account's own apps, and only
-- with totals: never a device id, an account or a time of day.
--   devices       devices that ever installed the app through FreeSail
--   new_devices   those whose FIRST install was in the last p_days UTC days
--   prev_devices  the same for the p_days before that; null while the app was
--                 not yet listed for all of them (nothing fair to compare with)
--   updates       other install records in the period: updates and reinstalls
--   daily         [{"day", "devices"}]: new devices for every day, zeros included
-- Install records need no account, so they can be faked; nothing public or
-- ranked uses these numbers.
create function public.my_app_stats(p_days int default 30)
returns table (
  app_id       uuid,
  short_code   text,
  name         text,
  icon_url     text,
  listed_at    timestamptz,
  devices      bigint,
  new_devices  bigint,
  prev_devices bigint,
  updates      bigint,
  favorites    int,
  rating_avg   numeric,
  rating_count int,
  shares       bigint,
  daily        jsonb
)
language sql
stable
security definer
set search_path = ''
as $$
  with span as (
    select d.today - d.n + 1 as start, d.today, d.n
    from (select (now() at time zone 'utc')::date as today,
                 least(greatest(coalesce(p_days, 30), 7), 90) as n) d
  ),
  mine as (
    select a.* from public.apps a
    where a.owner_id = (select auth.uid()) and a.status = 'live'
  ),
  firsts as (
    select i.app_id, i.device_id, (min(i.created_at) at time zone 'utc')::date as day
    from public.installs i
    where i.app_id in (select m.id from mine m)
    group by i.app_id, i.device_id
  ),
  per_day as (
    select f.app_id, f.day, count(*) as n from firsts f group by f.app_id, f.day
  )
  select m.id, m.short_code::text, m.name, m.icon_url, m.listed_at,
    (select coalesce(sum(p.n), 0)::bigint from per_day p where p.app_id = m.id),
    c.fresh,
    case when (m.listed_at at time zone 'utc')::date <= s.start - s.n then
      (select coalesce(sum(p.n), 0)::bigint from per_day p
        where p.app_id = m.id and p.day >= s.start - s.n and p.day < s.start) end,
    (select count(*) from public.installs i
      where i.app_id = m.id and i.created_at >= (s.start::timestamp at time zone 'utc')) - c.fresh,
    m.like_count, m.rating_avg, m.rating_count,
    (select count(*) from public.shares sh where sh.app_id = m.id),
    (select jsonb_agg(jsonb_build_object('day', g.d::date, 'devices', coalesce(p.n, 0)) order by g.d)
      from generate_series(s.start::timestamp, s.today::timestamp, interval '1 day') g(d)
      left join per_day p on p.app_id = m.id and p.day = g.d::date)
  from mine m
  cross join span s
  cross join lateral (
    select coalesce(sum(p.n), 0)::bigint as fresh from per_day p
    where p.app_id = m.id and p.day >= s.start
  ) c
  order by c.fresh desc, m.name;
$$;

revoke execute on function public.my_app_stats(int) from public, anon;
grant execute on function public.my_app_stats(int) to authenticated;
