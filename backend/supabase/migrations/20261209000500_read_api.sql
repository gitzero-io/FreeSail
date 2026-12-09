-- FreeSail M1 / migration 05: read API for the TV app.
-- Spec: docs/SPEC.md §4.4 (leaderboard), §4.5 (codes), §4.3 (reports).
--
-- Functions called through Supabase RPC (POST /rest/v1/rpc/<name>):
--   lookup_code(code)                 -> what a short code opens
--   leaderboard(period, limit, offset) -> ranked live apps
--   recent_reports(app_id, limit)     -> "Is it working?" notes, no user ids
--
-- They are SECURITY DEFINER because they read tables clients can't read
-- directly (short_codes, likes, reports). Each one applies the public
-- visibility rule itself (live, not 18+), so they never leak hidden rows.

-- ---------------------------------------------------------------------------
-- apps.listed_at: when the app first went live
-- ---------------------------------------------------------------------------
-- "Rising" and the tie-break both mean the listing date, not when the draft
-- row was created.
alter table public.apps add column listed_at timestamptz;

create function private.apps_set_listed_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if new.status = 'live' and new.listed_at is null then
    new.listed_at := now();
  end if;
  return new;
end;
$$;

create trigger apps_set_listed_at
  before insert or update of status on public.apps
  for each row execute function private.apps_set_listed_at();

update public.apps set listed_at = created_at where status = 'live' and listed_at is null;

-- ---------------------------------------------------------------------------
-- lookup_code
-- ---------------------------------------------------------------------------
-- Returns one row when the code opens something publicly visible, otherwise
-- no rows (unknown, retired, reserved, 18+, in review: all look the same, so
-- the TV just says "No app or stack with that code").
create function public.lookup_code(p_code text)
returns table (kind public.code_kind, id uuid)
language sql
stable
security definer
set search_path = ''
as $$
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
$$;

-- ---------------------------------------------------------------------------
-- leaderboard
-- ---------------------------------------------------------------------------
-- period:
--   week   likes created in the last 7 days
--   month  likes created in the last 30 days
--   all    like_count
--   rising likes in the last 7 days / (likes in the 28 days before / 4 + 1),
--          only apps listed in the last 60 days
-- Week, month and rising leave out apps with no likes in the window.
-- Ties: like_count, then earliest listing.
create function public.leaderboard(
  p_period text,
  p_limit  int default 50,
  p_offset int default 0
)
returns table (
  rank           bigint,
  app_id         uuid,
  short_code     text,
  name           text,
  developer_name text,
  icon_url       text,
  cover_url      text,
  like_count     int,
  period_likes   bigint,
  score          numeric,
  working_pct    numeric,
  listed_at      timestamptz
)
language plpgsql
stable
security definer
set search_path = ''
as $$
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
    s.like_count, s.p_likes, s.p_score, s.working_pct, s.listed_at
  from scored s
  where p_period = 'all' or s.p_likes > 0
  order by 1
  limit least(greatest(coalesce(p_limit, 50), 1), 100)
  offset greatest(coalesce(p_offset, 0), 0);
end;
$$;

-- ---------------------------------------------------------------------------
-- recent_reports
-- ---------------------------------------------------------------------------
-- Working/broken reports for the app page, newest first. No user ids: the
-- TV shows what people said, not who said it.
create function public.recent_reports(p_app_id uuid, p_limit int default 10)
returns table (
  kind         public.report_kind,
  note         text,
  device_model text,
  android_sdk  int,
  version_name text,
  is_latest    boolean,
  created_at   timestamptz
)
language sql
stable
security definer
set search_path = ''
as $$
  select r.kind, r.note, r.device_model, r.android_sdk, v.version_name,
         (v.id = a.latest_version_id), r.created_at
  from public.apps a
  join public.reports r on r.app_id = a.id and r.kind in ('working', 'broken')
  join public.versions v on v.id = r.version_id and v.status = 'live'
  where a.id = p_app_id and a.status = 'live' and not a.is_adult
  order by r.created_at desc
  limit least(greatest(coalesce(p_limit, 10), 1), 50);
$$;

-- ---------------------------------------------------------------------------
-- Privileges (default execute was revoked in migration 04)
-- ---------------------------------------------------------------------------
grant execute on function public.lookup_code(text)               to anon, authenticated;
grant execute on function public.leaderboard(text, int, int)     to anon, authenticated;
grant execute on function public.recent_reports(uuid, int)       to anon, authenticated;
