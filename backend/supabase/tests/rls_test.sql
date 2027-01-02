-- pgTAP tests for row-level security and privileges (migration 04).
-- Run: supabase test db
--
-- Tests switch identity the way Supabase does for real requests: SET ROLE to
-- anon/authenticated, and put the signed-in user's id in request.jwt.claims
-- (that's where auth.uid() reads it from).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select plan(47);

-- ---------------------------------------------------------------------------
-- Fixtures (as postgres)
-- ---------------------------------------------------------------------------
-- u1, u2 = ordinary users; m = moderator
insert into auth.users (id) values
  ('00000000-0000-0000-0000-0000000000a1'),
  ('00000000-0000-0000-0000-0000000000a2'),
  ('00000000-0000-0000-0000-0000000000a3');
update public.users set role = 'moderator' where id = '00000000-0000-0000-0000-0000000000a3';

-- A = live, B = live but 18+, C = in review (owned by u1), D = removed
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, owner_id)
values
  ('aaaaaaaa-0000-0000-0000-000000000000', 'org.rls.a', repeat('a', 64), 'A', 'Dev', 'apk_url', 'live',    false, null),
  ('bbbbbbbb-0000-0000-0000-000000000000', 'org.rls.b', repeat('b', 64), 'B', 'Dev', 'apk_url', 'live',    true,  null),
  ('cccccccc-0000-0000-0000-000000000000', 'org.rls.c', repeat('c', 64), 'C', 'Dev', 'apk_url', 'review',  false, '00000000-0000-0000-0000-0000000000a1'),
  ('dddddddd-0000-0000-0000-000000000000', 'org.rls.d', repeat('d', 64), 'D', 'Dev', 'apk_url', 'removed', false, null);

insert into public.versions (id, app_id, version_code, apk_url, file_sha256, cert_sha256, status)
values
  ('eeeeeeee-0000-0000-0000-000000000001', 'aaaaaaaa-0000-0000-0000-000000000000', 1, 'https://x/a1.apk', repeat('1', 64), repeat('a', 64), 'live'),
  ('eeeeeeee-0000-0000-0000-000000000002', 'aaaaaaaa-0000-0000-0000-000000000000', 2, 'https://x/a2.apk', repeat('2', 64), repeat('a', 64), 'review'),
  ('eeeeeeee-0000-0000-0000-000000000003', 'bbbbbbbb-0000-0000-0000-000000000000', 1, 'https://x/b1.apk', repeat('3', 64), repeat('b', 64), 'live');

-- Someone else's data u1 must not see.
insert into public.reports (user_id, app_id, version_id, kind)
values ('00000000-0000-0000-0000-0000000000a2', 'aaaaaaaa-0000-0000-0000-000000000000',
        'eeeeeeee-0000-0000-0000-000000000001', 'working');
insert into public.posts (user_id, app_id, kind, status)
values ('00000000-0000-0000-0000-0000000000a2', 'aaaaaaaa-0000-0000-0000-000000000000', 'new_app', 'live');
insert into public.filter_terms (term, category) values ('rls-test-term', 'review');

select is(
  (select count(*) from pg_tables where schemaname = 'public' and not rowsecurity),
  0::bigint,
  'every public table has RLS switched on'
);

-- ---------------------------------------------------------------------------
-- Anonymous (no sign-in)
-- ---------------------------------------------------------------------------
set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);

select results_eq(
  $$ select name from public.apps where package_name like 'org.rls.%' order by name $$,
  array['A'],
  'anon sees only live, non-18+ apps'
);
select results_eq(
  $$ select version_code from public.versions where app_id in
       ('aaaaaaaa-0000-0000-0000-000000000000', 'bbbbbbbb-0000-0000-0000-000000000000') $$,
  array[1::bigint],
  'anon sees only live versions of visible apps'
);
select throws_ok(
  $$ insert into public.likes (user_id, app_id)
     values ('00000000-0000-0000-0000-0000000000a1', 'aaaaaaaa-0000-0000-0000-000000000000') $$,
  '42501', null, 'anon cannot like'
);
select throws_ok($$ select * from public.reports $$, '42501', null, 'anon cannot read reports');
select throws_ok($$ select * from public.users $$, '42501', null, 'anon cannot read users');
select throws_ok(
  $$ update public.apps set like_count = 1000 $$,
  '42501', null, 'anon cannot update apps'
);
select lives_ok(
  $$ insert into public.installs (device_id, app_id)
     values (gen_random_uuid(), 'aaaaaaaa-0000-0000-0000-000000000000') $$,
  'anon can record an install of a public app'
);
select throws_ok(
  $$ insert into public.installs (device_id, app_id)
     values (gen_random_uuid(), 'bbbbbbbb-0000-0000-0000-000000000000') $$,
  '42501', null, 'anon cannot record an install of an 18+ app'
);
select throws_ok(
  $$ select public.allocate_short_code('app', 'aaaaaaaa-0000-0000-0000-000000000000') $$,
  '42501', null, 'anon cannot allocate short codes'
);
reset role;

-- ---------------------------------------------------------------------------
-- Signed in as u1
-- ---------------------------------------------------------------------------
select set_config('request.jwt.claims',
  '{"sub":"00000000-0000-0000-0000-0000000000a1","role":"authenticated"}', true);
set local role authenticated;

select results_eq(
  $$ select name from public.apps where package_name like 'org.rls.%' order by name $$,
  array['A', 'C'],
  'u1 sees live apps plus their own app in review, not 18+ or removed'
);

select lives_ok(
  $$ insert into public.likes (user_id, app_id)
     values ('00000000-0000-0000-0000-0000000000a1', 'aaaaaaaa-0000-0000-0000-000000000000') $$,
  'u1 can like a live app'
);
select throws_ok(
  $$ insert into public.likes (user_id, app_id)
     values ('00000000-0000-0000-0000-0000000000a1', 'aaaaaaaa-0000-0000-0000-000000000000') $$,
  '23505', null, 'u1 cannot like the same app twice'
);
select throws_ok(
  $$ insert into public.likes (user_id, app_id)
     values ('00000000-0000-0000-0000-0000000000a1', 'bbbbbbbb-0000-0000-0000-000000000000') $$,
  '42501', null, 'u1 cannot like an 18+ app'
);
select throws_ok(
  $$ insert into public.likes (user_id, app_id)
     values ('00000000-0000-0000-0000-0000000000a1', 'cccccccc-0000-0000-0000-000000000000') $$,
  '42501', null, 'u1 cannot like an app that is not live (even their own)'
);
select throws_ok(
  $$ insert into public.likes (user_id, app_id)
     values ('00000000-0000-0000-0000-0000000000a2', 'aaaaaaaa-0000-0000-0000-000000000000') $$,
  '42501', null, 'u1 cannot like on behalf of u2'
);
select throws_ok(
  $$ insert into public.likes (user_id, app_id, created_at)
     values ('00000000-0000-0000-0000-0000000000a1', 'aaaaaaaa-0000-0000-0000-000000000000', now()) $$,
  '42501', null, 'u1 cannot set created_at on a like (column grant, checked before RLS)'
);

select throws_ok(
  $$ update public.apps set like_count = 1000 where id = 'aaaaaaaa-0000-0000-0000-000000000000' $$,
  '42501', null, 'u1 cannot write like_count'
);
select throws_ok(
  $$ update public.apps set status = 'live' where id = 'cccccccc-0000-0000-0000-000000000000' $$,
  '42501', null, 'u1 cannot approve their own app'
);
select throws_ok(
  $$ insert into public.posts (user_id, kind) values ('00000000-0000-0000-0000-0000000000a1', 'new_app') $$,
  '42501', null, 'u1 cannot write posts directly'
);
select throws_ok(
  $$ update public.users set role = 'admin' where id = '00000000-0000-0000-0000-0000000000a1' $$,
  '42501', null, 'u1 cannot make themselves admin'
);
select throws_ok(
  $$ update public.users set approved_post_count = 5 where id = '00000000-0000-0000-0000-0000000000a1' $$,
  '42501', null, 'u1 cannot raise their own approved_post_count'
);

update public.users set display_name = 'Renamed' where id in
  ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-0000000000a2');
select results_eq(
  $$ select display_name from public.users $$,
  array['Renamed'],
  'u1 sees and renames only their own profile'
);

select lives_ok(
  $$ insert into public.reports (user_id, app_id, version_id, kind)
     values ('00000000-0000-0000-0000-0000000000a1', 'aaaaaaaa-0000-0000-0000-000000000000',
             'eeeeeeee-0000-0000-0000-000000000001', 'working')
     on conflict (user_id, app_id, version_id) where kind <> 'abuse'
     do update set kind = excluded.kind $$,
  'u1 can report a live version'
);
select lives_ok(
  $$ insert into public.reports (user_id, app_id, version_id, kind)
     values ('00000000-0000-0000-0000-0000000000a1', 'aaaaaaaa-0000-0000-0000-000000000000',
             'eeeeeeee-0000-0000-0000-000000000001', 'broken')
     on conflict (user_id, app_id, version_id) where kind <> 'abuse'
     do update set kind = excluded.kind $$,
  'u1 can replace their report with an upsert'
);
select throws_ok(
  $$ insert into public.reports (user_id, app_id, version_id, kind)
     values ('00000000-0000-0000-0000-0000000000a1', 'aaaaaaaa-0000-0000-0000-000000000000',
             'eeeeeeee-0000-0000-0000-000000000002', 'working') $$,
  null, null, 'u1 cannot report a version that is not live'
);
select results_eq(
  $$ select kind::text from public.reports $$,
  array['broken'],
  'u1 sees only their own report'
);

select is((select count(*) from public.posts), 0::bigint, 'u1 cannot see u2''s posts');
select is((select count(*) from public.short_codes), 0::bigint, 'u1 cannot read the code registry');
select is((select count(*) from public.filter_terms), 0::bigint, 'u1 cannot read the filter word list');
select throws_ok(
  $$ select public.claim_custom_code('48213', 'app', 'cccccccc-0000-0000-0000-000000000000',
                                     '00000000-0000-0000-0000-0000000000a1') $$,
  '42501', null, 'u1 cannot claim a custom code directly'
);
reset role;

-- ---------------------------------------------------------------------------
-- Moderator
-- ---------------------------------------------------------------------------
select set_config('request.jwt.claims',
  '{"sub":"00000000-0000-0000-0000-0000000000a3","role":"authenticated"}', true);
set local role authenticated;

select is(
  (select count(*) from public.apps where package_name like 'org.rls.%'),
  4::bigint, 'a moderator sees every app, including 18+, review and removed'
);
select is((select count(*) from public.reports), 2::bigint, 'a moderator sees every report');
select is((select count(*) from public.filter_terms where term = 'rls-test-term'), 1::bigint,
  'a moderator can read the filter word list');
select throws_ok(
  $$ update public.apps set status = 'live' where id = 'cccccccc-0000-0000-0000-000000000000' $$,
  '42501', null, 'moderator writes go through backend functions, not direct table updates'
);
reset role;

-- ---------------------------------------------------------------------------
-- Function privileges: the complete list clients can call. A new function
-- that shows up here by accident fails this test.
-- ---------------------------------------------------------------------------
select results_eq(
  $$ select p.proname::text collate "default" from pg_proc p
     where p.pronamespace = 'public'::regnamespace
       and has_function_privilege('anon', p.oid, 'execute')
     order by 1 $$,
  array['adult_app', 'adult_apps', 'app_badge', 'app_claim', 'app_downloads', 'app_list', 'app_reviews', 'app_source', 'bottles', 'catalog_app', 'catalog_apps', 'community_picks', 'forget_tv', 'is_moderator', 'is_pattern_code', 'is_public_app', 'is_reserved_code',
        'leaderboard', 'lighthouse', 'link_tv', 'lookup_code', 'lookup_codes', 'mark_active', 'normalize_name', 'other_systems_open', 'recent_reports', 'record_app_event', 'review_breakdown', 'search_apps', 'search_fold', 'search_key',
        'send_to_tv', 'top_sharers', 'tv_linked'],
  'anon can execute exactly the public read functions (search_apps, search_fold, search_key: roadmap 0.10 item 16), plus mark_active (roadmap PR 12) record_app_event (decision 0016), the 18+ section (0017), app_badge (0018), other_systems_open (0021), app_list (0040), app_claim (0041), app_downloads (0043) and the catalog for every system (0019)'
);
select results_eq(
  $$ select p.proname::text collate "default" from pg_proc p
     where p.pronamespace = 'public'::regnamespace
       and has_function_privilege('authenticated', p.oid, 'execute')
     order by 1 $$,
  array['adult_app', 'adult_apps', 'answer_tv_send', 'app_badge', 'app_claim', 'app_claims_waiting', 'app_downloads', 'app_list', 'app_reviews', 'app_source', 'approve_app_claim', 'approve_post', 'bottles',
        'catalog_app', 'catalog_apps', 'check_app_now', 'claim_referral', 'community_picks', 'credit_share', 'developer_candidates', 'earn_install', 'forget_tv', 'hide_note', 'is_moderator',
        'is_pattern_code', 'is_public_app', 'is_reserved_code', 'leaderboard', 'lighthouse', 'link_tv', 'lookup_code', 'lookup_codes', 'mark_active', 'may_reply', 'moderate_review', 'my_app_stats',
        'my_bottles', 'my_developer_claims', 'my_miles', 'my_posts', 'my_review', 'my_tv_links', 'normalize_name', 'other_systems_open', 'post_pairing_status', 'publish_updates', 'rate_app',
        'recent_reports', 'record_app_event', 'record_share', 'refuse_app_claim', 'reject_post', 'remove_app', 'remove_bottle', 'remove_review_reply', 'reply_to_review', 'report_app', 'report_review',
        'report_source_changed', 'reported_apps', 'reported_reviews', 'review_breakdown', 'save_app_list', 'search_apps', 'search_fold', 'search_key', 'send_bottle', 'send_to_tv', 'skip_updates',
        'start_note_pairing', 'start_post_pairing', 'start_review_pairing', 'start_tv_link', 'stop_app_list', 'top_sharers', 'tv_inbox', 'tv_linked', 'unlink_tv', 'unverify_developer', 'update_center',
        'verify_developer'],
  'signed-in users can additionally call only moderation (role checked inside), sharing, pairing and recheck functions, and read their own posts and the numbers of their own apps'
);

-- The ingest function (service_role) can run what it calls. Hosted projects
-- don't grant these by default, so they are granted explicitly.
select ok(has_function_privilege('service_role', 'public.classify_submission(text,text,text,bigint,uuid)', 'execute'), 'service_role: classify_submission');
select ok(has_function_privilege('service_role', 'public.create_draft(uuid,jsonb)', 'execute'), 'service_role: create_draft');
select ok(has_function_privilege('service_role', 'public.confirm_post(uuid,uuid)', 'execute'), 'service_role: confirm_post');
select ok(has_function_privilege('service_role', 'public.discard_own_draft(uuid,uuid)', 'execute'), 'service_role: discard_own_draft');
select ok(has_function_privilege('service_role', 'public.record_rejected_post(uuid,text[])', 'execute'), 'service_role: record_rejected_post');
select ok(has_function_privilege('service_role', 'public.resolve_post_pairing(text,text,text)', 'execute'), 'service_role: resolve_post_pairing');
select ok(has_function_privilege('service_role', 'public.record_pairing_post(uuid,uuid)', 'execute'), 'service_role: record_pairing_post');
select ok(has_table_privilege('service_role', 'public.filter_terms', 'select'), 'service_role: read filter_terms');
select ok(has_function_privilege('service_role', 'public.note_target(uuid)', 'execute'), 'service_role: note_target');
select ok(has_function_privilege('service_role', 'public.set_report_note(uuid,text)', 'execute'), 'service_role: set_report_note');

select * from finish();
rollback;
