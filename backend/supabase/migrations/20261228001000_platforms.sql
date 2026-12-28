-- One project, several systems (decision 0019). FreeSail stays one catalog; Windows, macOS,
-- Linux, iOS and web entries hang off the same public.apps row as the Android APK.
--
-- Android is unchanged: APKs stay in public.versions. TVs already in use read public.apps
-- directly and expect a package name on every row, so a project WITHOUT an Android version
-- must never reach them: see "Android readers" below. Nothing writes to the new table yet.

create type public.platform as enum ('android', 'windows', 'macos', 'linux', 'ios', 'web');
create type public.download_kind as enum ('file', 'store', 'web');

-- ---------------------------------------------------------------------------
-- Projects without an Android version have neither a package nor a certificate.
-- ---------------------------------------------------------------------------
alter table public.apps alter column package_name drop not null;
alter table public.apps alter column cert_sha256 drop not null;
alter table public.apps add constraint apps_android_identity
  check ((package_name is null) = (cert_sha256 is null));

-- Does the Android version work with a TV remote? Null = not known. A TV should hide an app
-- only when this is false. The 20 phone apps of 20261224006000 were not picked for TV; two of
-- them do have a TV launcher entry.
alter table public.apps add column tv_ready boolean;
update public.apps set tv_ready = package_name in ('com.ichi2.anki', 'com.termux')
where id::text like '5eed0001-%' and tags[1] = 'mobile';

-- An APK needs an app with a package: a project without one can't get Android versions.
create function private.versions_need_package()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if exists (select 1 from public.apps a where a.id = new.app_id and a.package_name is null) then
    raise exception using errcode = 'P0001', message = 'app_has_no_package';
  end if;
  return new;
end;
$$;
revoke execute on function private.versions_need_package() from public;
create trigger versions_need_package before insert or update of app_id on public.versions
  for each row execute function private.versions_need_package();

-- ---------------------------------------------------------------------------
-- Downloads and links for every system except Android.
-- ---------------------------------------------------------------------------
create table public.downloads (
  id              uuid primary key default gen_random_uuid(),
  app_id          uuid not null references public.apps (id) on delete cascade,
  platform        public.platform not null check (platform <> 'android'),
  kind            public.download_kind not null,
  url             text not null check (url ~ '^https://[^[:space:]/@]+[.][^[:space:]/@]+(/[^[:space:]]*)?$'
                                       and char_length(url) <= 2000),
  version_name    text check (char_length(version_name) between 1 and 60),
  -- Files only.
  arch            text check (arch in ('universal', 'x64', 'arm64', 'x86')),
  format          text check (format ~ '^[a-z0-9.]{2,12}$'),    -- exe, msi, dmg, appimage, deb, ...
  file_sha256     public.sha256_hex,
  file_size       bigint check (file_size > 0),
  signed_by       text check (char_length(signed_by) between 1 and 200),  -- null = unsigned
  scan_status     public.scan_status not null default 'pending',
  scan_checked_at timestamptz,
  status          public.listing_status not null default 'draft',
  created_at      timestamptz not null default now(),
  -- A file is pinned by its hash and size, like an APK. Links have nothing to pin.
  constraint downloads_file_fields check (
    case when kind = 'file'
      then arch is not null and format is not null and file_sha256 is not null and file_size is not null
      else arch is null and format is null and file_sha256 is null and file_size is null and signed_by is null
    end),
  -- 'web' is a site and nothing else; iOS only through Apple.
  constraint downloads_platform_kind check ((platform = 'web') = (kind = 'web') and (platform <> 'ios' or kind = 'store')),
  constraint downloads_ios_store check (platform <> 'ios' or url ~ '^https://(apps|testflight)[.]apple[.]com/')
);
-- One current download per system, processor and file type. An update replaces the live one.
create unique index downloads_one_live on public.downloads (app_id, platform, kind, arch, format)
  nulls not distinct where status = 'live';
create index downloads_app on public.downloads (app_id);

-- What the public may see: live, on a public app, and for a file, scanned and not flagged.
-- Owners get their hidden ones through a function, once posting exists.
alter table public.downloads enable row level security;
grant select on public.downloads to anon, authenticated;
create policy downloads_read on public.downloads
  for select to anon, authenticated
  using (
    (status = 'live' and (kind <> 'file' or scan_status in ('clean', 'unknown')) and public.is_public_app(app_id))
    or (select public.is_moderator())
  );

-- ---------------------------------------------------------------------------
-- Android readers: the TV app and today's website never see a project without an APK.
-- Restrictive, so it also holds for its owner and for moderators, whose TVs would break too.
-- search_apps runs with the caller's rights, so this covers it.
-- ---------------------------------------------------------------------------
create policy apps_android_only on public.apps
  as restrictive for select to anon, authenticated
  using (package_name is not null);

-- These three run with the owner's rights and skip that policy. Unchanged except for
-- "and a.package_name is not null".
create or replace function public.community_picks(p_limit integer DEFAULT 20)
 RETURNS TABLE(rank bigint, app_id uuid, short_code text, name text, developer_name text, icon_url text, cover_url text, like_count integer, working_pct numeric, rating_avg numeric, rating_count integer)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  with candidates as (
    select a.*, (a.rating_sum + 5 * 3.5) / (a.rating_count + 5) as stars
    from public.apps a
    where a.status = 'live' and not a.is_adult and a.package_name is not null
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
    where a.status = 'live' and not a.is_adult and a.package_name is not null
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
         where a.id = c.ref_id and a.status = 'live' and not a.is_adult and a.package_name is not null))
      or
      (c.kind = 'stack' and exists (
         select 1 from public.stacks s
         where s.id = c.ref_id and s.status = 'live'))
    );
$function$
;


-- ---------------------------------------------------------------------------
-- Every system: what the website will read.
-- ---------------------------------------------------------------------------
create function private.app_platforms(p_app_id uuid)
returns public.platform[]
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce(array_agg(x.p order by x.p), '{}')
  from (
    select 'android'::public.platform as p
    from public.apps a join public.versions v on v.id = a.latest_version_id and v.status = 'live'
    where a.id = p_app_id
    union
    select d.platform from public.downloads d
    where d.app_id = p_app_id and d.status = 'live' and (d.kind <> 'file' or d.scan_status in ('clean', 'unknown'))
  ) x;
$$;
revoke execute on function private.app_platforms(uuid) from public;

-- Every public project, for one system or all of them.
create function public.catalog_apps(p_platform public.platform default null)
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
  platforms      public.platform[]
)
language sql
stable
security definer
set search_path = ''
as $$
  select a.id, a.short_code::text, a.name, a.description, a.developer_name, a.icon_url, a.cover_url,
         a.like_count, a.rating_avg, a.rating_count, a.tags, a.listed_at, a.tv_ready, p.platforms
  from public.apps a
  cross join lateral (select private.app_platforms(a.id) as platforms) p
  where a.status = 'live' and not a.is_adult
    and case when p_platform is null then cardinality(p.platforms) > 0 else p_platform = any (p.platforms) end
  order by lower(a.name), a.id;
$$;

-- One public project with everything it can be downloaded as. Null for any other app.
create function public.catalog_app(p_app_id uuid)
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
    'package_name', a.package_name, 'tv_ready', a.tv_ready, 'platforms', private.app_platforms(a.id),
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
  where a.id = p_app_id and a.status = 'live' and not a.is_adult
    and cardinality(private.app_platforms(a.id)) > 0;
$$;

revoke execute on function public.catalog_apps(public.platform) from public;
revoke execute on function public.catalog_app(uuid) from public;
grant execute on function public.catalog_apps(public.platform) to anon, authenticated;
grant execute on function public.catalog_app(uuid) to anon, authenticated;
