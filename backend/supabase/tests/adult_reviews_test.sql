-- Ratings and reviews for 18+ apps (20261229003000, decision 0014).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
select plan(20);
create function pg_temp.app(k text) returns uuid language sql as $$ select md5('ar-' || k)::uuid $$;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult)
select pg_temp.app(k), 'org.adultreviews.' || k, repeat('e', 64), 'Ar ' || k, 'Dev', 'apk_url', s::public.listing_status, adult
from (values ('open', 'live', false), ('grown', 'live', true), ('draft', 'draft', true), ('review', 'review', true), ('removed', 'removed', true), ('plaindraft', 'draft', false)) v(k, s, adult);
insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status)
values (pg_temp.app('grown'), 7, '1.7', 'https://example.org/ar-grown.apk', md5('ar') || md5('ar'), repeat('e', 64), 'live', 'clean');
insert into auth.users (id, aud, role, email) select md5('ar-' || u)::uuid, 'authenticated', 'authenticated', u || '@adultreviews.test' from unnest(array['ann', 'ben']) u;
grant execute on all functions in schema pg_temp to anon, authenticated;

set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('ar-ann')::uuid)::text, true);
select is((select stars from public.rate_app(pg_temp.app('grown'), 4)), 4, 'an 18+ app can be rated');
select is((select stars from public.rate_app(pg_temp.app('open'), 5)), 5, 'a normal app still can');
select throws_ok(format('select public.rate_app(%L, 4)', pg_temp.app(k)), 'P0001', 'review_app_gone', k || ': cannot be rated')
from unnest(array['draft', 'review', 'removed', 'plaindraft']) k;
select lives_ok($$ select * from public.start_review_pairing(pg_temp.app('grown')) $$, 'words can be written for it');
select throws_ok($$ select * from public.start_review_pairing(pg_temp.app('draft')) $$, 'P0001', 'review_app_gone', 'not for a draft');
select throws_ok($$ insert into public.likes (user_id, app_id) values (md5('ar-ann')::uuid, pg_temp.app('grown')) $$, null, null, 'it still cannot be liked');
reset role;
select is((select note from public.save_review(md5('ar-ann')::uuid, pg_temp.app('grown'), 4, 'Plays well.', 'Ann')), 'Plays well.', 'the words are saved');

set local role anon;
select is((select body from public.app_reviews(pg_temp.app('grown'))), 'Plays well.', 'anyone can read them');
select results_eq($$ select stars, ratings from public.review_breakdown(pg_temp.app('grown')) $$, $$ values (4, 1) $$, 'and how the stars split');
select is((public.catalog_app(pg_temp.app('grown'), true) ->> 'rating_avg')::numeric, 4::numeric, 'the average is on its page');
select is(public.catalog_app(pg_temp.app('grown')), null, 'which still opens only when 18+ is asked for');
select ok(not public.is_public_app(pg_temp.app('grown')), 'it is still not a public app');
select is((select count(*)::int from public.leaderboard('all', 100, 0) where app_id = pg_temp.app('grown')), 0, 'nor in the charts');
select throws_ok($$ select private.takes_reviews(pg_temp.app('grown')) $$, '42501', null, 'clients cannot call the new check');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('ar-ben')::uuid)::text, true);
select lives_ok($$ select public.report_review((select id from public.app_reviews(pg_temp.app('grown'))), 'spam') $$, 'its reviews can be reported');
reset role;

update public.apps set status = 'removed' where id = pg_temp.app('grown');
select is((select count(*)::int from public.app_reviews(pg_temp.app('grown'))), 0, 'a removed app shows no reviews');
select is((select count(*)::int from public.review_breakdown(pg_temp.app('grown'))), 0, 'and no stars');
select * from finish();
rollback;
