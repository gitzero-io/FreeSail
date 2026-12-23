-- Statistics for posters (migration 20261224008000).
begin;
create extension if not exists pgtap with schema extensions;
select no_plan();
insert into auth.users (id) select md5('ps-' || g)::uuid from generate_series(1, 2) g;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, owner_id, listed_at)
values (md5('ps-a')::uuid, 'org.stats.a', repeat('e', 64), 'Stats A', 'Dev', 'apk_url', 'live', md5('ps-1')::uuid, now() - interval '100 days'),
       (md5('ps-new')::uuid, 'org.stats.fresh', repeat('e', 64), 'Stats New', 'Dev', 'apk_url', 'live', md5('ps-1')::uuid, now() - interval '3 days'),
       (md5('ps-d')::uuid, 'org.stats.draft', repeat('e', 64), 'Stats Draft', 'Dev', 'apk_url', 'draft', md5('ps-1')::uuid, null),
       (md5('ps-b')::uuid, 'org.stats.b', repeat('e', 64), 'Stats B', 'Dev', 'apk_url', 'live', md5('ps-2')::uuid, now() - interval '100 days'),
       (md5('ps-u')::uuid, 'org.stats.unclaimed', repeat('e', 64), 'Stats Unclaimed', 'Dev', 'apk_url', 'live', null, now());
update public.apps set listed_at = now() - interval '100 days' where id = md5('ps-a')::uuid;
update public.apps set listed_at = now() - interval '3 days' where id = md5('ps-new')::uuid;
-- App A: d1 installed long ago and updated today; d2 in the previous 30 days; d3 twice today; d4 yesterday.
insert into public.installs (device_id, app_id, created_at) values
  (md5('d1')::uuid, md5('ps-a')::uuid, now() - interval '80 days'), (md5('d1')::uuid, md5('ps-a')::uuid, now()),
  (md5('d2')::uuid, md5('ps-a')::uuid, now() - interval '40 days'),
  (md5('d3')::uuid, md5('ps-a')::uuid, now()), (md5('d3')::uuid, md5('ps-a')::uuid, now()),
  (md5('d4')::uuid, md5('ps-a')::uuid, now() - interval '1 day'),
  (md5('d1')::uuid, md5('ps-b')::uuid, now());

set local role anon;
select throws_ok($$ select * from public.my_app_stats(30) $$, '42501', null, 'signing in is needed');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('ps-1')::uuid)::text, true);
select results_eq($$ select name from public.my_app_stats(30) $$, $$ values ('Stats A'::text), ('Stats New') $$,
  'only my own live apps: no drafts, nobody else''s, no unclaimed ones');
select results_eq($$ select devices, new_devices, prev_devices, updates from public.my_app_stats(30) where name = 'Stats A' $$,
  $$ values (4::bigint, 2::bigint, 1::bigint, 2::bigint) $$, 'a device counts once, on its first install; updates are separate');
select is((select prev_devices from public.my_app_stats(30) where name = 'Stats New'), null, 'no comparison for a new app');
select results_eq($$ select jsonb_array_length(daily), (daily -> -1 ->> 'devices')::int, (daily -> -2 ->> 'devices')::int, (daily -> 0 ->> 'devices')::int
  from public.my_app_stats(30) where name = 'Stats A' $$, $$ values (30, 1, 1, 0) $$, 'every day is there, the last one is today');
select is((select daily -> -1 ->> 'day' from public.my_app_stats(30) limit 1), ((now() at time zone 'utc')::date)::text, 'days are UTC');
select results_eq($$ select jsonb_array_length((select daily from public.my_app_stats(1) limit 1)), jsonb_array_length((select daily from public.my_app_stats(9999) limit 1)) $$,
  $$ values (7, 90) $$, 'the period stays between 7 and 90 days');
select is_empty($$ select * from public.installs $$, 'the install records themselves stay closed');
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('ps-2')::uuid)::text, true);
select results_eq($$ select name, new_devices from public.my_app_stats(30) $$, $$ values ('Stats B'::text, 1::bigint) $$, 'another poster sees only theirs');
reset role;
select * from finish();
rollback;
