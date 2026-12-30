-- 18+ apps in the normal lists (migration 20261228003000, decision 0020).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, tags)
select md5('ac-' || k)::uuid, 'org.adultcatalog.' || k, repeat('e', 64), 'Zzac ' || k, 'Dev', 'apk_url', s::public.listing_status, adult, array['video', 'kids']
from (values ('open', 'live', false), ('grown', 'live', true), ('draft', 'draft', true), ('removed', 'removed', true), ('plaindraft', 'draft', false)) v(k, s, adult);
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult)
select md5('ac-desk')::uuid, null, null, 'Zzac desk', 'Dev', 'apk_url', 'live', true;
insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status)
select md5('ac-' || k)::uuid, 7, '1.7', 'https://example.org/' || k || '.apk', md5(k) || md5(k), repeat('e', 64), 'live', 'clean'
from unnest(array['open', 'grown', 'draft', 'removed', 'plaindraft']) k;
create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('ac-' || k)::uuid $$;
grant execute on all functions in schema pg_temp to anon, authenticated;

set local role anon;
-- As older TVs and pages ask: no 18+ apps.
select results_eq($$ select name from public.search_apps('Zzac') where name like 'Zzac %' $$, array['Zzac open'], 'search without p_adult has no 18+ apps');
select results_eq($$ select name from public.search_apps(p_query => 'Zzac', p_adult => null) where name like 'Zzac %' $$, array['Zzac open'], 'nor with null');
select results_eq($$ select name from public.catalog_apps() where name like 'Zzac %' $$, array['Zzac open'], 'nor has the website list');
select is(public.catalog_app(pg_temp.app('grown')), null, 'and the app does not open');
-- Asked for.
select results_eq($$ select name, is_adult from public.search_apps(p_query => 'Zzac', p_adult => true) where name like 'Zzac %' order by 1 $$,
  $$ values ('Zzac grown', true), ('Zzac open', false) $$, 'search with p_adult has live 18+ Android apps, marked, and no drafts, removed or desktop ones');
select is((select latest_version_code from public.search_apps(p_query => 'Zzac grown', p_adult => true) where id = pg_temp.app('grown')), 7::bigint, 'with the version');
select results_eq($$ select name from public.search_apps(p_category => 'video', p_sort => 'new', p_limit => 60, p_adult => true) where name like 'Zzac %' order by 1 $$,
  array['Zzac grown'], 'browsing has it too (tagged video and kids: Kids is only for the other app)');
select results_eq($$ select name from public.search_apps(p_category => 'kids', p_limit => 60, p_adult => true) where name like 'Zzac %' $$, array['Zzac open'], 'but never under Kids');
select results_eq($$ select name, is_adult from public.catalog_apps(p_adult => true) where name like 'Zzac %' $$,
  $$ values ('Zzac grown', true), ('Zzac open', false) $$, 'the website list has it, marked');
select is(public.catalog_app(pg_temp.app('grown'), true) ->> 'is_adult', 'true', 'and it opens');
select is((select category from public.adult_apps() where name = 'Zzac grown'), 'players', 'the 18+ list has the category');
select is(public.adult_app(pg_temp.app('grown')) ->> 'category', 'players', 'and so has its page');
select is(public.catalog_app(pg_temp.app(k), true), null, k || ' does not open') from unnest(array['draft', 'removed', 'plaindraft']) k;
select ok(not (public.catalog_app(pg_temp.app('grown'), true) ?| array['owner_id', 'search_doc', 'icon_phash']), 'nothing about who posted it');
-- Everything else still hides them.
select is((select count(*)::int from public.apps where id = pg_temp.app('grown')), 0, 'the apps table hides it');
select is((select count(*)::int from public.leaderboard('all', 100, 0) where app_id = pg_temp.app('grown')), 0, 'and the charts');
reset role;
-- Drafts stay out for their owner and for moderators as well: the function now skips the policies.
set local role authenticated;
select is((select count(*)::int from public.search_apps(p_query => 'Zzac plaindraft', p_adult => true) where id = pg_temp.app('plaindraft')), 0, 'no drafts when signed in');
reset role;
select * from finish();
rollback;
