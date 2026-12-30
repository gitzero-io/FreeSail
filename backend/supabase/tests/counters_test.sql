-- pgTAP tests for counters (migration 03). Run: supabase test db
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select plan(23);

-- Six users, one live app with one live version.
insert into auth.users (id)
select ('00000000-0000-0000-0000-00000000000' || g)::uuid from generate_series(1, 6) g;

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, updated_at)
values ('11111111-1111-1111-1111-111111111111', 'org.test.counter', repeat('a', 64),
        'Counter', 'Dev', 'apk_url', 'live', '2026-01-01');

insert into public.versions (id, app_id, version_code, apk_url, file_sha256, cert_sha256, status)
values ('22222222-2222-2222-2222-222222222221', '11111111-1111-1111-1111-111111111111',
        1, 'https://example.org/v1.apk', repeat('1', 64), repeat('a', 64), 'live');

-- Pin updated_at back in the past after the version trigger touched it.
update public.apps set updated_at = '2026-01-01' where id = '11111111-1111-1111-1111-111111111111';

create function pg_temp.app() returns public.apps language sql as
  $$ select * from public.apps where id = '11111111-1111-1111-1111-111111111111' $$;

-- Reports go in as `n` users (1..6). kind = working | broken | abuse.
create function pg_temp.report(n int, k public.report_kind) returns void language sql as $$
  insert into public.reports (user_id, app_id, version_id, kind, reason)
  values (('00000000-0000-0000-0000-00000000000' || n)::uuid,
          '11111111-1111-1111-1111-111111111111',
          '22222222-2222-2222-2222-222222222221',
          k, case when k = 'abuse' then 'malware'::public.abuse_reason end)
  on conflict (user_id, app_id, version_id) where kind <> 'abuse'
  do update set kind = excluded.kind;
$$;

-- ---------------------------------------------------------------------------
-- latest_version_id
-- ---------------------------------------------------------------------------
select is((pg_temp.app()).latest_version_id, '22222222-2222-2222-2222-222222222221'::uuid,
  'a live version becomes the latest version');

-- ---------------------------------------------------------------------------
-- Likes
-- ---------------------------------------------------------------------------
insert into public.likes (user_id, app_id, created_at)
values ('00000000-0000-0000-0000-000000000001', '11111111-1111-1111-1111-111111111111', '2020-01-01');
select is((pg_temp.app()).like_count, 1, 'a like increments like_count');

select ok(
  (select created_at > now() - interval '1 minute' from public.likes
   where user_id = '00000000-0000-0000-0000-000000000001'),
  'a backdated like gets the server time instead'
);

insert into public.likes (user_id, app_id)
values ('00000000-0000-0000-0000-000000000002', '11111111-1111-1111-1111-111111111111');
select is((pg_temp.app()).like_count, 2, 'a second user''s like increments like_count');

select throws_ok(
  $$ insert into public.likes (user_id, app_id)
     values ('00000000-0000-0000-0000-000000000002', '11111111-1111-1111-1111-111111111111') $$,
  '23505', null,
  'the same user cannot like the same app twice'
);

delete from public.likes where user_id = '00000000-0000-0000-0000-000000000002';
select is((pg_temp.app()).like_count, 1, 'unliking decrements like_count');

select is((pg_temp.app()).updated_at, '2026-01-01'::timestamptz, 'likes do not change updated_at');

-- ---------------------------------------------------------------------------
-- working_pct
-- ---------------------------------------------------------------------------
select is((pg_temp.app()).working_pct, null, 'no reports, no percentage');
select pg_temp.report(1, 'working');
select is((pg_temp.app()).working_pct, 100.00::numeric, 'the first report shows');
select pg_temp.report(2, 'working');
select pg_temp.report(3, 'working');
select pg_temp.report(4, 'working');

select pg_temp.report(5, 'broken');
select is((pg_temp.app()).working_pct, 80.00::numeric, '4 working + 1 broken = 80%');

select pg_temp.report(6, 'abuse');
select is((pg_temp.app()).working_pct, 80.00::numeric, 'abuse reports do not affect working_pct');

select pg_temp.report(1, 'broken');
select is((pg_temp.app()).working_pct, 60.00::numeric, 'a new report from the same user replaces the old one');
select is(
  (select count(*) from public.reports where user_id = '00000000-0000-0000-0000-000000000001'),
  1::bigint,
  'the replaced report is not duplicated'
);

update public.reports set created_at = now() - interval '31 days'
where user_id = '00000000-0000-0000-0000-000000000002';
select is((pg_temp.app()).working_pct, 50.00::numeric, 'reports older than 30 days drop out');

select throws_ok(
  $$ insert into public.reports (user_id, app_id, version_id, kind)
     values ('00000000-0000-0000-0000-000000000003', '11111111-1111-1111-1111-111111111111',
             gen_random_uuid(), 'working') $$,
  null, null,
  'a report must point at a version of the same app'
);

select throws_ok(
  $$ update public.reports set app_id = gen_random_uuid()
     where user_id = '00000000-0000-0000-0000-000000000003' $$,
  'P0001', 'a report cannot be moved to another user, app or version',
  'a report cannot be moved to another app'
);

-- ---------------------------------------------------------------------------
-- New version resets the window
-- ---------------------------------------------------------------------------
update public.reports set created_at = now()
where user_id = '00000000-0000-0000-0000-000000000002';
select is((pg_temp.app()).working_pct, 60.00::numeric, 'back to 5 recent reports');

insert into public.versions (id, app_id, version_code, apk_url, file_sha256, cert_sha256, status)
values ('22222222-2222-2222-2222-222222222222', '11111111-1111-1111-1111-111111111111',
        2, 'https://example.org/v2.apk', repeat('2', 64), repeat('a', 64), 'review');
select is((pg_temp.app()).latest_version_id, '22222222-2222-2222-2222-222222222221'::uuid,
  'a version under review is not the latest');

update public.versions set status = 'live' where id = '22222222-2222-2222-2222-222222222222';
select is((pg_temp.app()).latest_version_id, '22222222-2222-2222-2222-222222222222'::uuid,
  'once live, the higher version becomes the latest');
select is((pg_temp.app()).working_pct, null,
  'reports on the old version do not count for the new one');

-- ---------------------------------------------------------------------------
-- Nightly job
-- ---------------------------------------------------------------------------
update public.apps set like_count = 99, working_pct = 12.34
where id = '11111111-1111-1111-1111-111111111111';
select private.nightly_counters();
select is((pg_temp.app()).like_count, 1, 'nightly job repairs a drifted like_count');
select is((pg_temp.app()).working_pct, null, 'nightly job recomputes working_pct');

select is(
  (select count(*) from cron.job where jobname = 'freesail-nightly-counters'),
  1::bigint,
  'nightly job is scheduled'
);

select * from finish();
rollback;
