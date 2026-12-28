-- 18+ apps in the normal lists, for apps that ask before opening one (decision 0020).
--
-- search_apps (the TV's Apps and Search), catalog_apps and catalog_app (the website) get
-- p_adult, off by default, and say which apps are 18+. TV versions up to 0.11.0 don't send
-- it: they have no question in front of a normal app page, so nothing changes for them.
-- The rest is as before: no 18+ apps in the tables, charts, picks, codes or sharing.
--
-- search_apps now runs with the owner's rights, because the policies on apps and versions
-- hide 18+ apps from everyone. What the policies checked is in its own WHERE: live, Android
-- (apps_android_only, decision 0019), and a live version.

drop function public.search_apps(text, text, text, int, text);
drop function public.catalog_apps(public.platform);
drop function public.catalog_app(uuid);

create function public.search_apps(
  p_query    text default null,
  p_category text default null,
  p_sort     text default 'relevance',
  p_limit    int  default 30,
  p_cursor   text default null,
  p_adult    boolean default false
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

create function public.catalog_apps(p_platform public.platform default null, p_adult boolean default false)
returns table (
  id             uuid,
  short_code     text,
  name           text,
  description    text,
  developer_name text,
  icon_url       text,
  cover_url      text,
  like_count     int,
  rating_avg     numeric,
  rating_count   int,
  tags           text[],
  listed_at      timestamptz,
  tv_ready       boolean,
  platforms      public.platform[],
  is_adult       boolean
)
language sql
stable
security definer
set search_path = ''
as $$
  select a.id, a.short_code::text, a.name, a.description, a.developer_name, a.icon_url, a.cover_url,
         a.like_count, a.rating_avg, a.rating_count, a.tags, a.listed_at, a.tv_ready, p.platforms, a.is_adult
  from public.apps a
  cross join lateral (select private.app_platforms(a.id) as platforms) p
  where a.status = 'live' and (not a.is_adult or p_adult is true)
    and case when p_platform is null then cardinality(p.platforms) > 0 else p_platform = any (p.platforms) end
  order by lower(a.name), a.id;
$$;

create function public.catalog_app(p_app_id uuid, p_adult boolean default false)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'id', a.id, 'short_code', a.short_code, 'name', a.name, 'description', a.description, 'tags', a.tags,
    'developer_name', a.developer_name, 'icon_url', a.icon_url, 'cover_url', a.cover_url,
    'preview_urls', a.preview_urls, 'like_count', a.like_count, 'rating_avg', a.rating_avg,
    'rating_count', a.rating_count, 'listed_at', a.listed_at, 'source_type', a.source_type,
    'package_name', a.package_name, 'tv_ready', a.tv_ready, 'is_adult', a.is_adult, 'platforms', private.app_platforms(a.id),
    'latest', (select jsonb_build_object(
        'id', v.id, 'version_code', v.version_code, 'version_name', v.version_name, 'min_sdk', v.min_sdk,
        'apk_url', v.apk_url, 'file_sha256', v.file_sha256, 'file_size', v.file_size, 'cert_sha256', v.cert_sha256,
        'permissions', v.permissions, 'scan_status', v.scan_status, 'scan_checked_at', v.scan_checked_at,
        'created_at', v.created_at)
      from public.versions v where v.id = a.latest_version_id and v.status = 'live'),
    'downloads', (select coalesce(jsonb_agg(jsonb_build_object(
        'id', d.id, 'platform', d.platform, 'kind', d.kind, 'url', d.url, 'version_name', d.version_name,
        'arch', d.arch, 'format', d.format, 'file_sha256', d.file_sha256, 'file_size', d.file_size,
        'signed_by', d.signed_by, 'scan_status', case when d.kind = 'file' then d.scan_status end,
        'scan_checked_at', d.scan_checked_at, 'created_at', d.created_at)
        order by d.platform, d.kind, d.arch, d.format), '[]')
      from public.downloads d
      where d.app_id = a.id and d.status = 'live' and (d.kind <> 'file' or d.scan_status in ('clean', 'unknown'))))
  from public.apps a
  where a.id = p_app_id and a.status = 'live' and (not a.is_adult or p_adult is true)
    and cardinality(private.app_platforms(a.id)) > 0;
$$;

revoke execute on function public.search_apps(text, text, text, int, text, boolean) from public;
grant execute on function public.search_apps(text, text, text, int, text, boolean) to anon, authenticated;
revoke execute on function public.catalog_apps(public.platform, boolean) from public;
grant execute on function public.catalog_apps(public.platform, boolean) to anon, authenticated;
revoke execute on function public.catalog_app(uuid, boolean) from public;
grant execute on function public.catalog_app(uuid, boolean) to anon, authenticated;
