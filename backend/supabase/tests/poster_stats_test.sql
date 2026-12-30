-- Statistics for posters (migration 20261224008000).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();
insert into auth.users (id) select md5('ps-' || g)::uuid from generate_series(1, 2) g;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, owner_id)
values (md5('ps-a')::uuid, 'org.stats.a', repeat('e', 64), 'Stats A', 'Dev', 'apk_url', 'live', md5('ps-1')::uuid),
       (md5('ps-new')::uuid, 'org.stats.fresh', repeat('e', 64), 'Stats New', 'Dev', 'apk_url', 'live', md5('ps-1')::uuid),
       (md5('ps-d')::uuid, 'org.stats.draft', repeat('e', 64), 'Stats Draft', 'Dev', 'apk_url', 'draft', md5('ps-1')::uuid),
       (md5('ps-b')::uuid, 'org.stats.b', repeat('e', 64), 'Stats B', 'Dev', 'apk_url', 'live', md5('ps-2')::uuid),
       (md5('ps-u')::uuid, 'org.stats.unclaimed', repeat('e', 64), 'Stats Unclaimed', 'Dev', 'apk_url', 'live', null);
update public.apps set listed_at = now() - interval '100 days' where id in (md5('ps-a')::uuid, md5('ps-b')::uuid);
update public.apps set listed_at = now() - interval '3 days' where id = md5('ps-new')::uuid;
insert into public.versions (id, app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size, cert_sha256, status)
select md5('ps-v' || g)::uuid, md5('ps-a')::uuid, g, g::text, 21, 'https://example.com/' || g || '.apk', md5('x' || g) || md5('y' || g), 1000, repeat('e', 64), 'live'
from generate_series(1, 2) g;
-- App A: d1 installed v1 long ago, v2 today; d2 in the 30 days before; d3 installed v2 three times today; d4 yesterday.
insert into public.installs (device_id, app_id, version_id, created_at) values
  (md5('d1')::uuid, md5('ps-a')::uuid, md5('ps-v1')::uuid, now() - interval '80 days'), (md5('d1')::uuid, md5('ps-a')::uuid, md5('ps-v2')::uuid, now()),
  (md5('d2')::uuid, md5('ps-a')::uuid, md5('ps-v1')::uuid, now() - interval '40 days'),
  (md5('d3')::uuid, md5('ps-a')::uuid, md5('ps-v2')::uuid, now()), (md5('d3')::uuid, md5('ps-a')::uuid, md5('ps-v2')::uuid, now()), (md5('d3')::uuid, md5('ps-a')::uuid, md5('ps-v2')::uuid, now()),
  (md5('d4')::uuid, md5('ps-a')::uuid, md5('ps-v2')::uuid, now() - interval '1 day'),
  (md5('d1')::uuid, md5('ps-b')::uuid, null, now());

create function pg_temp.from_ip(ip text, ua text default 'Browser') returns void language sql as
  $$ select set_config('request.headers', json_build_object('x-forwarded-for', ip, 'user-agent', ua)::text, true) $$;
create function pg_temp.event(app text, kind text, visitor text default null) returns void language sql as
  $$ select public.record_app_event(md5(app)::uuid, kind, md5(visitor)::uuid) $$;
grant execute on all functions in schema pg_temp to anon, authenticated;

-- Recording, signed out.
set local role anon;
select lives_ok($$ select pg_temp.event('ps-a', 'view', 'tv1'), pg_temp.event('ps-a', 'view', 'tv1'), pg_temp.event('ps-a', 'view', 'tv2') $$, 'no account needed to be counted');
select lives_ok($$ select pg_temp.event('ps-a', 'open', 'tv1') from generate_series(1, 30) $$, 'opens');
select lives_ok($$ select pg_temp.event('ps-a', 'open', 'tv2') $$, 'an open from another TV');
select lives_ok($$ select pg_temp.event('ps-d', 'view', 'tv1'), pg_temp.event('ps-a', 'other', 'tv1'), pg_temp.event('ps-a', 'view') $$,
  'a draft, an unknown kind and a visitor nobody can tell apart are ignored');
select lives_ok($$ select pg_temp.event('ps-a', k, 'tv1') from unnest(array['ask', 'ask', 'ask_rate', 'ask_later']) k $$, 'the question for a rating (decision 0024)');
select pg_temp.from_ip('203.0.113.1'), pg_temp.event('ps-a', 'view');
select pg_temp.event('ps-a', 'view');
select pg_temp.from_ip('203.0.113.1', 'Other'), pg_temp.event('ps-a', 'view');
select throws_ok($$ select * from private.app_events $$, '42501', null, 'the records can''t be read');
select throws_ok($$ select * from public.my_app_stats(30) $$, '42501', null, 'the numbers need an account');
reset role;
select is((select count(*) from private.app_events where kind = 'view' and surface = 'web'), 2::bigint, 'on the web, one per browser and network');
select results_eq($$ select kind, n from private.app_events where app_id = md5('ps-a')::uuid and kind like 'ask%' order by 1 $$,
  $$ values ('ask', 1), ('ask_later', 1), ('ask_rate', 1) $$, 'the question counts once a day');
select is((select count(*) from private.app_events e, private.event_guard g
  where e::text like '%203.0.113%' or g::text like '%203.0.113%'), 0::bigint, 'no address is stored');

-- The guard.
set local role anon;
select pg_temp.from_ip('203.0.113.9');
select count(pg_temp.event('ps-new', 'view', 'fake' || g)) from generate_series(1, 80) g;
select lives_ok($$ insert into public.installs (device_id, app_id) select gen_random_uuid(), md5('ps-u')::uuid from generate_series(1, 80) $$, 'a flood of installs is no error');
reset role;
select is((select count(*) from private.app_events where app_id = md5('ps-new')::uuid), 50::bigint, 'one network adds at most 50 devices a day');
select is((select count(*) from public.installs where app_id = md5('ps-u')::uuid), 50::bigint, 'and at most 50 installs');
select set_config('request.headers', '', true);

-- Reading.
set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('ps-1')::uuid)::text, true);
select results_eq($$ select name from public.my_app_stats(30) $$, $$ values ('Stats A'::text), ('Stats New') $$,
  'only my own live apps: no drafts, nobody else''s, no unclaimed ones');
select results_eq($$ select devices, new_devices, prev_devices from public.my_app_stats(30) where name = 'Stats A' $$,
  $$ values (4::bigint, 2::bigint, 1::bigint) $$, 'a device counts once, on its first install');
select results_eq($$ select installs, new_installs, prev_installs from public.my_app_stats(30) where name = 'Stats A' $$,
  $$ values (5::bigint, 3::bigint, 1::bigint) $$, 'an install counts once per version and device; an update is one more');
select results_eq($$ select views, opens from public.my_app_stats(30) where name = 'Stats A' $$,
  $$ values (4::bigint, 21::bigint) $$, 'views once per device and day; opens add up, at most 20 per device');
select results_eq($$ select prev_devices, prev_installs from public.my_app_stats(30) where name = 'Stats New' $$, $$ values (null::bigint, null::bigint) $$, 'no comparison for a new app');
select results_eq($$ select jsonb_array_length(daily), daily -> -1, (daily -> -2 ->> 'devices')::int, (daily -> 0 ->> 'devices')::int
  from public.my_app_stats(30) where name = 'Stats A' $$,
  $$ values (30, jsonb_build_object('day', (now() at time zone 'utc')::date, 'devices', 1, 'installs', 2, 'views', 4, 'opens', 21), 1, 0) $$, 'every UTC day is there, the last one is today');
select results_eq($$ select jsonb_array_length((select daily from public.my_app_stats(1) limit 1)), jsonb_array_length((select daily from public.my_app_stats(9999) limit 1)) $$,
  $$ values (7, 90) $$, 'the period stays between 7 and 90 days');
select is_empty($$ select * from public.installs $$, 'the install records themselves stay closed');
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('ps-2')::uuid)::text, true);
select results_eq($$ select name, new_devices from public.my_app_stats(30) $$, $$ values ('Stats B'::text, 1::bigint) $$, 'another poster sees only theirs');
reset role;

-- The night: totals stay, everything that could tell devices apart goes.
update private.app_events set day = day - 1 where app_id = md5('ps-a')::uuid;
insert into private.app_events (app_id, day, kind, visitor, surface) values (md5('ps-a')::uuid, (now() at time zone 'utc')::date - 91, 'view', gen_random_uuid(), 'tv');
update private.event_salts set day = day - 1;
update private.event_guard set day = day - 1;
select lives_ok($$ select private.roll_up_app_events() $$, 'the nightly job runs');
select results_eq($$ select devices, n from private.app_event_totals where app_id = md5('ps-a')::uuid and kind = 'open' $$, $$ values (2, 21) $$, 'finished days are kept as totals');
select is((select count(*) from private.event_salts) + (select count(*) from private.event_guard)
  + (select count(*) from private.app_events where day < (now() at time zone 'utc')::date - 90), 0::bigint, 'salts, the guard and old rows are gone');
select * from finish();
rollback;
