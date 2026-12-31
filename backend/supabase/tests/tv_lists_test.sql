-- Apps for phones only stay out of a TV's lists (migration 20261230001000).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, tv_ready, like_count, rating_sum, rating_count)
select md5('tl-' || k)::uuid, 'org.tl.' || k, repeat('d', 64), 'Ztl ' || k, 'Dev', 'github', 'live', adult, ready, 100000, 50, 10
from (values ('telly', false, true), ('unknown', false, null), ('phone', false, false), ('grownphone', true, false), ('growntelly', true, true)) v(k, adult, ready);
insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status)
select a.id, 1, '1', 'https://example.org/' || a.id || '.apk', md5(a.name) || md5('tl'), repeat('d', 64), 'live', 'clean' from public.apps a where a.name like 'Ztl %';
select public.allocate_short_code('app', md5('tl-phone')::uuid);
insert into private.downloader_codes (code, app_id) values ('9871234', md5('tl-phone')::uuid);
delete from private.crew_picks;
insert into private.crew_picks (app_id, position) select md5('tl-' || k)::uuid, n from unnest(array['telly', 'unknown', 'phone', 'grownphone', 'growntelly']) with ordinality x (k, n);
create temp table c as select short_code::text as code from public.apps where id = md5('tl-phone')::uuid;
grant select on c to anon;

set local role anon;
select results_eq($$ select name from public.search_apps('Ztl', p_sort => 'name') $$, array['Ztl telly', 'Ztl unknown'], 'search on a TV');
select results_eq($$ select name from public.search_apps(null, p_limit => 60) where name like 'Ztl %' order by 1 $$, array['Ztl telly', 'Ztl unknown'], 'and the Apps page');
select results_eq($$ select name from public.search_apps('Ztl', p_sort => 'name', p_only => '{every}') $$, array['Ztl phone', 'Ztl telly', 'Ztl unknown'], 'the website gets everything');
select is((select count(*)::int from public.search_apps('Ztl', p_only => '{tv,every}')), 1, 'other filters still count');
select results_eq($$ select name from public.search_apps((select code from c)) $$, array['Ztl phone'], 'its FreeSail code finds it');
select results_eq($$ select name from public.search_apps('9871234') $$, array['Ztl phone'], 'and its Downloader code');
select is((select count(*)::int from public.lookup_codes((select code from c))), 1, 'Enter code opens it');
select results_eq($$ select name from public.leaderboard('all', 100) where name like 'Ztl %' order by 1 $$, array['Ztl telly', 'Ztl unknown'], 'the charts');
select results_eq($$ select name from public.leaderboard('all', 100, p_every => true) where name like 'Ztl %' order by 1 $$, array['Ztl phone', 'Ztl telly', 'Ztl unknown'], 'all of them');
select results_eq($$ select name from public.community_picks(50) where name like 'Ztl %' order by 1 $$, array['Ztl telly', 'Ztl unknown'], 'the picks');
select results_eq($$ select name from public.community_picks(50, true) where name like 'Ztl %' order by 1 $$, array['Ztl phone', 'Ztl telly', 'Ztl unknown'], 'all of them');
select results_eq($$ select name from public.adult_apps() where name like 'Ztl %' $$, array['Ztl growntelly'], 'the 18+ section');
select is((select count(*)::int from public.apps where name like 'Ztl phone'), 1, 'an installed one keeps its updates');

select * from finish();
rollback;
