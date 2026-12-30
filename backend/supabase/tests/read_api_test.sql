-- pgTAP tests for the read API (migration 05). Run: supabase test db
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select plan(24);

-- ---------------------------------------------------------------------------
-- Fixtures (as postgres)
-- ---------------------------------------------------------------------------
-- 20 users to like things.
insert into auth.users (id)
select ('00000000-0000-0000-0000-0000000001' || lpad(g::text, 2, '0'))::uuid
from generate_series(1, 20) g;

-- A, B, C live; D live but 18+; E removed; F in review.
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult)
values
  ('aaaaaaaa-0000-0000-0000-000000000000', 'org.api.a', repeat('a', 64), 'A', 'Dev', 'apk_url', 'live',    false),
  ('bbbbbbbb-0000-0000-0000-000000000000', 'org.api.b', repeat('b', 64), 'B', 'Dev', 'apk_url', 'live',    false),
  ('cccccccc-0000-0000-0000-000000000000', 'org.api.c', repeat('c', 64), 'C', 'Dev', 'apk_url', 'live',    false),
  ('dddddddd-0000-0000-0000-000000000000', 'org.api.d', repeat('d', 64), 'D', 'Dev', 'apk_url', 'live',    true),
  ('eeeeeeee-0000-0000-0000-000000000000', 'org.api.e', repeat('e', 64), 'E', 'Dev', 'apk_url', 'live',    false),
  ('ffffffff-0000-0000-0000-000000000000', 'org.api.f', repeat('f', 64), 'F', 'Dev', 'apk_url', 'review',  false);

select ok(
  (select bool_and(listed_at is not null) from public.apps where status = 'live' and package_name like 'org.api.%'),
  'live apps get listed_at automatically'
);
select is(
  (select listed_at from public.apps where package_name = 'org.api.f'), null,
  'an app in review has no listed_at'
);

-- C was listed long ago, so it can't be "rising".
update public.apps set listed_at = now() - interval '100 days' where package_name = 'org.api.c';

-- Codes: A..F get 48211..48216.
insert into public.short_codes (code, kind, ref_id)
select '4821' || g, 'app', a.id
from (select id, row_number() over (order by package_name) g
      from public.apps where package_name like 'org.api.%') a;
update public.apps a set short_code = c.code
from public.short_codes c where c.ref_id = a.id;

-- E is removed after it got its code.
update public.apps set status = 'removed' where package_name = 'org.api.e';

-- Likes. n users like an app, `ago` days ago (created_at is forced to now()
-- on insert, so backdate afterwards as postgres).
create function pg_temp.likes(app uuid, first_user int, n int, ago int) returns void language sql as $$
  insert into public.likes (user_id, app_id)
  select ('00000000-0000-0000-0000-0000000001' || lpad(g::text, 2, '0'))::uuid, app
  from generate_series(first_user, first_user + n - 1) g;
  update public.likes set created_at = now() - make_interval(days => ago)
  where app_id = app
    and user_id in (select ('00000000-0000-0000-0000-0000000001' || lpad(g::text, 2, '0'))::uuid
                    from generate_series(first_user, first_user + n - 1) g);
$$;

-- A: 3 likes this week + 10 likes 20 days ago  -> week 3, month 13, all 13
-- B: 5 likes this week                         -> week 5, month 5,  all 5
-- C: 3 likes this week, listed 100 days ago    -> week 3 (ties A, loses on like_count)
-- D: 8 likes, but 18+                          -> never shown
select pg_temp.likes('aaaaaaaa-0000-0000-0000-000000000000', 1, 3, 0);
select pg_temp.likes('aaaaaaaa-0000-0000-0000-000000000000', 4, 10, 20);
select pg_temp.likes('bbbbbbbb-0000-0000-0000-000000000000', 1, 5, 0);
select pg_temp.likes('cccccccc-0000-0000-0000-000000000000', 1, 3, 0);
select pg_temp.likes('dddddddd-0000-0000-0000-000000000000', 1, 8, 0);

-- ---------------------------------------------------------------------------
-- Leaderboard (as anon, like the TV app before sign-in)
-- ---------------------------------------------------------------------------
set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);

select results_eq(
  $$ select name, period_likes from public.leaderboard('week') where name in ('A','B','C','D','E','F') $$,
  $$ values ('B', 5::bigint), ('A', 3::bigint), ('C', 3::bigint) $$,
  'week: by likes in the last 7 days; the A/C tie goes to the higher like_count'
);
select results_eq(
  $$ select name, period_likes from public.leaderboard('month') where name in ('A','B','C','D','E','F') $$,
  $$ values ('A', 13::bigint), ('B', 5::bigint), ('C', 3::bigint) $$,
  'month: by likes in the last 30 days'
);
select results_eq(
  $$ select name, like_count from public.leaderboard('all') where name in ('A','B','C','D','E','F') $$,
  $$ values ('A', 13), ('B', 5), ('C', 3) $$,
  'all time: by like_count'
);
select results_eq(
  $$ select name, score from public.leaderboard('rising') where name in ('A','B','C','D','E','F') $$,
  $$ values ('B', 5.000), ('A', 0.857) $$,
  'rising: 7-day likes vs the previous 28 days; apps listed over 60 days ago excluded'
);
select results_eq(
  $$ select rank from public.leaderboard('week') where name in ('A','B','C') $$,
  $$ select rank from public.leaderboard('week') where name in ('A','B','C') order by rank $$,
  'rows come back ordered by rank'
);
select is(
  (select count(*) from public.leaderboard('all', 1)), 1::bigint,
  'limit is respected'
);
select ok(
  (select count(*) from public.leaderboard('all', 100000)) <= 100,
  'limit is capped at 100'
);
select is(
  (select name from public.leaderboard('all', 1, 1)), 'B',
  'offset pages through the list'
);
select throws_ok(
  $$ select * from public.leaderboard('year') $$,
  'P0001', 'invalid_period', 'an unknown period is refused'
);
select is(
  (select count(*) from public.leaderboard('all') where name = 'D'), 0::bigint,
  '18+ apps never appear on the leaderboard'
);
select is(
  (select count(*) from public.leaderboard('all') where name in ('E', 'F')), 0::bigint,
  'removed and in-review apps never appear on the leaderboard'
);

-- ---------------------------------------------------------------------------
-- lookup_code
-- ---------------------------------------------------------------------------
select results_eq(
  $$ select kind::text, id from public.lookup_code('48211') $$,
  $$ values ('app', 'aaaaaaaa-0000-0000-0000-000000000000'::uuid) $$,
  'a live app''s code opens it'
);
select is((select count(*) from public.lookup_code('48214')), 0::bigint, 'an 18+ app''s code finds nothing');
select is((select count(*) from public.lookup_code('48215')), 0::bigint, 'a removed app''s code finds nothing');
select is((select count(*) from public.lookup_code('48216')), 0::bigint, 'an in-review app''s code finds nothing');
select is((select count(*) from public.lookup_code('99998')), 0::bigint, 'an unknown code finds nothing');
select lives_ok($$ select * from public.lookup_code('not a code') $$, 'junk input finds nothing without an error');
reset role;

-- ---------------------------------------------------------------------------
-- recent_reports
-- ---------------------------------------------------------------------------
insert into public.versions (id, app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status)
values
  ('a1a1a1a1-0000-0000-0000-000000000001', 'aaaaaaaa-0000-0000-0000-000000000000', 1, '1.0', 'https://x/a1.apk', repeat('1', 64), repeat('a', 64), 'live'),
  ('d1d1d1d1-0000-0000-0000-000000000001', 'dddddddd-0000-0000-0000-000000000000', 1, '1.0', 'https://x/d1.apk', repeat('2', 64), repeat('d', 64), 'live');

insert into public.reports (user_id, app_id, version_id, kind, reason, note)
values
  ('00000000-0000-0000-0000-000000000101', 'aaaaaaaa-0000-0000-0000-000000000000', 'a1a1a1a1-0000-0000-0000-000000000001', 'working', null, 'Works on Chromecast'),
  ('00000000-0000-0000-0000-000000000102', 'aaaaaaaa-0000-0000-0000-000000000000', 'a1a1a1a1-0000-0000-0000-000000000001', 'broken',  null, 'Crashes on start'),
  ('00000000-0000-0000-0000-000000000103', 'aaaaaaaa-0000-0000-0000-000000000000', null,                                    'abuse',   'malware', 'secret moderator note'),
  ('00000000-0000-0000-0000-000000000101', 'dddddddd-0000-0000-0000-000000000000', 'd1d1d1d1-0000-0000-0000-000000000001', 'working', null, 'adult');

set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);

select is(
  (select count(*) from public.recent_reports('aaaaaaaa-0000-0000-0000-000000000000')), 2::bigint,
  'recent_reports returns working/broken reports'
);
select is(
  (select count(*) from public.recent_reports('aaaaaaaa-0000-0000-0000-000000000000') where note = 'secret moderator note'),
  0::bigint,
  'abuse reports are never shown'
);
select ok(
  (select bool_and(is_latest and version_name = '1.0')
   from public.recent_reports('aaaaaaaa-0000-0000-0000-000000000000')),
  'each report says which version it was about'
);
select is(
  (select count(*) from public.recent_reports('dddddddd-0000-0000-0000-000000000000')), 0::bigint,
  'reports on an 18+ app are not shown'
);
select ok(
  not exists (
    select 1 from pg_proc p, unnest(p.proargnames) as arg
    where p.oid = 'public.recent_reports(uuid, int)'::regprocedure and arg = 'user_id'),
  'recent_reports does not return who filed each report'
);
reset role;

select * from finish();
rollback;
