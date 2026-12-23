-- Community picks (FreeSail 1.0, priority 4; decision 0015): apps ranked by
-- everything people tell us, not only likes. The same for everyone.
--
-- An app needs approval from at least two accounts (two likes, or two ratings),
-- and is left out while people mostly report it broken or rate it badly.
-- Counts go through a logarithm, so one big number can't decide it alone:
--   likes            3 x ln(1 + likes)
--   stars            4 x (average - 3.5), pulled towards 3.5 while there are few ratings
--   written reviews  2 x ln(1 + reviews shown)
--   works / broken   ln(1 + works) - 2 x ln(1 + broken), from the last 30 days
--   installs         ln(1 + TVs in the last 30 days), at most 200: they need no
--                    account, so they are easy to fake and count least
-- Same row shape as leaderboard(). The number of installs is not returned.
create function public.community_picks(p_limit int default 20)
returns table (
  rank           bigint,
  app_id         uuid,
  short_code     text,
  name           text,
  developer_name text,
  icon_url       text,
  cover_url      text,
  like_count     int,
  working_pct    numeric,
  rating_avg     numeric,
  rating_count   int
)
language sql
stable
security definer
set search_path = ''
as $$
  with candidates as (
    select a.*, (a.rating_sum + 5 * 3.5) / (a.rating_count + 5) as stars
    from public.apps a
    where a.status = 'live' and not a.is_adult
      and (a.like_count >= 2 or a.rating_count >= 2)
  ),
  signals as (
    select c.*,
      (select count(*) from public.reviews r
        where r.app_id = c.id and r.body is not null
          and not exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)) as written,
      (select count(*) from public.reports r
        where r.app_id = c.id and r.kind = 'working' and r.created_at > now() - interval '30 days') as works,
      (select count(*) from public.reports r
        where r.app_id = c.id and r.kind = 'broken' and r.created_at > now() - interval '30 days') as broken,
      (select count(distinct i.device_id) from public.installs i
        where i.app_id = c.id and i.created_at > now() - interval '30 days') as tvs
    from candidates c
    where c.stars >= 3
  ),
  scored as (
    select s.*,
      3 * ln(1 + s.like_count) + 4 * (s.stars - 3.5) + 2 * ln(1 + s.written)
        + ln(1 + s.works) - 2 * ln(1 + s.broken) + ln(1 + least(s.tvs, 200)) as score
    from signals s
    where s.broken < 2 or s.broken <= s.works
  )
  select row_number() over (order by s.score desc, s.listed_at, s.id),
         s.id, s.short_code::text, s.name, s.developer_name, s.icon_url, s.cover_url,
         s.like_count, s.working_pct, s.rating_avg, s.rating_count
  from scored s
  where s.score > 0
  order by 1
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$$;

revoke execute on function public.community_picks(int) from public;
grant execute on function public.community_picks(int) to anon, authenticated;
