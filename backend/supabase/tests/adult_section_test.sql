-- The 18+ section (migration 20261227001000).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

insert into auth.users (id) values (md5('as-user')::uuid);
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult)
select md5('as-' || k)::uuid, 'org.adultsection.' || k, repeat('e', 64), 'As ' || k, 'Dev', 'apk_url',
       s::public.listing_status, adult
from (values ('open', 'live', false), ('grown', 'live', true), ('draft', 'draft', true), ('review', 'review', true),
             ('removed', 'removed', true), ('nofile', 'live', true)) v(k, s, adult);
insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status)
select md5('as-' || k)::uuid, 7, '1.7', 'https://example.org/' || k || '.apk', md5(k) || md5(k), repeat('e', 64), 'live', 'clean'
from unnest(array['open', 'grown', 'draft', 'review', 'removed']) k;
create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('as-' || k)::uuid $$;
grant execute on all functions in schema pg_temp to anon, authenticated;

set local role anon;
select results_eq($$ select name from public.adult_apps() where package_name like 'org.adultsection.%' $$, array['As grown'],
  'the list has live 18+ apps with a file, and nothing else');
select is((select (latest ->> 'version_code')::int from public.adult_apps() where id = pg_temp.app('grown')), 7, 'with the version, for updates');
select is(public.adult_app(pg_temp.app('grown')) ->> 'name', 'As grown', 'an 18+ app opens');
select is(public.adult_app(pg_temp.app('grown')) ->> 'is_adult', 'true', 'marked as 18+');
select is(public.adult_app(pg_temp.app('grown')) -> 'latest' ->> 'apk_url', 'https://example.org/grown.apk', 'with its file');
select ok(not (public.adult_app(pg_temp.app('grown')) ?| array['owner_id', 'search_doc', 'icon_phash']), 'and nothing about who posted it');
select is(public.adult_app(pg_temp.app('open')), null, 'a normal app does not open here');
select is(public.adult_app(pg_temp.app('draft')), null, 'nor a draft');
select is(public.adult_app(pg_temp.app('review')), null, 'nor one in review');
select is(public.adult_app(pg_temp.app('removed')), null, 'nor a removed one');

-- Everywhere else stays as it was.
select is((select count(*)::int from public.apps where id = pg_temp.app('grown')), 0, 'the apps table still hides it');
select is((select count(*)::int from public.versions where app_id = pg_temp.app('grown')), 0, 'and its files');
select ok(not public.is_public_app(pg_temp.app('grown')), 'it is not a public app');
select is((select count(*)::int from public.leaderboard('all', 100, 0) where app_id = pg_temp.app('grown')), 0, 'nor in the charts');
select is((select count(*)::int from public.search_apps('As grown') where id = pg_temp.app('grown')), 0, 'nor in search');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('as-user')::uuid)::text, true);
select throws_ok($$ insert into public.likes (user_id, app_id) values (md5('as-user')::uuid, pg_temp.app('grown')) $$, null, null, 'it cannot be liked');
select lives_ok($$ select public.report_app(pg_temp.app('grown'), 'illegal_content') $$, 'but it can be reported');
select throws_ok($$ select public.report_app(pg_temp.app('draft'), 'other') $$, 'P0001', 'app_not_found', 'a draft cannot');
reset role;
select * from finish();
rollback;
