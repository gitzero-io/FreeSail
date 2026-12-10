-- pgTAP tests for posting from a phone via a TV pairing (migration 10).
-- Run: supabase test db
begin;
create extension if not exists pgtap with schema extensions;
select plan(27);

-- tv1, tv2 are anonymous TV accounts.
insert into auth.users (id, is_anonymous) values
  ('00000000-0000-0000-0000-0000000006a1', true),
  ('00000000-0000-0000-0000-0000000006a2', true);

create temp table t (k text primary key, v text);
grant select, insert, update on t to authenticated;

-- ---------------------------------------------------------------------------
-- Starting a pairing (as the TV)
-- ---------------------------------------------------------------------------
set local role anon;
select throws_ok($$ select * from public.start_post_pairing() $$, '42501', null,
  'anon cannot start a pairing');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000006a1","role":"authenticated"}', true);
insert into t select 'tok1', token from public.start_post_pairing();
reset role;
select ok((select v ~ '^[0-9a-f]{64}$' from t where k = 'tok1'), 'token is 64 hex chars (256 bits)');
select ok((select bool_and(code ~ '^[0-9]{6}$') from private.post_pairings), 'code is 6 digits');
select is((select count(*)::int from private.post_pairings p
           where p.token_hash = sha256(convert_to((select v from t where k = 'tok1'), 'UTF8'))), 1,
  'only the token hash is stored');
select ok((select expires_at between now() + interval '14 minutes' and now() + interval '16 minutes'
           from private.post_pairings p
           where p.token_hash = sha256(convert_to((select v from t where k = 'tok1'), 'UTF8'))), 'expires in 15 minutes');

-- A second start replaces the unused one. Keep its token and code.
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000006a1","role":"authenticated"}', true);
insert into t select 'tok2', token from public.start_post_pairing();
reset role;
insert into t select 'code2', code from private.post_pairings where user_id = '00000000-0000-0000-0000-0000000006a1';
select is((select count(*)::int from private.post_pairings where user_id = '00000000-0000-0000-0000-0000000006a1'), 1,
  'starting again ends older unused pairings');

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000006a1","role":"authenticated"}', true);
select results_eq($$ select claimed, expired, post_status::text, app_name from public.post_pairing_status() $$,
  $$ values (false, false, null::text, null::text) $$, 'status: waiting for a phone');
-- Clients can't read pairings or resolve them directly.
select throws_ok($$ select * from private.post_pairings $$, '42501', null, 'pairings table is not readable by clients');
select throws_ok($$ select * from public.resolve_post_pairing(null, '000000', '1.1.1.1') $$, '42501', null,
  'clients cannot resolve pairings');
select throws_ok($$ select public.discard_own_draft(gen_random_uuid(), auth.uid()) $$, '42501', null,
  'clients cannot call discard_own_draft');
reset role;

-- ---------------------------------------------------------------------------
-- Resolving (as the Edge Function / service role)
-- ---------------------------------------------------------------------------
select is((select count(*)::int from public.resolve_post_pairing('deadbeef', null, '1.1.1.1')), 0,
  'unknown token is rejected');
select is((select count(*)::int from private.pairing_failures), 0, 'a bad token does not count as a code guess');

create temp table r as select * from public.resolve_post_pairing(null, (select v from t where k = 'code2'), '2.2.2.2');
select is((select user_id from r), '00000000-0000-0000-0000-0000000006a1'::uuid, 'the 6-digit code resolves to the TV account');
select ok((select claimed_at is not null from private.post_pairings
           where user_id = '00000000-0000-0000-0000-0000000006a1'), 'resolving marks the pairing as used');
select ok((select new_token ~ '^[0-9a-f]{64}$' from r), 'code entry issues the phone a fresh token');
select is((select user_id from public.resolve_post_pairing((select new_token from r), null, '2.2.2.2')),
  '00000000-0000-0000-0000-0000000006a1'::uuid, 'the fresh token keeps working for that phone');
select is((select count(*)::int from public.resolve_post_pairing((select v from t where k = 'tok2'), null, '9.9.9.9')), 0,
  'the QR token stops working once a phone has paired by code');
select is((select count(*)::int from public.resolve_post_pairing(null, (select v from t where k = 'code2'), '3.3.3.3')), 0,
  'a used code cannot be used again by another phone');

set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000006a1","role":"authenticated"}', true);
select results_eq($$ select claimed, expired from public.post_pairing_status() $$,
  $$ values (true, false) $$, 'status: phone connected');
-- Another TV sees nothing of it.
select set_config('request.jwt.claims', '{"sub":"00000000-0000-0000-0000-0000000006a2","role":"authenticated"}', true);
select is((select count(*)::int from public.post_pairing_status()), 0, 'other accounts do not see the pairing');
insert into t select 'tok3', token from public.start_post_pairing();
reset role;

-- The token keeps working for the same phone after first use.
select is((select user_id from public.resolve_post_pairing((select v from t where k = 'tok3'), null, '4.4.4.4')),
  '00000000-0000-0000-0000-0000000006a2'::uuid, 'the QR token resolves to its own TV account');
select lives_ok($$ select * from public.resolve_post_pairing((select v from t where k = 'tok3'), null, '4.4.4.4') $$,
  'the token can be used again by the same phone');
update private.post_pairings set claimed_at = now() - interval '3 hours'
 where user_id = '00000000-0000-0000-0000-0000000006a2';
select is((select count(*)::int from public.resolve_post_pairing((select v from t where k = 'tok3'), null, '4.4.4.4')), 0, 'the token stops working 2 hours after first use');

-- Unused pairings expire after 15 minutes.
update private.post_pairings set expires_at = now() - interval '1 second', claimed_at = null
 where user_id = '00000000-0000-0000-0000-0000000006a2';
select is((select count(*)::int from public.resolve_post_pairing(null, (select code from private.post_pairings
                    where user_id = '00000000-0000-0000-0000-0000000006a2'), '5.5.5.5')), 0, 'an expired code is rejected');

-- ---------------------------------------------------------------------------
-- Guessing limits
-- ---------------------------------------------------------------------------
do $$ begin
  for i in 1..9 loop
    begin perform public.resolve_post_pairing(null, '999999', '6.6.6.6'); exception when others then null; end;
  end loop;
end $$;
select is((select count(*)::int from public.resolve_post_pairing(null, '999999', '6.6.6.6')), 0, 'the 10th wrong code is still just wrong');
select throws_ok($$ select * from public.resolve_post_pairing(null, '999999', '6.6.6.6') $$,
  'P0001', 'pairing_rate_limited', 'the 11th try from the same IP within 10 minutes is blocked');
insert into private.pairing_failures (ip) select '7.7.7.' || g from generate_series(1, 300) g;
select throws_ok($$ select * from public.resolve_post_pairing(null, '999999', '8.8.8.8') $$,
  'P0001', 'pairing_rate_limited', 'a global cap stops guessing spread across many IPs');

select * from finish();
rollback;
