-- Search (roadmap 0.10 item 16): visibility, the fixed query set, ranking,
-- categories, sorts and cursor paging. Fixture apps use made-up words
-- ("qwz...") so the catalog's real apps never interfere.
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select plan(63);

insert into auth.users (id) values (md5('search-owner')::uuid), (md5('search-mod')::uuid);
update public.users set role = 'moderator' where id = md5('search-mod')::uuid;

create temp table fx (k text primary key, id uuid);
grant select on fx to anon, authenticated;

create function pg_temp.app(
  k text, nm text, pkg text, dev text, tg text[], descr text,
  likes int, st public.listing_status default 'live', adult boolean default false,
  listed timestamptz default now()
) returns void language plpgsql as $$
declare a uuid; v uuid;
begin
  insert into public.apps (package_name, cert_sha256, name, developer_name, tags, description,
                           source_type, status, is_adult, owner_id)
  values (pkg, md5(k) || md5(k), nm, dev, tg, descr, 'apk_url', 'draft', adult, md5('search-owner')::uuid)
  returning id into a;
  insert into public.versions (app_id, version_code, apk_url, file_sha256, cert_sha256, status)
  values (a, 7, 'https://example.org/' || k || '.apk', md5(k || 'f') || md5(k || 'f'), md5(k) || md5(k), 'live')
  returning id into v;
  update public.apps set status = st, latest_version_id = v, like_count = likes, listed_at = listed where id = a;
  insert into fx values (k, a);
end;
$$;

-- The fixed query set, in made-up words:
--   qwzkodi   a package-name-only hit      (like "kodi" -> org.xbmc.kodi)
--   qwzvpn    a tag hit                     (like "vpn")
--   qwztube   a description hit             (like "youtube")
--   qwzjelly  a prefix of names             (like "jelly")
--   qwzjellyfn a typo                       (like "jellyfn")
--   the short code of one app
select pg_temp.app('media',  'Qwzmedia Center',          'org.qwzxbmc.qwzkodi', 'Qwz Team', '{media,video}', 'Plays everything.', 50);
select pg_temp.app('vpn1',   'Qwzshield',                'org.qwz.shield',      'Qwz Labs', '{qwzvpn,network}', 'Private network.', 20);
select pg_temp.app('vpn2',   'Qwzguard',                 'org.qwz.guard',       'Qwz Labs', '{QwzVPN,Remote Access}',         'Tunnels.', 40);
select pg_temp.app('player', 'Qwzpipe',                  'org.qwz.pipe',        'Qwz Pipe', '{video}',       'A light qwztube client.', 5);
select pg_temp.app('jelly1', 'Qwzjellyfin for Android TV','org.qwz.jellyfin',   'Qwz Jelly','{media}',       'Media server client.', 10);
select pg_temp.app('jelly2', 'Qwzjellyfish',             'org.qwz.jellyfish',   'Qwz Fish', '{games}',       'A game.', 30);
select pg_temp.app('jelly3', 'Qwzjelly',                 'org.qwz.jelly',       'Qwz Jelly','{tools}',       'Exact name.', 1);
select pg_temp.app('draft',  'Qwzhidden Draft',          'org.qwz.draft',       'Qwz Labs', '{qwzvpn}',      'Not live.', 99, 'draft');
select pg_temp.app('adult',  'Qwzhidden Adult',          'org.qwz.adult',       'Qwz Labs', '{qwzvpn}',      '18+.', 99, 'live', true);
-- Accents: stored and typed either way.
select pg_temp.app('accent1','Qwzémulateur Rétro',       'org.qwz.emu',         'Équipe Qwz','{Jeux}',       'Un qwzlecteur vidéo léger.', 3);
select pg_temp.app('accent2','Qwzcafe Player',           'org.qwz.cafe',        'Qwz Cafe', '{video}',       'Plain letters.', 2);
select pg_temp.app('accent3','Qwzstraße Navi',           'org.qwz.strasse',     'Qwz Weg',  '{tools}',       'Für Straßen.', 1);
select pg_temp.app('removed','Qwzhidden Removed',        'org.qwz.removed',     'Qwz Labs', '{qwzvpn}',      'Gone.', 99, 'removed');

create function pg_temp.names(q text, cat text default null, srt text default 'relevance', lim int default 30, cur text default null)
returns text[] language sql as $$
  select coalesce(array_agg(s.name order by s.ord), '{}')
  from (select r.name, row_number() over () as ord
        from public.search_apps(q, cat, srt, lim, cur) r
        where r.id in (select id from fx)) s;
$$;
grant execute on function pg_temp.names(text, text, text, int, text) to anon, authenticated;

set local role anon;

-- Visibility -------------------------------------------------------------------
select is(pg_temp.names('qwzhidden'), '{}', 'drafts, 18+ and removed apps are never found');
select is(pg_temp.names('qwzvpn'), array['Qwzguard', 'Qwzshield'], 'a tag finds only the public apps, more likes first');

-- The fixed query set --------------------------------------------------------
select is(pg_temp.names('qwzkodi'), array['Qwzmedia Center'], 'the package name is searched ("kodi" finds org.xbmc.kodi)');
select is(pg_temp.names('QWZVPN'), array['Qwzguard', 'Qwzshield'], 'case does not matter');
select is(pg_temp.names('qwztube'), array['Qwzpipe'], 'the description is searched');
select is(pg_temp.names('qwzjelly'), array['Qwzjelly', 'Qwzjellyfish', 'Qwzjellyfin for Android TV'],
  'exact name first, then names starting with it by likes');
select ok('Qwzjellyfin for Android TV' = any (pg_temp.names('qwzjellyfn')), 'a typo still finds the app');
select is((pg_temp.names('qwz jelly fish'))[1], 'Qwzjellyfish', 'spaces and word splits are forgiven (names compared without them)');
select is(pg_temp.names('qwz labs'), array['Qwzguard', 'Qwzshield'], 'the developer is searched; every word must match');
select is((pg_temp.names('qwzjel tv'))[1], 'Qwzjellyfin for Android TV', 'each word counts as a prefix');

-- Accents --------------------------------------------------------------------
select is(pg_temp.names('qwzemulateur'), array['Qwzémulateur Rétro'], 'an accented name is found without the accent');
select is(pg_temp.names('qwzémulateur'), array['Qwzémulateur Rétro'], 'and with it');
select is(pg_temp.names('QWZÉMULATEUR'), array['Qwzémulateur Rétro'], 'and in capitals');
select is(pg_temp.names('qwzcafé'), array['Qwzcafe Player'], 'an accent typed on a plain name still matches');
select is(pg_temp.names('qwzstrasse'), array['Qwzstraße Navi'], 'ß matches ss');
select is(pg_temp.names('qwzlecteur video'), array['Qwzémulateur Rétro'], 'the description is folded too (vidéo)');
select is(pg_temp.names('equipe qwz'), array['Qwzémulateur Rétro'], 'and the developer (Équipe)');
select is((pg_temp.names('qwzemulatuer'))[1], 'Qwzémulateur Rétro', 'a typo on an accented name still finds it');
select is(public.search_fold('Ångström Ærø Œuvre Łódź'), 'angstrom aero oeuvre lodz', 'search_fold drops accents and keeps the letters');
select is(public.search_fold('日本語 Кино'), '日本語 кино', 'search_fold keeps other scripts');

reset role;
create temp table code as select public.allocate_short_code('app', (select id from fx where k = 'player')) as c;
update public.apps set short_code = (select c from code) where id = (select id from fx where k = 'player');
grant select on code to anon;
set local role anon;
select is((select r.name from public.search_apps((select c from code)) r limit 1), 'Qwzpipe', 'the exact short code comes first');

select is(pg_temp.names('qwzzzzzzzzz'), '{}', 'no match: no rows');
select is(pg_temp.names('%'), '{}', 'a LIKE wildcard is not a wildcard');
select lives_ok($$ select * from public.search_apps($q$'; drop table public.apps; --$q$) $$, 'quotes and SQL in the query are just text');
select lives_ok($$ select * from public.search_apps('a:* & !b | (c') $$, 'tsquery syntax in the query is just text');
select lives_ok($$ select * from public.search_apps(repeat('x', 5000)) $$, 'a very long query is cut, not an error');

-- No query lists everything; categories --------------------------------------
select ok(array_length(pg_temp.names(''), 1) = 10, 'an empty query lists every public app');
select is((pg_temp.names(null))[1], 'Qwzmedia Center', 'an empty query sorts by likes');
select is(pg_temp.names('', 'network'), array['Qwzguard', 'Qwzshield'], 'a category filters by its tags (any case and spacing: "Remote Access")');
select is(pg_temp.names('qwzjelly', 'games'), array['Qwzjellyfish'], 'a category narrows a search');
select throws_ok($$ select * from public.search_apps('', 'nope') $$, 'P0001', 'invalid_category', 'an unknown category is refused');

-- Sorts ------------------------------------------------------------------------
select is(pg_temp.names('qwz labs', null, 'name'), array['Qwzguard', 'Qwzshield'], 'sort by name');
select is(pg_temp.names('qwzjelly', null, 'popular'), array['Qwzjellyfish', 'Qwzjellyfin for Android TV', 'Qwzjelly'], 'sort by likes');
select throws_ok($$ select * from public.search_apps('x', null, 'random') $$, 'P0001', 'invalid_sort', 'an unknown sort is refused');

-- Paging -----------------------------------------------------------------------
create temp table pages (n int, ids uuid[]);
grant select, insert on pages to anon;
do $$
declare cur text; got uuid[]; n int := 0; last text;
begin
  loop
    select array_agg(r.id), (array_agg(r.cursor))[count(*)] into got, last
      from (select * from public.search_apps('qwz', null, 'relevance', 2, cur)) r;
    exit when got is null;
    n := n + 1;
    insert into pages values (n, got);
    -- A new matching app arriving between pages doesn't move what's next.
    if n = 1 then
      reset role;
      perform pg_temp.app('late', 'Qwzlate', 'org.qwz.late', 'Qwz Late', '{}', 'Arrived later.', 0);
      set local role anon;
    end if;
    cur := last;
  end loop;
end;
$$;
select is((select count(*)::int from (select unnest(ids) from pages) x), (select count(distinct u)::int from (select unnest(ids) u from pages) x),
  'paging never repeats an app');
select ok((select count(*) from (select unnest(ids) from pages) x) >= 10, 'paging reaches every app');
select ok((select bool_and(cardinality(ids) <= 2) from pages), 'pages hold at most the limit');
select is(
  (select array_agg(u order by n, o) from pages, unnest(ids) with ordinality t(u, o)),
  (select array_agg(r.id) from public.search_apps('qwz', null, 'relevance', 60) r),
  'pages join up into the same order as one big page');
select throws_ok($$ select * from public.search_apps('x', null, 'relevance', 30, 'not a cursor') $$, 'P0001', 'invalid_cursor', 'a bad cursor is refused');
select is((select count(*)::int from public.search_apps('', null, 'popular', 1000)), least(60, (select count(*)::int from public.search_apps('', null, 'popular', 60))),
  'at most 60 rows a page');

-- Browse (item 17): no query, one category or all, each order ------------------
reset role;
-- Which categories an app with these tags is in, in the TV's chip order.
create function pg_temp.cats(tg text[]) returns text[] language plpgsql as $$
begin
  update public.apps set tags = tg where id = (select id from fx where k = 'late');
  return (select coalesce(array_agg(c order by o), '{}')
    from unnest(array['video','music','games','live_tv','browsers','network','launchers','tools','kids']) with ordinality x(c, o)
    where 'Qwzlate' = any (pg_temp.names('', c, 'new', 60)));
end;
$$;
update public.apps set listed_at = now() + interval '1 day' where id = (select id from fx where k = 'late');
select is(pg_temp.cats('{media,video,music}'), array['video'], 'an app is in one category (decision 0023): video before music');
select is(pg_temp.cats('{games,remote-play}'), array['games'], 'two tags of one category count once');
select is(pg_temp.cats('{browser,tools}'), array['browsers'], 'a browser is not also a tool');
select is(pg_temp.cats('{Live TV}'), array['live_tv'], 'capitals and spaces in a tag do not matter');
select is(pg_temp.cats('{live-tv}'), array['live_tv'], 'nor do dashes');
select is(pg_temp.cats('{Emulators}'), array['games'], 'plurals are listed');
select is(pg_temp.cats('{Launchers}'), array['launchers'], 'launchers');
select is(pg_temp.cats('{children}'), array['kids'], 'kids');
select is(pg_temp.cats('{ad-free}'), '{}', 'a tag of no category');

-- Known dates, ahead of every real app: three apps listed and updated in opposite orders.
update public.apps a set listed_at = now() + make_interval(days => 30 + x.n), tags = '{kids}'
  from (values ('vpn1', 3), ('vpn2', 2), ('player', 1)) x(k, n) where a.id = (select id from fx where fx.k = x.k);
update public.versions v set created_at = now() + make_interval(days => 40 - x.n)
  from (values ('vpn1', 3), ('vpn2', 2), ('player', 1)) x(k, n) where v.app_id = (select id from fx where fx.k = x.k);
set local role anon;
select is((pg_temp.names('', 'kids', 'new', 60))[1:3], array['Qwzshield', 'Qwzguard', 'Qwzpipe'], 'New: latest listed first');
select is((pg_temp.names('', 'kids', 'updated', 60))[1:3], array['Qwzpipe', 'Qwzguard', 'Qwzshield'], 'Recently updated: latest version first');
select is(pg_temp.names('', 'kids', 'popular', 60), array['Qwzguard', 'Qwzshield', 'Qwzpipe'], 'Popular: most likes first');
select is(pg_temp.names('', 'kids', 'name', 60), array['Qwzguard', 'Qwzpipe', 'Qwzshield'], 'A-Z');

-- Every order pages through the whole catalog with no repeats or gaps.
create function pg_temp.paged(srt text) returns uuid[] language plpgsql as $$
declare cur text; got uuid[]; last text; ids uuid[] := '{}';
begin
  loop
    select array_agg(r.id), (array_agg(r.cursor))[count(*)] into got, last
      from (select * from public.search_apps('', null, srt, 7, cur)) r;
    exit when got is null or cardinality(ids) > 5000;
    ids := ids || got; cur := last;
  end loop;
  return ids;
end;
$$;
select is((select array_agg(u order by u) from unnest(pg_temp.paged(s)) u),
          (select array_agg(a.id order by a.id) from public.apps a where a.status = 'live' and not a.is_adult and a.tv_ready is distinct from false),
          'every app once when paging by ' || s)
  from unnest(array['popular', 'new', 'updated', 'name']) s;

-- Owners and moderators see only what everyone sees -------------------------------
reset role;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('search-owner'))::text, true);
set local role authenticated;
select is(pg_temp.names('qwzhidden'), '{}', 'an owner does not find their own draft through search');
reset role;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('search-mod'))::text, true);
set local role authenticated;
select is(pg_temp.names('qwzhidden'), '{}', 'a moderator does not find hidden apps through search');
reset role;

-- The function itself ---------------------------------------------------------------
select is((select provolatile::text from pg_proc where oid = 'public.search_apps(text,text,text,int,text,boolean,text[])'::regprocedure), 's',
  'stable, so the TV can call it with GET');
select ok((select prosecdef and proconfig @> array['search_path=""'] from pg_proc where oid = 'public.search_apps(text,text,text,int,text,boolean,text[])'::regprocedure),
  'runs with its owner''s rights and an empty search path; what it may show is checked in it (decision 0020)');

-- A like doesn't count as an edit (search_doc is derived).
select ok((select updated_at from public.apps where id = (select id from fx where k = 'media')) < now() + interval '1 second', 'fixture present');
update public.apps set updated_at = '2026-01-01', like_count = 50 where id = (select id from fx where k = 'media');
update public.apps set like_count = 51 where id = (select id from fx where k = 'media');
select is((select updated_at from public.apps where id = (select id from fx where k = 'media')), '2026-01-01'::timestamptz,
  'a like count change does not touch updated_at (search_doc ignored)');

select * from finish();
rollback;
