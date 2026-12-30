-- TVs no longer list apps that are for phones only (decision 0026): tv_ready = false. Null (not known) still shows.
-- The apps on TVs call these functions already, so they need no update. The website has a section for phones and asks
-- for everything: p_every => true, and 'every' in p_only. An app's own code still finds it, and lookup_codes,
-- shared links and installed apps are unchanged.
--
-- Unchanged except for the lines with p_every, 'every' and tv_ready.

-- A new parameter makes a new function: the old one goes, so a call without it stays unambiguous.
drop function public.leaderboard(text, integer, integer);
drop function public.community_picks(integer);

CREATE OR REPLACE FUNCTION public.leaderboard(p_period text, p_limit integer DEFAULT 50, p_offset integer DEFAULT 0, p_every boolean DEFAULT false)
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
    where a.status = 'live' and not a.is_adult and a.package_name is not null
      and (p_every or a.tv_ready is distinct from false)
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
$function$;

CREATE OR REPLACE FUNCTION public.community_picks(p_limit integer DEFAULT 20, p_every boolean DEFAULT false)
 RETURNS TABLE(rank bigint, app_id uuid, short_code text, name text, developer_name text, icon_url text, cover_url text, like_count integer, working_pct numeric, rating_avg numeric, rating_count integer)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  with candidates as (
    select a.*, (a.rating_sum + 5 * 3.5) / (a.rating_count + 5) as stars
    from public.apps a
    where a.status = 'live' and not a.is_adult and a.package_name is not null
      and (p_every or a.tv_ready is distinct from false)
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
$function$;

revoke execute on function public.leaderboard(text, integer, integer, boolean), public.community_picks(integer, boolean) from public;
grant execute on function public.leaderboard(text, integer, integer, boolean), public.community_picks(integer, boolean) to anon, authenticated, service_role;

-- The TV's 18+ section.
CREATE OR REPLACE FUNCTION public.adult_apps()
 RETURNS TABLE(id uuid, short_code text, name text, description text, developer_name text, icon_url text, cover_url text, like_count integer, package_name text, cert_sha256 text, tags text[], latest jsonb, category text)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select a.id, a.short_code::text, a.name, a.description, a.developer_name, a.icon_url, a.cover_url,
         a.like_count, a.package_name, a.cert_sha256, a.tags,
         jsonb_build_object('version_code', v.version_code), a.category
  from public.apps a
  join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  where a.status = 'live' and a.is_adult and a.tv_ready is distinct from false
  order by lower(a.name), a.id
  limit 200;
$function$;

create or replace function public.search_apps(
  p_query    text default null,
  p_category text default null,
  p_sort     text default 'relevance',
  p_limit    int  default 30,
  p_cursor   text default null,
  p_adult    boolean default false,
  p_only     text[] default null
)
returns table (
  id                  uuid,
  short_code          text,
  name                text,
  description         text,
  developer_name      text,
  icon_url            text,
  cover_url           text,
  like_count          int,
  working_pct         numeric,
  package_name        text,
  cert_sha256         text,
  tags                text[],
  latest_version_code bigint,
  cursor              text,
  rating_avg          numeric,
  rating_count        int,
  is_adult            boolean
)
language plpgsql
stable
security definer
set search_path = ''
as $$
#variable_conflict use_column
declare
  q     text := left(btrim(regexp_replace(coalesce(p_query, ''), '\s+', ' ', 'g')), 100);
  qn    text;
  tsq   tsquery;
  cats  text[];
  sort  text := coalesce(p_sort, 'relevance');
  c     jsonb;
  dl    uuid;   -- the app whose Downloader code was typed
  c1 numeric; c2 numeric; c3 numeric; c4 text; c5 uuid;
begin
  if sort not in ('relevance', 'popular', 'new', 'updated', 'name') then
    raise exception using errcode = 'P0001', message = 'invalid_sort',
      detail = 'sort must be relevance, popular, new, updated or name';
  end if;
  if p_category is not null then
    -- A category, or a group with everything in it (the TV's chips are the groups).
    select array_agg(k.key) into cats from private.categories k where p_category in (k.key, k.grp);
    if cats is null then
      raise exception using errcode = 'P0001', message = 'invalid_category';
    end if;
  end if;
  if not coalesce(p_only, '{}') <@ array['tv', 'open', 'free', 'noaccount', 'every'] then
    raise exception using errcode = 'P0001', message = 'invalid_filter',
      detail = 'only can have tv, open, free, noaccount and every';
  end if;
  if p_cursor is not null then
    begin
      c := p_cursor::jsonb;
      c1 := (c ->> 0)::numeric; c2 := (c ->> 1)::numeric; c3 := (c ->> 2)::numeric;
      c4 := c ->> 3; c5 := (c ->> 4)::uuid;
    exception when others then
      raise exception using errcode = 'P0001', message = 'invalid_cursor';
    end;
    if jsonb_typeof(c) <> 'array' or jsonb_array_length(c) <> 5 or c5 is null then
      raise exception using errcode = 'P0001', message = 'invalid_cursor';
    end if;
  end if;

  if q ~ '^[0-9]{5,7}$' then
    select d.app_id into dl from private.downloader_codes d where d.code = q;
  end if;
  if q <> '' then
    qn := public.search_key(q);
    -- Every word as a prefix, all required: "smart tu" -> 'smart':* & 'tu':*
    select to_tsquery('simple'::regconfig, string_agg(quote_literal(w) || ':*', ' & '))
      into tsq
      from regexp_split_to_table(public.search_fold(q), '[^[:alnum:]]+') w
     where w <> '';
  else
    sort := case sort when 'relevance' then 'popular' else sort end;
  end if;

  return query
  with matched as (
    select
      a.*,
      a.search_name as nname,
      case
        when q = '' then 5
        when q ~ '^[0-9]{5,7}$' and a.short_code = q then 0
        when a.id = dl and not a.is_adult then 1
        when qn <> '' and a.search_name = qn then 1
        when qn <> '' and a.search_name like qn || '%' then 2
        when tsq is not null and a.search_doc @@ tsq then 3
        when qn <> '' and (
               (char_length(qn) >= 3 and a.search_name like '%' || qn || '%')
            or a.search_name operator(extensions.%) qn
            -- A typo in one word of a longer name ("jellyfn"); too loose for very short queries.
            or (char_length(qn) >= 4 and qn operator(extensions.<%) a.search_name)
        ) then 4
      end as tier
    from public.apps a
    where a.status = 'live' and a.package_name is not null
      -- 18+ apps only when asked for, and never under Kids.
      and (not a.is_adult or (p_adult is true and p_category is distinct from 'kids'))
      -- The same tests as the tiers, written so the GIN indexes can find the
      -- candidates first instead of scoring every app.
      and (q = ''
        or a.short_code = q
        or a.id = dl
        or a.search_doc @@ tsq
        or (qn <> '' and a.search_name like qn || '%')
        or (char_length(qn) >= 3 and a.search_name like '%' || qn || '%')
        or (qn <> '' and a.search_name operator(extensions.%) qn)
        or (char_length(qn) >= 4 and qn operator(extensions.<%) a.search_name))
      and (cats is null or a.category = any (cats))
      -- Apps checked to be for phones only stay out, unless their own code was typed or everything is asked for.
      and (a.tv_ready is distinct from false or 'every' = any (coalesce(p_only, '{}')) or a.short_code = q or a.id = dl)
      -- Every filter has to be known to be true.
      and ('tv'        = any (p_only) is not true or a.tv_ready)
      and ('open'      = any (p_only) is not true or a.open_source)
      and ('free'      = any (p_only) is not true or a.price = 'free')
      and ('noaccount' = any (p_only) is not true or not a.needs_account)
  ),
  keyed as (
    select
      m.*,
      v.version_code as v_code,
      -- Ascending sort keys: k1, k2, k3, k4 (text, "C" collation), id.
      case
        when sort = 'relevance' then m.tier::numeric
        when sort = 'popular'   then -m.like_count::numeric
        when sort = 'new'       then -round(extract(epoch from coalesce(m.listed_at, m.created_at))::numeric, 3)
        when sort = 'updated'   then -round(extract(epoch from coalesce(v.created_at, m.listed_at, m.created_at))::numeric, 3)
        else 0
      end as k1,
      case
        when sort = 'relevance' and m.tier = 3 then -round(ts_rank(m.search_doc, tsq)::numeric, 6)
        when sort = 'relevance' and m.tier = 4 then -round(greatest(extensions.similarity(m.nname, qn), extensions.word_similarity(qn, m.nname))::numeric, 6)
        else 0
      end as k2,
      case when sort = 'relevance' then -m.like_count::numeric else 0 end as k3,
      lower(m.name) collate "C" as k4
    from matched m
    left join public.versions v on v.id = m.latest_version_id and v.status = 'live'
    where m.tier is not null
  )
  select
    k.id, k.short_code::text, k.name, k.description, k.developer_name, k.icon_url, k.cover_url,
    k.like_count, k.working_pct, k.package_name, k.cert_sha256::text, k.tags, k.v_code,
    jsonb_build_array(k.k1, k.k2, k.k3, k.k4, k.id)::text,
    k.rating_avg, k.rating_count, k.is_adult
  from keyed k
  where p_cursor is null
     or (k.k1, k.k2, k.k3, k.k4, k.id) > (c1, c2, c3, c4 collate "C", c5)
  order by k.k1, k.k2, k.k3, k.k4, k.id
  limit least(greatest(coalesce(p_limit, 30), 1), 60);
end;
$$;
