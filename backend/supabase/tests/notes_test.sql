-- pgTAP tests for notes on "Is it working?" reports (migration 20261209003000).
-- Run: supabase test db
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select plan(24);

-- ---------------------------------------------------------------------------
-- Fixtures (as postgres): tv1 and tv2 are TV accounts; m1 is a moderator.
-- ---------------------------------------------------------------------------
insert into auth.users (id, is_anonymous) values
  ('00000000-0000-0000-0000-0000000007a1', true),
  ('00000000-0000-0000-0000-0000000007a2', true),
  ('00000000-0000-0000-0000-0000000007a3', false);
update public.users set role = 'moderator' where id = '00000000-0000-0000-0000-0000000007a3';

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status) values
  ('7a000000-0000-0000-0000-00000000000a', 'org.notes.a', repeat('a', 64), 'Notes App', 'Dev', 'apk_url', 'live');
insert into public.versions (id, app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status) values
  ('7b000000-0000-0000-0000-00000000000a', '7a000000-0000-0000-0000-00000000000a', 1, '1.0', 'https://x/n.apk', repeat('7', 64), repeat('a', 64), 'live');

create temp table t (k text primary key, v text);
grant select, insert, update on t to authenticated, service_role;

-- ---------------------------------------------------------------------------
-- The TV app can't write notes on working/broken reports
-- ---------------------------------------------------------------------------
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a1","role":"authenticated"}', true);
insert into public.reports (user_id, app_id, version_id, kind, note, device_model)
values ('00000000-0000-0000-0000-0000000007a1', '7a000000-0000-0000-0000-00000000000a',
        '7b000000-0000-0000-0000-00000000000a', 'working', 'unfiltered spam', 'Chromecast');
insert into t select 'r1', id::text from public.reports where user_id = '00000000-0000-0000-0000-0000000007a1';
reset role;
select is((select note from public.reports where id = (select v::uuid from t where k = 'r1')), null,
  'a note sent with a new report is dropped');

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a1","role":"authenticated"}', true);
update public.reports set note = 'sneaky edit' where id = (select v::uuid from t where k = 'r1');
reset role;
select is((select note from public.reports where id = (select v::uuid from t where k = 'r1')), null,
  'a note can''t be changed directly either');

-- Abuse reports keep their private note.
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a1","role":"authenticated"}', true);
insert into public.reports (user_id, app_id, kind, reason, note)
values ('00000000-0000-0000-0000-0000000007a1', '7a000000-0000-0000-0000-00000000000a', 'abuse', 'other', 'looks fake');
reset role;
select is((select note from public.reports where user_id = '00000000-0000-0000-0000-0000000007a1' and kind = 'abuse'),
  'looks fake', 'abuse reports keep their note');

-- ---------------------------------------------------------------------------
-- Starting a note pairing (as the TV)
-- ---------------------------------------------------------------------------
set local role anon;
select throws_ok($$ select * from public.start_note_pairing('00000000-0000-0000-0000-000000000000') $$, '42501', null,
  'anon cannot start a note pairing');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a2","role":"authenticated"}', true);
select throws_ok(format('select * from public.start_note_pairing(%L)', (select v from t where k = 'r1')), 'P0001', 'report_not_found',
  'another account''s report can''t be used');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a1","role":"authenticated"}', true);
select throws_ok(format('select * from public.start_note_pairing(%L)',
  (select id from public.reports where user_id = '00000000-0000-0000-0000-0000000007a1' and kind = 'abuse')),
  'P0001', 'report_not_found', 'abuse reports can''t get a phone note');
insert into t select 'post', token from public.start_post_pairing();
insert into t select 'note', token from public.start_note_pairing((select v::uuid from t where k = 'r1'));
reset role;
select is((select count(*)::int from private.post_pairings where user_id = '00000000-0000-0000-0000-0000000007a1'), 2,
  'a note pairing doesn''t end an open posting pairing');
select is((select report_id::text from private.post_pairings p
           where p.token_hash = sha256(convert_to((select v from t where k = 'note'), 'UTF8'))),
  (select v from t where k = 'r1'), 'the note pairing carries its report');

-- The posting screen's status ignores note pairings.
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a1","role":"authenticated"}', true);
insert into t select 'note2', token from public.start_note_pairing((select v::uuid from t where k = 'r1'));
select is((select count(*)::int from public.post_pairing_status()), 1, 'posting status still finds the posting pairing');
reset role;
select is((select count(*)::int from private.post_pairings
           where user_id = '00000000-0000-0000-0000-0000000007a1' and report_id is not null), 1,
  'a new note pairing replaces the unused one');

-- ---------------------------------------------------------------------------
-- Resolving (the Edge Function, as service_role)
-- ---------------------------------------------------------------------------
set local role service_role;
select is((select report_id::text from public.resolve_post_pairing((select v from t where k = 'note2'), null, '1.2.3.4')),
  (select v from t where k = 'r1'), 'resolving a note pairing returns its report');
select is((select report_id from public.resolve_post_pairing((select v from t where k = 'post'), null, '1.2.3.4')),
  null, 'a posting pairing has no report');
select results_eq(
  format('select app_name, kind::text, device_model, note from public.note_target(%L)', (select v from t where k = 'r1')),
  $$ values ('Notes App'::text, 'working'::text, 'Chromecast'::text, null::text) $$,
  'note_target shows what the phone page needs');

-- Saving
select is(public.set_report_note((select v::uuid from t where k = 'r1'), '  Works great on my Chromecast  '),
  'Works great on my Chromecast', 'set_report_note trims and returns the note');
select is((select note from public.reports where id = (select v::uuid from t where k = 'r1')),
  'Works great on my Chromecast', 'the note is saved');
select throws_ok(format('select public.set_report_note(%L, %L)', (select v from t where k = 'r1'), repeat('x', 281)),
  'P0001', 'note_too_long', 'notes are at most 280 characters');
select is(public.set_report_note((select v::uuid from t where k = 'r1'), '   '), null, 'an empty note clears it');
select public.set_report_note((select v::uuid from t where k = 'r1'), 'Works great');
reset role;

select is((select note from public.recent_reports('7a000000-0000-0000-0000-00000000000a') where kind = 'working'),
  'Works great', 'the note shows on the app page');

-- ---------------------------------------------------------------------------
-- Changing the report
-- ---------------------------------------------------------------------------
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a1","role":"authenticated"}', true);
update public.reports set kind = 'working', device_model = 'Chromecast' where id = (select v::uuid from t where k = 'r1');
reset role;
select is((select note from public.reports where id = (select v::uuid from t where k = 'r1')), 'Works great',
  'pressing the same answer again keeps the note');

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a1","role":"authenticated"}', true);
update public.reports set kind = 'broken' where id = (select v::uuid from t where k = 'r1');
reset role;
select is((select note from public.reports where id = (select v::uuid from t where k = 'r1')), null,
  'switching Works to Broken clears the note');

-- ---------------------------------------------------------------------------
-- Moderators hide notes; nobody else can
-- ---------------------------------------------------------------------------
set local role service_role;
select public.set_report_note((select v::uuid from t where k = 'r1'), 'Stopped working after the update');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a2","role":"authenticated"}', true);
select throws_ok(format('select public.hide_note(%L)', (select v from t where k = 'r1')), 'P0001', 'not_allowed',
  'ordinary users can''t hide notes');
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000007a3","role":"authenticated"}', true);
select lives_ok(format('select public.hide_note(%L)', (select v from t where k = 'r1')), 'a moderator can hide a note');
reset role;
select is((select note from public.reports where id = (select v::uuid from t where k = 'r1')), null, 'the note is gone');
select is((select kind::text from public.reports where id = (select v::uuid from t where k = 'r1')), 'broken',
  'the report itself stays');

select * from finish();
rollback;
