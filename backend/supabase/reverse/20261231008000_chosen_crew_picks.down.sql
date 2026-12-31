-- Undoes 20261231008000_chosen_crew_picks.sql. The chosen list is deleted with it.
begin;
drop function public.community_picks(integer, boolean, boolean);
drop table private.crew_picks;

-- As in 20261231003000_nautical.sql.
CREATE OR REPLACE FUNCTION public.community_picks(p_limit integer DEFAULT 20, p_every boolean DEFAULT false)
 RETURNS TABLE(rank bigint, app_id uuid, short_code text, name text, developer_name text, icon_url text, cover_url text, like_count integer, working_pct numeric, rating_avg numeric, rating_count integer)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  with crew as (
    select m.user_id from private.miles m group by m.user_id having sum(m.miles) >= 250
  ),
  candidates as (
    select a.*, (a.rating_sum + 5 * 3.5) / (a.rating_count + 5) as stars
    from public.apps a
    where a.status = 'live' and not a.is_adult and a.package_name is not null
      and (p_every or a.tv_ready is distinct from false)
      and (a.like_count >= 2 or a.rating_count >= 2)
  ),
  signals as (
    select c.*,
      (select count(*) from public.likes l join crew on crew.user_id = l.user_id
        where l.app_id = c.id and l.user_id is distinct from c.owner_id) as crew,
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
  select row_number() over (order by s.crew desc, s.score desc, s.listed_at, s.id),
         s.id, s.short_code::text, s.name, s.developer_name, s.icon_url, s.cover_url,
         s.like_count, s.working_pct, s.rating_avg, s.rating_count
  from scored s
  where s.score > 0
  order by 1
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$function$;
revoke execute on function public.community_picks(integer, boolean) from public;
grant execute on function public.community_picks(integer, boolean) to anon, authenticated, service_role;
commit;
