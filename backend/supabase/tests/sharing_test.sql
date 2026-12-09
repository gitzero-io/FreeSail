-- pgTAP tests for sharing and referrals (migration 09). Run: supabase test db
begin;
create extension if not exists pgtap with schema extensions;
select plan(25);

-- ---------------------------------------------------------------------------
-- Fixtures (as postgres)
-- ---------------------------------------------------------------------------
-- s1 shares; s2, s3 are real new accounts; s4 is an anonymous TV account;
-- s5 is an old account.
insert into auth.users (id, is_anonymous) values
  ('00000000-0000-0000-0000-0000000005a1', false),
  ('00000000-0000-0000-0000-0000000005a2', false),
  ('00000000-0000-0000-0000-0000000005a3', false),
  ('00000000-0000-0000-0000-0000000005a4', true),
  ('00000000-0000-0000-0000-0000000005a5', false);
update public.users set display_name = 'Sharer' where id = '00000000-0000-0000-0000-0000000005a1';
update public.users set created_at = now() - interval '30 days' where id = '00000000-0000-0000-0000-0000000005a5';

-- Apps: L live, X live but 18+, R removed. Stacks: OK (only L), BAD (has X), DRAFT.
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult) values
  ('5a000000-0000-0000-0000-00000000000a', 'org.share.l', repeat('a', 64), 'L', 'Dev', 'apk_url', 'live',    false),
  ('5a000000-0000-0000-0000-00000000000b', 'org.share.x', repeat('b', 64), 'X', 'Dev', 'apk_url', 'live',    true),
  ('5a000000-0000-0000-0000-00000000000c', 'org.share.r', repeat('c', 64), 'R', 'Dev', 'apk_url', 'removed', false);
insert into public.stacks (id, title, status) values
  ('5b000000-0000-0000-0000-00000000000a', 'OK',    'live'),
  ('5b000000-0000-0000-0000-00000000000b', 'BAD',   'live'),
  ('5b000000-0000-0000-0000-00000000000c', 'DRAFT', 'draft');
insert into public.stack_apps values
  ('5b000000-0000-0000-0000-00000000000a', '5a000000-0000-0000-0000-00000000000a', 0),
  ('5b000000-0000-0000-0000-00000000000b', '5a000000-0000-0000-0000-00000000000a', 0),
  ('5b000000-0000-0000-0000-00000000000b', '5a000000-0000-0000-0000-00000000000b', 1);
insert into public.short_codes (code, kind, ref_id) values
  ('51001', 'app',   '5a000000-0000-0000-0000-00000000000a'),
  ('51002', 'app',   '5a000000-0000-0000-0000-00000000000b'),
  ('51003', 'app',   '5a000000-0000-0000-0000-00000000000c'),
  ('51004', 'stack', '5b000000-0000-0000-0000-00000000000a'),
  ('51005', 'stack', '5b000000-0000-0000-0000-00000000000b'),
  ('51006', 'stack', '5b000000-0000-0000-0000-00000000000c');

create temp table t (k text primary key, v text);
grant select on t to authenticated;
insert into t select 'ref1', ref_code from public.users where id = '00000000-0000-0000-0000-0000000005a1';

select ok((select bool_and(ref_code ~ '^[0-9a-f]{10}$') from public.users), 'every user gets a 10-char ref code');
select is((select count(distinct ref_code) from public.users), (select count(*) from public.users), 'ref codes are unique');

-- ---------------------------------------------------------------------------
-- record_share
-- ---------------------------------------------------------------------------
set local role anon;
select throws_ok($$ select public.record_share('51001', 'link') $$, '42501', null, 'anon cannot record shares');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000005a1","role":"authenticated"}', true);
select results_eq($$ select path from public.record_share('51001', 'tv_qr') $$, array['/a/51001'], 'app share returns /a/<code>');
select results_eq($$ select ref_code from public.record_share('51001', 'link') $$, $$ select v from t where k = 'ref1' $$,
  'share returns the sharer''s ref code');
select results_eq($$ select path from public.record_share('51004', 'messages') $$, array['/s/51004'], 'live stack share returns /s/<code>');
select throws_ok($$ select public.record_share('51002', 'link') $$, 'P0001', 'share_not_allowed', '18+ app cannot be shared');
select throws_ok($$ select public.record_share('51003', 'link') $$, 'P0001', 'share_not_allowed', 'removed app cannot be shared');
select throws_ok($$ select public.record_share('51005', 'link') $$, 'P0001', 'share_not_allowed', 'stack containing an 18+ app cannot be shared');
select throws_ok($$ select public.record_share('51006', 'link') $$, 'P0001', 'share_not_allowed', 'draft stack cannot be shared');
select throws_ok($$ select public.record_share('59999', 'link') $$, 'P0001', 'share_not_found', 'unknown code');
select throws_ok($$ select public.record_share('51001', 'fax') $$, 'P0001', 'invalid_channel', 'unknown channel');
select is((select count(*) from public.shares), 3::bigint, 'user sees their own 3 shares');
select throws_ok($$ insert into public.shares (user_id, app_id, channel)
  values ('00000000-0000-0000-0000-0000000005a1', '5a000000-0000-0000-0000-00000000000a', 'link') $$,
  '42501', null, 'shares cannot be inserted directly');
select throws_ok($$ update public.users set referred_by = '00000000-0000-0000-0000-0000000005a2'
  where id = '00000000-0000-0000-0000-0000000005a1' $$, '42501', null, 'referred_by cannot be set directly');
reset role;

-- Another user can't see s1's shares.
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000005a2","role":"authenticated"}', true);
select is((select count(*) from public.shares), 0::bigint, 'shares are private to the sharer');
reset role;

-- Rate limit: 200 a day.
insert into public.shares (user_id, app_id, channel)
select '00000000-0000-0000-0000-0000000005a1', '5a000000-0000-0000-0000-00000000000a', 'link' from generate_series(1, 197);
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000005a1","role":"authenticated"}', true);
select throws_ok($$ select public.record_share('51001', 'link') $$, 'P0001', 'share_rate_limited', '201st share in a day is refused');
reset role;

-- ---------------------------------------------------------------------------
-- claim_referral + top_sharers
-- ---------------------------------------------------------------------------
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000005a1","role":"authenticated"}', true);
select is(public.claim_referral((select v from t where k = 'ref1')), false, 'cannot refer yourself');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000005a2","role":"authenticated"}', true);
select is(public.claim_referral('nope000000'), false, 'unknown code returns false');
select is(public.claim_referral(upper((select v from t where k = 'ref1'))), true, 'new user claims a referral (case-insensitive)');
select is(public.claim_referral((select v from t where k = 'ref1')), false, 'a referral can only be claimed once');

select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000005a3","role":"authenticated"}', true);
select is(public.claim_referral((select v from t where k = 'ref1')), true, 'second new user claims');
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000005a4","role":"authenticated"}', true);
select is(public.claim_referral((select v from t where k = 'ref1')), true, 'anonymous TV account can claim');
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000005a5","role":"authenticated"}', true);
select is(public.claim_referral((select v from t where k = 'ref1')), false, 'accounts older than 7 days cannot claim');
reset role;

set local role anon;
select results_eq($$ select display_name, referrals from public.top_sharers(5) $$,
  $$ values ('Sharer'::text, 2::bigint) $$, 'top sharers counts only real (non-anonymous) referred accounts');
reset role;

select * from finish();
rollback;
