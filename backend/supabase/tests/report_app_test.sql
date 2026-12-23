-- Reporting an app (migration 20261224004000).
begin;
create extension if not exists pgtap with schema extensions;
select no_plan();

insert into auth.users (id) select md5('ra-' || g)::uuid from generate_series(1, 3) g;
update public.users set role = 'moderator' where id = md5('ra-3')::uuid;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status)
select md5('ra-app-' || g)::uuid, 'org.reported.a' || g, repeat('d', 64), 'Reported ' || g, 'Dev', 'apk_url',
       (case when g = 0 then 'draft' else 'live' end)::public.listing_status from generate_series(0, 21) g;
create function pg_temp.act(n int) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('ra-' || n)::uuid)::text, true) $$;
create function pg_temp.app(n int) returns uuid language sql immutable as $$ select md5('ra-app-' || n)::uuid $$;
grant execute on all functions in schema pg_temp to authenticated;

set local role authenticated;
select pg_temp.act(1);
select lives_ok($$ select public.report_app(pg_temp.app(1), 'malware') $$, 'an app can be reported');
select lives_ok($$ select public.report_app(pg_temp.app(1), 'not_working') $$, 'again, with another reason');
select results_eq($$ select reason::text from public.reports where kind = 'abuse' $$, array['not_working'], 'which replaces the first');
select throws_ok($$ select public.report_app(pg_temp.app(0), 'malware') $$, 'P0001', 'app_not_found', 'only public apps');
select throws_ok($$ select public.report_app(pg_temp.app(1), null) $$, 'P0001', 'app_not_found', 'a reason is needed');
select throws_ok($$ select * from public.reported_apps() $$, 'P0001', null, 'the list is for moderators');
select public.report_app(pg_temp.app(g), 'other') from generate_series(2, 20) g;
select throws_ok($$ select public.report_app(pg_temp.app(21), 'other') $$, 'P0001', 'report_rate_limited', '20 apps a day');
select pg_temp.act(2);
select public.report_app(pg_temp.app(1), 'impersonation');
select is((select count(*)::int from public.reports where kind = 'abuse'), 1, 'nobody sees someone else''s report');
select is((select count(*)::int from public.recent_reports(pg_temp.app(1))), 0, 'nor are they shown on the app');
select pg_temp.act(3);
select results_eq($$ select app_name, reports, reasons from public.reported_apps() where app_id = pg_temp.app(1) $$,
  $$ values ('Reported 1', 2::bigint, '{"not_working": 1, "impersonation": 1}'::jsonb) $$, 'a moderator sees how many, and why');
reset role;
select is((select status::text from public.apps where id = pg_temp.app(1)), 'live', 'a report takes nothing down by itself');
set local role anon;
select throws_ok($$ select public.report_app(pg_temp.app(1), 'other') $$, '42501', null, 'not without an account');
reset role;
select * from finish();
rollback;
