-- One project, several systems (migration 20261228001000).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('pf-' || k)::uuid $$;
insert into auth.users (id) values (md5('pf-owner')::uuid), (md5('pf-mod')::uuid), (md5('pf-fan')::uuid);
update public.users set role = 'moderator' where id = md5('pf-mod')::uuid;

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, owner_id, like_count)
select pg_temp.app(k), pkg, case when pkg is not null then repeat('d', 64) end, 'Pf ' || k, 'Dev', 'github',
       s::public.listing_status, adult, md5('pf-owner')::uuid, 5
from (values ('droid', 'org.pf.droid', 'live', false), ('both', 'org.pf.both', 'live', false), ('desk', null, 'live', false),
             ('phone', null, 'live', false), ('draft', null, 'draft', false), ('grown', null, 'live', true),
             ('empty', null, 'live', false), ('bad', null, 'live', false)) v(k, pkg, s, adult);
insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status)
select pg_temp.app(k), 3, '1.3', 'https://example.org/' || k || '.apk', md5('pf' || k) || md5(k), repeat('d', 64), 'live', 'clean'
from unnest(array['droid', 'both']) k;
insert into public.downloads (app_id, platform, kind, url, arch, format, file_sha256, file_size, scan_status, status)
select pg_temp.app(k), p::public.platform, 'file', 'https://example.org/' || k || '.' || f, 'x64', f, md5(k || f) || md5(p), 10,
       scan::public.scan_status, s::public.listing_status
from (values ('both', 'windows', 'exe', 'clean', 'live'), ('both', 'linux', 'deb', 'pending', 'live'), ('both', 'macos', 'dmg', 'clean', 'draft'),
             ('desk', 'linux', 'appimage', 'unknown', 'live'), ('draft', 'windows', 'exe', 'clean', 'live'),
             ('grown', 'windows', 'exe', 'clean', 'live'), ('bad', 'windows', 'exe', 'flagged', 'live')) v(k, p, f, scan, s);
insert into public.downloads (app_id, platform, kind, url, status) values
  (pg_temp.app('phone'), 'ios', 'store', 'https://apps.apple.com/app/id1', 'live'),
  (pg_temp.app('phone'), 'web', 'web', 'https://example.org', 'live');
select public.allocate_short_code('app', pg_temp.app(k)) from unnest(array['droid', 'desk']) k;
create temp table codes as select a.id, a.short_code::text as code from public.apps a where a.id in (pg_temp.app('droid'), pg_temp.app('desk'));
grant select on codes to anon, authenticated;
grant execute on all functions in schema pg_temp to anon, authenticated;

delete from private.crew_picks;
insert into private.crew_picks (app_id, position) select pg_temp.app(k), n from unnest(array['droid', 'both', 'desk', 'phone', 'grown', 'bad']) with ordinality x (k, n);

-- Android readers: exactly the apps with a package, for everyone.
set local role anon;
select results_eq($$ select name from public.apps where name like 'Pf %' order by 1 $$, array['Pf both', 'Pf droid'], 'the apps table has only Android apps');
select is((select count(*)::int from public.apps where package_name is null or cert_sha256 is null), 0, 'every row a TV reads has a package and certificate');
select results_eq($$ select name from public.search_apps('Pf') where name like 'Pf %' order by 1 $$, array['Pf both', 'Pf droid'], 'and so has search');
select results_eq($$ select name from public.leaderboard('all', 100, 0) where name like 'Pf %' order by 1 $$, array['Pf both', 'Pf droid'], 'the charts');
select results_eq($$ select name from public.community_picks(50) where name like 'Pf %' order by 1 $$, array['Pf both', 'Pf droid'], 'and the picks');
select is((select count(*)::int from public.lookup_code((select code from codes where id = pg_temp.app('droid')))), 1, 'an Android code opens');
select is((select count(*)::int from public.lookup_code((select code from codes where id = pg_temp.app('desk')))), 0, 'a code without an Android app does not, on a TV');
reset role;
set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('pf-owner')::uuid)::text, true);
select is((select count(*)::int from public.apps where package_name is null), 0, 'not even for the owner of one');
select is((select count(*)::int from public.search_apps('Pf') where package_name is null), 0, 'nor in their search');
select is((select count(*)::int from public.downloads where app_id = pg_temp.app('draft')), 0, 'and hidden downloads stay hidden');
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('pf-mod')::uuid)::text, true);
select is((select count(*)::int from public.apps where package_name is null), 0, 'nor for a moderator');
select is((select count(*)::int from public.downloads where app_id = pg_temp.app('bad')), 1, 'who can see a flagged download');
reset role;

-- Every system.
set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select results_eq($$ select name, platforms::text from public.catalog_apps() where name like 'Pf %' $$,
  $$ values ('Pf both', '{android,windows}'), ('Pf desk', '{linux}'), ('Pf droid', '{android}'), ('Pf phone', '{ios,web}') $$,
  'the catalog has every public project with something to get, and its systems');
select results_eq($$ select name from public.catalog_apps('windows') where name like 'Pf %' $$, array['Pf both'], 'one system');
select results_eq($$ select name from public.catalog_apps('android') where name like 'Pf %' $$, array['Pf both', 'Pf droid'], 'Android');
select is(public.catalog_app(pg_temp.app('both')) -> 'latest' ->> 'version_code', '3', 'a project opens with its APK');
select is(jsonb_array_length(public.catalog_app(pg_temp.app('both')) -> 'downloads'), 1, 'and only its live, scanned downloads');
select is(public.catalog_app(pg_temp.app('desk')) -> 'latest', 'null'::jsonb, 'no APK for a desktop project');
select ok(not (public.catalog_app(pg_temp.app('desk')) ?| array['owner_id', 'search_doc', 'icon_phash']), 'nothing about who posted it');
select is(public.catalog_app(pg_temp.app(k)), null, k || ' does not open') from unnest(array['draft', 'grown', 'empty', 'bad']) k;
select is((select count(*)::int from public.downloads where app_id in (select pg_temp.app(k) from unnest(array['draft', 'grown', 'bad']) k)), 0,
  'hidden, 18+ and flagged downloads cannot be read directly');
select throws_ok($$ insert into public.downloads (app_id, platform, kind, url) values (pg_temp.app('desk'), 'web', 'web', 'https://example.org') $$,
  '42501', null, 'nobody writes downloads directly');
reset role;

-- A project without an Android version is liked like any other.
set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('pf-fan')::uuid)::text, true);
select lives_ok($$ insert into public.likes (user_id, app_id) values (md5('pf-fan')::uuid, pg_temp.app('desk')) $$, 'a desktop project can be a favorite');
reset role;

-- What may be stored.
create function pg_temp.dl(p text, k text, u text, sha text default null) returns void language sql as $$
  insert into public.downloads (app_id, platform, kind, url, arch, format, file_sha256, file_size, status)
  values (pg_temp.app('empty'), p::public.platform, k::public.download_kind, u,
          case when sha is not null then 'x64' end, case when sha is not null then 'exe' end, sha, case when sha is not null then 5 end, 'live') $$;
select throws_ok($$ select pg_temp.dl('android', 'store', 'https://example.org') $$, '23514', null, 'APKs stay in versions');
select throws_ok($$ select pg_temp.dl('windows', 'file', 'https://example.org/a.exe') $$, '23514', null, 'a file needs its hash');
select throws_ok($$ select pg_temp.dl('ios', 'file', 'https://example.org/a.ipa', repeat('a', 64)) $$, '23514', null, 'no iOS files');
select throws_ok($$ select pg_temp.dl('ios', 'store', 'https://apps.apple.com.example.org/x') $$, '23514', null, 'iOS only through Apple');
select throws_ok($$ select pg_temp.dl('web', 'web', 'http://example.org') $$, '23514', null, 'https only');
select throws_ok($$ select pg_temp.dl('web', 'web', 'https://apple.com@example.org') $$, '23514', null, 'no disguised address');
select lives_ok($$ select pg_temp.dl('windows', 'file', 'https://example.org/a.exe', repeat('a', 64)) $$, 'a pinned file is fine');
select throws_ok($$ select pg_temp.dl('windows', 'file', 'https://example.org/b.exe', repeat('b', 64)) $$, '23505', null, 'one live download per system, processor and type');
select throws_ok($$ insert into public.versions (app_id, version_code, apk_url, file_sha256, cert_sha256)
  values (pg_temp.app('desk'), 1, 'https://example.org/x.apk', repeat('c', 64), repeat('d', 64)) $$, 'P0001', 'app_has_no_package', 'no APK without a package');
select throws_ok($$ update public.apps set cert_sha256 = null where id = pg_temp.app('droid') $$, '23514', null, 'package and certificate go together');
select is((select count(*)::int from public.apps where tv_ready is false and tags[1] <> 'mobile'), 0, 'only phone apps are marked as not for TV');
select * from finish();
rollback;
