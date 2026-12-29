-- Filters in search_apps, for the TV app (decision 0023): p_only has any of tv, open, free and
-- noaccount. TV versions that are out don't send it and get what they always got. The 18+
-- functions also return the category and the facts.

drop function public.search_apps(text, text, text, int, text, boolean);
create function public.search_apps(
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
  if not coalesce(p_only, '{}') <@ array['tv', 'open', 'free', 'noaccount'] then
    raise exception using errcode = 'P0001', message = 'invalid_filter',
      detail = 'only can have tv, open, free and noaccount';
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
    where a.status = 'live' and a.package_name is not null
      -- 18+ apps only when asked for, and never under Kids.
      and (not a.is_adult or (p_adult is true and p_category is distinct from 'kids'))
      -- The same tests as the tiers, written so the GIN indexes can find the
      -- candidates first instead of scoring every app.
      and (q = ''
        or a.short_code = q
        or a.search_doc @@ tsq
        or (qn <> '' and a.search_name like qn || '%')
        or (char_length(qn) >= 3 and a.search_name like '%' || qn || '%')
        or (qn <> '' and a.search_name operator(extensions.%) qn)
        or (char_length(qn) >= 4 and qn operator(extensions.<%) a.search_name))
      and (cats is null or a.category = any (cats))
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

revoke execute on function public.search_apps(text, text, text, int, text, boolean, text[]) from public;
grant execute on function public.search_apps(text, text, text, int, text, boolean, text[]) to anon, authenticated;

drop function public.adult_apps();
create function public.adult_apps()
returns table (
  id             uuid,
  short_code     text,
  name           text,
  description    text,
  developer_name text,
  icon_url       text,
  cover_url      text,
  like_count     int,
  package_name   text,
  cert_sha256    text,
  tags           text[],
  latest         jsonb,
  category       text
)
language sql
stable
security definer
set search_path = ''
as $$
  select a.id, a.short_code::text, a.name, a.description, a.developer_name, a.icon_url, a.cover_url,
         a.like_count, a.package_name, a.cert_sha256, a.tags,
         jsonb_build_object('version_code', v.version_code), a.category
  from public.apps a
  join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  where a.status = 'live' and a.is_adult
  order by lower(a.name), a.id
  limit 200;
$$;

revoke execute on function public.adult_apps() from public;
grant execute on function public.adult_apps() to anon, authenticated;

create or replace function public.adult_app(p_app_id uuid)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'id', a.id, 'short_code', a.short_code, 'name', a.name, 'description', a.description, 'tags', a.tags,
    'developer_name', a.developer_name, 'icon_url', a.icon_url, 'cover_url', a.cover_url,
    'preview_urls', a.preview_urls, 'like_count', a.like_count,
    'package_name', a.package_name, 'cert_sha256', a.cert_sha256,
    'source_type', a.source_type, 'is_adult', true,
    'category', a.category, 'open_source', a.open_source, 'price', a.price, 'needs_account', a.needs_account,
    'latest', jsonb_build_object(
      'id', v.id, 'version_code', v.version_code, 'version_name', v.version_name, 'min_sdk', v.min_sdk,
      'apk_url', v.apk_url, 'file_sha256', v.file_sha256, 'file_size', v.file_size, 'cert_sha256', v.cert_sha256,
      'permissions', v.permissions, 'scan_status', v.scan_status, 'scan_checked_at', v.scan_checked_at,
      'created_at', v.created_at),
    'modified_of', (select jsonb_build_object('name', o.name, 'short_code', o.short_code)
                    from public.apps o where o.id = a.modified_of_app_id and o.status = 'live'))
  from public.apps a
  join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  where a.id = p_app_id and a.status = 'live' and a.is_adult;
$$;
