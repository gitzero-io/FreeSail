-- Message in a Bottle and the Lighthouse (migration 20261231003000, decision 0033).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

-- Only this test's apps, whatever the local database holds.
update public.apps set status = 'removed' where status = 'live';
delete from private.miles;
insert into auth.users (id) select md5('na-' || g)::uuid from generate_series(1, 12) g;
insert into auth.identities (provider_id, user_id, identity_data, provider)
select 'na-' || g, md5('na-' || g)::uuid, jsonb_build_object('sub', 'na-' || g, 'user_name', 'na-maker-' || g), 'github' from generate_series(1, 2) g;

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, owner_id)
select md5('na-app-' || k)::uuid, 'org.nautical.' || k, repeat('c', 64), k, 'Dev', 'apk_url', 'live', md5('na-' || o)::uuid
from (values ('mine', 1), ('second', 1), ('plain', 2), ('loved', 2), ('quiet', 2)) v(k, o);
insert into public.versions (id, app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status, scan_checked_at)
select md5('na-v-' || a.name)::uuid, a.id, 1, '1', 'https://example.org/a.apk', md5(a.name) || md5(a.name), a.cert_sha256, 'live',
  case a.name when 'quiet' then 'unknown' else 'clean' end::public.scan_status, '2026-12-30 12:00+00' from public.apps a where a.package_name like 'org.nautical.%';
delete from private.developer_claims where app_id in (select id from public.apps where package_name like 'org.nautical.%');
insert into private.developer_claims (app_id, user_id, cert_sha256, method, origin, state, proved_at, decided_at)
select md5('na-app-' || k)::uuid, md5('na-1')::uuid, repeat('c', 64), 'repo_file', 'na/' || k, 'confirmed', now(), now() from unnest(array['mine', 'second']) k;

-- ---- Message in a Bottle
set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('na-1')::uuid)::text, true);
select throws_ok($$ select public.send_bottle(md5('na-app-mine')::uuid, '  too   shor ') $$, 'P0001', 'bottle_length', 'spaces don''t make a note long enough');
select throws_ok($$ select public.send_bottle(md5('na-app-mine')::uuid, repeat('a', 201)) $$, 'P0001', 'bottle_length', 'at most 200 characters');
select throws_ok(format('select public.send_bottle(md5(''na-app-mine'')::uuid, %L)', t), 'P0001', 'bottle_link', 'no addresses: ' || t)
from unnest(array['See https://example.org/x for more', 'Get it on www.example now', 'More on Example.COM today', 'Follow me @example please']) t;
select throws_ok($$ select public.send_bottle(md5('na-app-plain')::uuid, 'Hello from somebody else') $$, 'P0001', 'not_developer', 'not for someone else''s app');
select lives_ok($$ select public.send_bottle(md5('na-app-mine')::uuid, E'Version 2.0 is out.\nThanks for   sailing along!') $$, 'a Verified Developer can send one; 2.0 is not an address');
select throws_ok($$ select public.send_bottle(md5('na-app-mine')::uuid, 'And another one right after') $$, 'P0001', 'bottle_too_soon', 'one in 30 days');
select lives_ok($$ select public.send_bottle(md5('na-app-second')::uuid, 'Each app has its own bottle') $$, 'each app has its own');
select results_eq($$ select name, body, removed, next_at > now() + interval '29 days' from public.my_bottles() order by name $$,
  $$ values ('mine', 'Version 2.0 is out. Thanks for sailing along!', false, true), ('second', 'Each app has its own bottle', false, true) $$, 'the developer sees what was sent and when the next can go');
select throws_ok($$ select * from private.bottles $$, '42501', null, 'the table itself is closed');
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('na-2')::uuid)::text, true);
select throws_ok($$ select public.send_bottle(md5('na-app-plain')::uuid, 'My own app but no badge yet') $$, 'P0001', 'not_developer', 'an app without the badge can''t');
select is_empty($$ select * from public.my_bottles() $$, 'and isn''t offered it');
reset role;
create temp table mine_id as select id from private.bottles where app_id = md5('na-app-mine')::uuid;
grant select on mine_id to anon, authenticated;
set local role authenticated;
select throws_ok($$ select public.remove_bottle((select id from mine_id)) $$, null, null, 'nobody else can take it back');

set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select results_eq($$ select package_name, body from public.bottles() order by 1 $$,
  $$ values ('org.nautical.mine', 'Version 2.0 is out. Thanks for sailing along!'), ('org.nautical.second', 'Each app has its own bottle') $$, 'every TV can read them');
select throws_ok($$ select public.send_bottle(md5('na-app-mine')::uuid, 'Hello from nobody at all') $$, '42501', null, 'without an account there''s no sending');
reset role;
update private.developer_claims set state = 'refused' where app_id = md5('na-app-second')::uuid;
select results_eq($$ select package_name from public.bottles() $$, array['org.nautical.mine'], 'without the badge the note is gone too');
set local role authenticated;
select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('na-1')::uuid)::text, true);
select lives_ok($$ select public.remove_bottle((select id from mine_id)) $$, 'its writer can take it back');
select is_empty($$ select * from public.bottles() $$, 'then nobody gets it');
select throws_ok($$ select public.send_bottle(md5('na-app-mine')::uuid, 'A new one instead of the old') $$, 'P0001', 'bottle_too_soon', 'and the 30 days still count');
reset role;
update private.bottles set sent_at = now() - interval '31 days';
set local role authenticated;
select lives_ok($$ select public.send_bottle(md5('na-app-mine')::uuid, 'A month later there is news') $$, 'after 30 days the next one goes');
reset role;

-- ---- the Lighthouse
set local role anon;
select is(public.lighthouse() - 'computer_clean' - 'computer_objected', '{"android_clean": 4, "android_objected": 1, "last_checked": "2026-12-30T12:00:00+00:00"}'::jsonb, 'the newest file of every live app is counted');
reset role;

select * from finish();
rollback;
