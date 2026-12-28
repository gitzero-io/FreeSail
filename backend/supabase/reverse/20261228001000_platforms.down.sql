-- Reverses 20261228001000_platforms.sql. Stops with an error while projects without an Android
-- version exist: decide what happens to those first. All rows in public.downloads are lost.
begin;
do $$ begin
  if exists (select 1 from public.apps where package_name is null) then
    raise exception 'projects without an Android version still exist';
  end if;
end $$;
drop function public.catalog_app(uuid);
drop function public.catalog_apps(public.platform);
drop function private.app_platforms(uuid);
drop policy apps_android_only on public.apps;
drop table public.downloads;
drop trigger versions_need_package on public.versions;
drop function private.versions_need_package();
alter table public.apps drop column tv_ready;
alter table public.apps drop constraint apps_android_identity;
alter table public.apps alter column package_name set not null;
alter table public.apps alter column cert_sha256 set not null;
drop type public.download_kind;
drop type public.platform;

-- As they were before.
create or replace function public.community_picks(p_limit integer DEFAULT 20)
 RETURNS TABLE(rank bigint, app_id uuid, short_code text, name text, developer_name text, icon_url text, cover_url text, like_count integer, working_pct numeric, rating_avg numeric, rating_count integer)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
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
$function$
;

create or replace function public.leaderboard(p_period text, p_limit integer DEFAULT 50, p_offset integer DEFAULT 0)
 RETURNS TABLE(rank bigint, app_id uuid, short_code text, name text, developer_name text, icon_url text, cover_url text, like_count integer, period_likes bigint, score numeric, working_pct numeric, listed_at timestamp with time zone, rating_avg numeric, rating_count integer)
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if p_period not in ('week', 'month', 'all', 'rising') then
    raise exception using errcode = 'P0001', message = 'invalid_period',
      detail = 'period must be week, month, all or rising';
  end if;

  return query
  with windowed as (
    select
      a.id,
      count(l.app_id) filter (where l.created_at > now() - interval '7 days')  as likes_7d,
      count(l.app_id) filter (where l.created_at > now() - interval '30 days') as likes_30d,
      count(l.app_id) filter (where l.created_at <= now() - interval '7 days'
                                and l.created_at >  now() - interval '35 days') as likes_prev_28d
    from public.apps a
    left join public.likes l
      on l.app_id = a.id and l.created_at > now() - interval '35 days'
    where a.status = 'live' and not a.is_adult
    group by a.id
  ),
  scored as (
    select
      a.*,
      case p_period
        when 'week'   then w.likes_7d
        when 'month'  then w.likes_30d
        when 'rising' then w.likes_7d
        else a.like_count::bigint
      end as p_likes,
      case p_period
        when 'week'   then w.likes_7d::numeric
        when 'month'  then w.likes_30d::numeric
        when 'rising' then round(w.likes_7d / (w.likes_prev_28d / 4.0 + 1), 3)
        else a.like_count::numeric
      end as p_score
    from public.apps a
    join windowed w on w.id = a.id
    where p_period <> 'rising' or a.listed_at > now() - interval '60 days'
  )
  select
    row_number() over (order by s.p_score desc, s.like_count desc, s.listed_at asc, s.id),
    s.id, s.short_code::text, s.name, s.developer_name, s.icon_url, s.cover_url,
    s.like_count, s.p_likes, s.p_score, s.working_pct, s.listed_at,
    s.rating_avg, s.rating_count
  from scored s
  where p_period = 'all' or s.p_likes > 0
  order by 1
  limit least(greatest(coalesce(p_limit, 50), 1), 100)
  offset greatest(coalesce(p_offset, 0), 0);
end;
$function$
;

create or replace function public.lookup_code(p_code text)
 RETURNS TABLE(kind code_kind, id uuid)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select c.kind, c.ref_id
  from public.short_codes c
  where c.code = p_code
    and c.retired_at is null
    and (
      (c.kind = 'app' and exists (
         select 1 from public.apps a
         where a.id = c.ref_id and a.status = 'live' and not a.is_adult))
      or
      (c.kind = 'stack' and exists (
         select 1 from public.stacks s
         where s.id = c.ref_id and s.status = 'live'))
    );
$function$
;

commit;
