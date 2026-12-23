-- Names on reviews and the split over the stars (migration 20261224005000).
begin;
create extension if not exists pgtap with schema extensions;
select no_plan();
insert into auth.users (id) select md5('rn-' || g)::uuid from generate_series(1, 3) g;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status)
values (md5('rn-app')::uuid, 'org.names.app', repeat('e', 64), 'Names App', 'Dev', 'apk_url', 'live'),
       (md5('rn-draft')::uuid, 'org.names.draft', repeat('e', 64), 'Names Draft', 'Dev', 'apk_url', 'draft');

set local role service_role;
select lives_ok($$ select * from public.save_review(md5('rn-1')::uuid, md5('rn-app')::uuid, 5, 'Good', ' Sam ') $$, 'a review can carry a name');
select lives_ok($$ select * from public.save_review(md5('rn-2')::uuid, md5('rn-app')::uuid, 5, null) $$, 'or none, as the live function sends it');
select lives_ok($$ select * from public.save_review(md5('rn-3')::uuid, md5('rn-app')::uuid, 2, null) $$, 'a third');
select throws_ok($$ select * from public.save_review(md5('rn-1')::uuid, md5('rn-app')::uuid, 5, 'Good', repeat('x', 31)) $$, 'P0001', 'review_name_too_long', 'at most 30 characters');
reset role;

set local role anon;
select results_eq($$ select author, body from public.app_reviews(md5('rn-app')::uuid) $$, $$ values ('Sam'::text, 'Good'::text) $$, 'everyone sees it, trimmed');
select results_eq($$ select * from public.review_breakdown(md5('rn-app')::uuid) $$, $$ values (5, 2), (2, 1) $$, 'the split over the stars');
select is_empty($$ select * from public.review_breakdown(md5('rn-draft')::uuid) $$, 'none for an app that isn''t public');
select throws_ok($$ select * from public.save_review(md5('rn-1')::uuid, md5('rn-app')::uuid, 5, 'x', 'y') $$, '42501', null, 'clients can''t write names');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('rn-1')::uuid)::text, true);
select lives_ok($$ select * from public.rate_app(md5('rn-app')::uuid, 4) $$, 'new stars from the remote');
select throws_ok($$ update public.reviews set author = 'Hacker' $$, '42501', null, 'the name can''t be written around the filter');
reset role;
set local role service_role;
select results_eq($$ select * from public.review_target(md5('rn-1')::uuid, md5('rn-app')::uuid) $$,
  $$ values ('Names App'::text, 4, 'Good'::text, 'Sam'::text) $$, 'keep the text and the name, there to change on the phone');
select lives_ok($$ select * from public.save_review(md5('rn-1')::uuid, md5('rn-app')::uuid, 4, 'Good', '') $$, 'an empty name');
select is((select author from public.review_target(md5('rn-1')::uuid, md5('rn-app')::uuid)), null, 'removes it');
reset role;
select * from finish();
rollback;
