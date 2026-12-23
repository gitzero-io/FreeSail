-- Reverses migrations/20261223001000_reviews.sql (decision 0014). Run by hand only.
-- DELETES every rating and review. TVs that show ratings then show none.
begin;
select cron.unschedule('freesail-rating-events-purge');
drop function public.reported_reviews();
drop function public.moderate_review(uuid, boolean);
drop function public.report_review(uuid, public.review_report_reason);
drop table private.review_reports;
drop function private.alert_review_report();
drop type public.review_report_reason;
drop function public.start_review_pairing(uuid);
drop function public.review_target(uuid);
drop function public.set_review_body(uuid, text);
drop function public.app_reviews(uuid, int, timestamptz, uuid);
drop function public.rate_app(uuid, int);
drop function public.my_review(uuid);
drop function public.leaderboard(text, int, int);
drop function public.search_apps(text, text, text, int, text);
drop function public.resolve_post_pairing(text, text, text);
drop function private.start_pairing(uuid, uuid);
delete from private.post_pairings where review_id is not null;
alter table private.post_pairings drop constraint post_pairings_one_target, drop column review_id;
drop table public.reviews;
drop table private.review_locks;
drop table private.rating_events;
drop function private.reviews_touch();
drop function private.ratings_guard();
drop function private.ratings_log();
drop function private.reviews_count();

-- The functions as they were.
create function private.start_pairing(p_report_id uuid)
returns table (token text, code text, expires_at timestamptz)
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_user  uuid := auth.uid();
  v_token text := replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '');
  v_code  text;
  v_exp   timestamptz;
  i       int := 0;
begin
  if v_user is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  if (select count(*) from private.post_pairings p
      where p.user_id = v_user and p.created_at > now() - interval '24 hours') >= 30 then
    raise exception using errcode = 'P0001', message = 'pairing_rate_limited';
  end if;

  delete from private.post_pairings p
   where p.user_id = v_user and p.claimed_at is null
     and (p.report_id is null) = (p_report_id is null);

  -- A code must not clash with another unexpired, unused pairing.
  loop
    v_code := lpad((('x' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 8))::bit(32)::bigint % 1000000)::text, 6, '0');
    exit when not exists (
      select 1 from private.post_pairings p
      where p.code = v_code and p.claimed_at is null and p.expires_at > now());
    i := i + 1;
    if i > 20 then
      raise exception using errcode = 'P0001', message = 'pairing_rate_limited';
    end if;
  end loop;

  insert into private.post_pairings (user_id, code, token_hash, report_id)
  values (v_user, v_code, sha256(convert_to(v_token, 'UTF8')), p_report_id)
  returning post_pairings.expires_at into v_exp;

  return query select v_token, v_code, v_exp;
end;
$$;

create or replace function public.start_post_pairing()
returns table (token text, code text, expires_at timestamptz)
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  return query select * from private.start_pairing(null);
end;
$$;

create or replace function public.start_note_pairing(p_report_id uuid)
returns table (token text, code text, expires_at timestamptz)
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  if auth.uid() is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  if not exists (select 1 from public.reports r
                 where r.id = p_report_id and r.user_id = auth.uid() and r.kind in ('working', 'broken')) then
    raise exception using errcode = 'P0001', message = 'report_not_found';
  end if;
  return query select * from private.start_pairing(p_report_id);
end;
$$;

create or replace function public.post_pairing_status()
returns table (claimed boolean, expired boolean, post_status public.listing_status,
               app_name text, short_code text)
language sql
stable
security definer
set search_path = ''
as $$
  select p.claimed_at is not null,
         (p.claimed_at is null and p.expires_at <= now())
           or (p.claimed_at is not null and p.claimed_at + interval '2 hours' <= now()),
         po.status,
         a.name,
         (select c.code from public.short_codes c
           where c.kind = 'app' and c.ref_id = a.id and c.retired_at is null limit 1)
  from private.post_pairings p
  left join public.posts po on po.id = p.post_id
  left join public.apps a on a.id = po.app_id
  where p.user_id = auth.uid() and p.report_id is null
  order by p.created_at desc
  limit 1;
$$;

create function public.resolve_post_pairing(p_token text, p_code text, p_ip text)
returns table (pairing_id uuid, user_id uuid, new_token text, report_id uuid)
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  p     record;
  v_new text;
begin
  if p_token is not null and p_token <> '' then
    select * into p from private.post_pairings x
     where x.token_hash = sha256(convert_to(p_token, 'UTF8'))
       and ((x.claimed_at is null and x.expires_at > now())
            or x.claimed_at > now() - interval '2 hours')
     for update;
  elsif p_code ~ '^[0-9]{6}$' then
    if (select count(*) from private.pairing_failures f
        where f.ip = coalesce(p_ip, '') and f.at > now() - interval '10 minutes') >= 10
       or (select count(*) from private.pairing_failures f
           where f.at > now() - interval '10 minutes') >= 300 then
      raise exception using errcode = 'P0001', message = 'pairing_rate_limited';
    end if;
    select * into p from private.post_pairings x
     where x.code = p_code and x.claimed_at is null and x.expires_at > now()
     for update;
  end if;

  if p.id is null then
    if p_token is null or p_token = '' then
      insert into private.pairing_failures (ip) values (coalesce(p_ip, ''));
      delete from private.pairing_failures f where f.at < now() - interval '1 hour';
    end if;
    return;
  end if;

  if p_token is null or p_token = '' then
    v_new := replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '');
  end if;
  update private.post_pairings x
     set claimed_at = coalesce(x.claimed_at, now()),
         token_hash = coalesce(sha256(convert_to(v_new, 'UTF8')), x.token_hash)
   where x.id = p.id;
  return query select p.id, p.user_id, v_new, p.report_id;
end;
$$;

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

create function public.search_apps(
  p_query    text default null,
  p_category text default null,
  p_sort     text default 'relevance',
  p_limit    int  default 30,
  p_cursor   text default null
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
  cursor              text
)
language plpgsql
stable
security invoker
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
  c1 numeric; c2 numeric; c3 numeric; c4 text; c5 uuid;
begin
  if sort not in ('relevance', 'popular', 'new', 'updated', 'name') then
    raise exception using errcode = 'P0001', message = 'invalid_sort',
      detail = 'sort must be relevance, popular, new, updated or name';
  end if;
  if p_category is not null then
    -- The TV's categories (tv-app util/Categories.kt), as tag keys: lowercase
    -- letters and digits only, like tagKey() there ("Live TV" -> "livetv").
    cats := case p_category
      when 'video'     then array['media', 'video', 'player', 'players', 'movies', 'mediacenter']
      when 'music'     then array['music', 'audio', 'radio', 'podcasts']
      when 'games'     then array['games', 'game', 'emulator', 'emulators', 'remoteplay', 'retro']
      when 'live_tv'   then array['livetv', 'sports', 'news']
      when 'browsers'  then array['browser', 'browsers', 'web']
      when 'network'   then array['vpn', 'network', 'networking', 'remoteaccess']
      when 'launchers' then array['launcher', 'launchers', 'keyboard', 'homescreen']
      when 'tools'     then array['tools', 'tool', 'utilities', 'utility', 'files']
      when 'kids'      then array['kids', 'children', 'family']
    end;
    if cats is null then
      raise exception using errcode = 'P0001', message = 'invalid_category';
    end if;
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
    where a.status = 'live' and not a.is_adult
      -- The same tests as the tiers, written so the GIN indexes can find the
      -- candidates first instead of scoring every app.
      and (q = ''
        or a.short_code = q
        or a.search_doc @@ tsq
        or (qn <> '' and a.search_name like qn || '%')
        or (char_length(qn) >= 3 and a.search_name like '%' || qn || '%')
        or (qn <> '' and a.search_name operator(extensions.%) qn)
        or (char_length(qn) >= 4 and qn operator(extensions.<%) a.search_name))
      and (cats is null or exists (
        select 1 from unnest(a.tags) t where regexp_replace(lower(t), '[^[:alnum:]]', '', 'g') = any (cats)))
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
    left join public.versions v on v.id = m.latest_version_id
    where m.tier is not null
  )
  select
    k.id, k.short_code::text, k.name, k.description, k.developer_name, k.icon_url, k.cover_url,
    k.like_count, k.working_pct, k.package_name, k.cert_sha256::text, k.tags, k.v_code,
    jsonb_build_array(k.k1, k.k2, k.k3, k.k4, k.id)::text
  from keyed k
  where p_cursor is null
     or (k.k1, k.k2, k.k3, k.k4, k.id) > (c1, c2, c3, c4 collate "C", c5)
  order by k.k1, k.k2, k.k3, k.k4, k.id
  limit least(greatest(coalesce(p_limit, 30), 1), 60);
end;
$$;

create or replace function private.nightly_counters()
returns void
language sql
security definer
set search_path = ''
as $$
  select private.recompute_working_pct(null);
  update public.apps a
  set like_count = coalesce(l.n, 0)
  from public.apps a2
  left join (select app_id, count(*)::int as n from public.likes group by app_id) l
    on l.app_id = a2.id
  where a.id = a2.id and a.like_count <> coalesce(l.n, 0);
$$;
create or replace function public.touch_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if (to_jsonb(new) - 'like_count' - 'working_pct' - 'updated_at' - 'search_doc' - 'search_name')
     is distinct from
     (to_jsonb(old) - 'like_count' - 'working_pct' - 'updated_at' - 'search_doc' - 'search_name') then
    new.updated_at := now();
  end if;
  return new;
end;
$$;
alter table public.apps drop column rating_avg;
alter table public.apps drop column rating_sum, drop column rating_count;

revoke execute on function private.start_pairing(uuid) from public, anon, authenticated;
revoke execute on function public.resolve_post_pairing(text, text, text) from public, anon, authenticated;
revoke execute on function public.leaderboard(text, int, int) from public;
revoke execute on function public.search_apps(text, text, text, int, text) from public;
grant execute on function public.resolve_post_pairing(text, text, text) to service_role;
grant execute on function public.leaderboard(text, int, int) to anon, authenticated;
grant execute on function public.search_apps(text, text, text, int, text) to anon, authenticated;
commit;
