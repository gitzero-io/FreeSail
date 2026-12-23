-- Star ratings and reviews (migrations 20261223001000 and 20261223002000, decision 0014).
begin;
create extension if not exists pgtap with schema extensions;
select no_plan();

insert into auth.users (id) values
  (md5('rv-a')::uuid), (md5('rv-b')::uuid), (md5('rv-c')::uuid), (md5('rv-mod')::uuid), (md5('rv-new')::uuid);
update public.users set created_at = now() - interval '3 days' where id <> md5('rv-new')::uuid;
update public.users set role = 'moderator' where id = md5('rv-mod')::uuid;

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status) values
  (md5('rv-app')::uuid,   'org.reviews.a', repeat('a', 64), 'Review App', 'Dev', 'apk_url', 'live'),
  (md5('rv-draft')::uuid, 'org.reviews.d', repeat('b', 64), 'Draft App',  'Dev', 'apk_url', 'draft');
-- The charts list 100 apps at most: put it on top.
update public.apps set like_count = 1000000 where id = md5('rv-app')::uuid;
create temp table before_rating as select updated_at from public.apps where id = md5('rv-app')::uuid;

create temp table t (k text primary key, v text);
grant select, insert, update on t to authenticated, service_role;
create function pg_temp.act(name text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5(name)::uuid)::text, true);
$$;
create function pg_temp.app() returns uuid language sql immutable as $$ select md5('rv-app')::uuid $$;
create function pg_temp.totals() returns text language sql as $$
  select rating_count || ' ' || rating_sum || ' ' || coalesce(rating_avg::text, '-') from public.apps where id = md5('rv-app')::uuid;
$$;
-- What the Edge Function does with the phone's answer.
create function pg_temp.save(name text, stars int, body text default null, app uuid default md5('rv-app')::uuid) returns text language sql as $$
  select r.stars || ' ' || coalesce(r.note, '-') from public.save_review(md5(name)::uuid, app, stars, body) r;
$$;
grant execute on all functions in schema pg_temp to authenticated, anon, service_role;

-- ---------------------------------------------------------------- rating
select is(pg_temp.totals(), '0 0 -', 'an unrated app has no average');

set local role service_role;
select is(pg_temp.save('rv-a', 4), '4 -', 'stars alone are a review');
select throws_ok($$ select pg_temp.save('rv-a', 0) $$, 'P0001', 'invalid_stars', 'no 0 stars');
select throws_ok($$ select pg_temp.save('rv-a', 6) $$, 'P0001', 'invalid_stars', 'no 6 stars');
select throws_ok($$ select pg_temp.save('rv-a', null, 'words') $$, 'P0001', 'invalid_stars', 'no text without stars');
select throws_ok($$ select pg_temp.save('rv-a', 5, null, md5('rv-draft')::uuid) $$, 'P0001', 'review_app_gone', 'only public apps can be reviewed');
select throws_ok($$ select pg_temp.save('rv-a', 5, null, md5('nothing')::uuid) $$, 'P0001', 'review_app_gone', 'nor one that doesn''t exist');
select is(pg_temp.save('rv-b', 5), '5 -', 'a second account rates');
select is(pg_temp.save('rv-c', 1), '1 -', 'and a third');
reset role;
select is(pg_temp.totals(), '3 10 3.33', 'the count and average follow');

set local role service_role;
select is(pg_temp.save('rv-c', 2), '2 -', 'rating again changes the rating');
reset role;
select is(pg_temp.totals(), '3 11 3.67', 'without counting twice');
select is((select count(*)::int from public.reviews where user_id = md5('rv-c')::uuid), 1, 'one row per account and app');
select throws_ok($$ insert into public.reviews (user_id, app_id, stars) values (md5('rv-c')::uuid, md5('rv-app')::uuid, 3) $$,
  '23505', null, 'the database refuses a duplicate');
select throws_ok($$ update public.reviews set stars = 9 where user_id = md5('rv-c')::uuid $$, '23514', null, 'and a bad value');
select is((select updated_at from public.apps where id = pg_temp.app()), (select updated_at from before_rating),
  'a rating isn''t a listing update');

-- ---------------------------------------------------------------- stars from the TV
set local role service_role;
select is(pg_temp.save('rv-c', 2, 'Some words'), '2 Some words', 'words from the phone');
set local role authenticated;
select pg_temp.act('rv-c');
select results_eq($$ select stars, body, hidden from public.rate_app(pg_temp.app(), 3) $$, $$ values (3, 'Some words', false) $$,
  'the remote changes the stars and keeps the words');
select throws_ok($$ select * from public.rate_app(pg_temp.app(), 6) $$, 'P0001', 'invalid_stars', 'with the same checks');
select throws_ok($$ select * from public.rate_app(md5('rv-draft')::uuid, 3) $$, 'P0001', 'review_app_gone', 'and only for public apps');
select is((select stars from public.rate_app(pg_temp.app(), 2)), 2, 'and back');
reset role;
select is(pg_temp.totals(), '3 11 3.67', 'counted once');
set local role anon;
select throws_ok($$ select * from public.rate_app(pg_temp.app(), 3) $$, '42501', null, 'not without an account');
reset role;
update public.reviews set body = null where user_id = md5('rv-c')::uuid;

-- ---------------------------------------------------------------- ownership
set local role authenticated;
select pg_temp.act('rv-a');
insert into t select 'a', id::text from public.my_review(pg_temp.app());
select is((select count(*)::int from public.reviews), 1, 'an account reads only its own row');
select throws_ok($$ insert into public.reviews (user_id, app_id, stars) values (md5('rv-a')::uuid, md5('rv-app')::uuid, 1) $$,
  '42501', null, 'no client writes a review directly');
select throws_ok($$ update public.reviews set stars = 1 $$, '42501', null, 'nor changes the stars');
select throws_ok($$ update public.reviews set body = 'unfiltered' $$, '42501', null, 'nor the text');
select throws_ok($$ update public.apps set rating_sum = 99 $$, '42501', null, 'nor the totals');
delete from public.reviews where user_id = md5('rv-b')::uuid;
select throws_ok($$ select * from public.save_review(md5('rv-a')::uuid, md5('rv-app')::uuid, 5, 'x') $$, '42501', null, 'clients can''t skip the filter');
select throws_ok($$ select * from private.review_reports $$, '42501', null, 'reports are not readable');
reset role;
select is((select stars::int from public.reviews where user_id = md5('rv-b')::uuid), 5, 'someone else''s rating can''t be deleted');

-- ---------------------------------------------------------------- text, through a pairing
set local role authenticated;
select pg_temp.act('rv-b');
insert into t select 'b', id::text from public.my_review(pg_temp.app());
select throws_ok($$ select * from public.start_review_pairing(md5('rv-draft')::uuid) $$, 'P0001', 'review_app_gone', 'no code for an app that isn''t public');
insert into t select 'post', token from public.start_post_pairing();
insert into t select 'tok', token from public.start_review_pairing(pg_temp.app());
select is((select count(*)::int from public.post_pairing_status()), 1, 'the posting screen still finds its own pairing');
reset role;
select is((select count(*)::int from private.post_pairings where user_id = md5('rv-b')::uuid), 2, 'a review pairing leaves a posting one alone');

set local role service_role;
select results_eq(format('select user_id, report_id, review_app_id from public.resolve_post_pairing(%L, null, %L)', (select v from t where k = 'tok'), '1.2.3.4'),
  $$ values (md5('rv-b')::uuid, null::uuid, md5('rv-app')::uuid) $$, 'the pairing carries its account and app');
select results_eq($$ select * from public.review_target(md5('rv-new')::uuid, md5('rv-app')::uuid) $$,
  $$ values ('Review App'::text, null::int, null::text, null::text) $$, 'the phone page starts empty');
select is(pg_temp.save('rv-b', 5, '  Smooth and simple '), '5 Smooth and simple', 'stars and text are saved together, trimmed');
select results_eq($$ select * from public.review_target(md5('rv-b')::uuid, md5('rv-app')::uuid) $$,
  $$ values ('Review App'::text, 5, 'Smooth and simple'::text, null::text) $$, 'and are there to change');
select throws_ok($$ select pg_temp.save('rv-b', 5, repeat('x', 501)) $$, 'P0001', 'review_too_long', 'at most 500 characters');
reset role;

set local role anon;
select results_eq($$ select stars, body from public.app_reviews(md5('rv-app')::uuid) $$, $$ values (5, 'Smooth and simple'::text) $$,
  'everyone sees written reviews, and only those with text');
select is((select count(*)::int from public.app_reviews(md5('rv-draft')::uuid)), 0, 'none for an app that isn''t public');
select results_eq($$ select rating_avg, rating_count from public.leaderboard('all', 100) where app_id = md5('rv-app')::uuid $$,
  $$ values (3.67::numeric, 3) $$, 'the charts carry the rating');
select results_eq($$ select rating_avg, rating_count from public.search_apps('Review App') where id = md5('rv-app')::uuid $$,
  $$ values (3.67::numeric, 3) $$, 'so does search');
reset role;

set local role service_role;
select is(pg_temp.save('rv-b', 3, '  '), '3 -', 'sending no text removes it and keeps the stars');
select is(pg_temp.save('rv-b', 3, 'Smooth and simple'), '3 Smooth and simple', 'and it can be written again');
reset role;

-- Paging: older rows, no repeats.
update public.reviews set body = 'Older one' where user_id = md5('rv-a')::uuid;
alter table public.reviews disable trigger reviews_touch;
update public.reviews set updated_at = now() - interval '1 day' where user_id = md5('rv-a')::uuid;
alter table public.reviews enable trigger reviews_touch;
select results_eq($$
  with first as (select * from public.app_reviews(md5('rv-app')::uuid, 1))
  select p.body from first, public.app_reviews(md5('rv-app')::uuid, 5, first.updated_at, first.id) p $$,
  $$ values ('Older one'::text) $$, 'the next page starts after the last row');

-- ---------------------------------------------------------------- reports and moderation
set local role authenticated;
select pg_temp.act('rv-b');
select throws_ok(format('select public.report_review(%L, %L)', (select v from t where k = 'b'), 'spam'), 'P0001', 'own_review', 'not your own');
select throws_ok($$ select * from public.reported_reviews() $$, 'P0001', 'not_allowed', 'the queue is for moderators');
select throws_ok(format('select public.moderate_review(%L, true)', (select v from t where k = 'a')), 'P0001', 'not_allowed', 'so is hiding');
select pg_temp.act('rv-a');
select lives_ok(format('select public.report_review(%L, %L)', (select v from t where k = 'b'), 'spam'), 'a review can be reported');
select lives_ok(format('select public.report_review(%L, %L)', (select v from t where k = 'b'), 'abusive'), 'twice is harmless');
select pg_temp.act('rv-mod');
select results_eq($$ select body, reports, reasons from public.reported_reviews() $$,
  $$ values ('Smooth and simple'::text, 1::bigint, array['spam']) $$, 'moderators see it once');
select lives_ok(format('select public.moderate_review(%L, true)', (select v from t where k = 'b')), 'a moderator hides it');
select is((select count(*)::int from public.reported_reviews()), 0, 'which settles its reports');
reset role;
select is((select count(*)::int from public.app_reviews(pg_temp.app())), 1, 'a hidden review isn''t shown');
select is(pg_temp.totals(), '3 9 3.00', 'its stars still count');

set local role authenticated;
select pg_temp.act('rv-b');
select is((select hidden from public.my_review(pg_temp.app())), true, 'its author is told');
delete from public.reviews where user_id = md5('rv-b')::uuid;
select throws_ok($$ select * from public.start_review_pairing(md5('rv-app')::uuid) $$, 'P0001', 'review_locked', 'deleting it doesn''t get round that');
select throws_ok($$ select * from public.rate_app(md5('rv-app')::uuid, 5) $$, 'P0001', 'review_locked', 'nor does the remote');
reset role;
set local role service_role;
select throws_ok($$ select pg_temp.save('rv-b', 5, 'again') $$, 'P0001', 'review_locked', 'nor does an open pairing');
reset role;
-- Moderators act on a row: the lock is lifted through one.
insert into public.reviews (user_id, app_id, stars) values (md5('rv-b')::uuid, md5('rv-app')::uuid, 5);
insert into t select 'b2', id::text from public.reviews where user_id = md5('rv-b')::uuid;
set local role service_role;
select set_config('request.jwt.claims', '{"role":"service_role"}', true);
select lives_ok(format('select public.moderate_review(%L, false)', (select v from t where k = 'b2')), 'it can be allowed again');
select is(pg_temp.save('rv-b', 5, 'Sorry'), '5 Sorry', 'and then written');
reset role;

-- ---------------------------------------------------------------- delete
set local role authenticated;
select pg_temp.act('rv-b');
delete from public.reviews where user_id = md5('rv-b')::uuid;
reset role;
select is(pg_temp.totals(), '2 6 3.00', 'deleting takes the rating back out');
delete from auth.users where id in (md5('rv-a')::uuid, md5('rv-c')::uuid);
select is(pg_temp.totals(), '0 0 -', 'so does deleting the account');

update public.apps set rating_count = 7, rating_sum = 7 where id = pg_temp.app();
select private.nightly_counters();
select is(pg_temp.totals(), '0 0 -', 'the nightly job repairs drift');

-- ---------------------------------------------------------------- limits
delete from private.rating_events;
create temp table many as select id, row_number() over (order by id) n from public.apps where status = 'live' and not is_adult limit 12;
grant select on many to service_role;
set local role service_role;
select lives_ok($$ select pg_temp.save('rv-new', 5, null, many.id) from many where n <= 10 $$, '10 ratings in a minute');
select throws_ok($$ select pg_temp.save('rv-new', 5, null, many.id) from many where n = 11 $$, 'P0001', 'rating_rate_limited', 'not 11');
select lives_ok($$ select pg_temp.save('rv-new', 5, 'Better words', many.id) from many where n = 1 $$, 'changing only the text isn''t a rating');
reset role;
select is((select count(*)::int from private.rating_events), 10, 'each rating is counted once');
update private.rating_events set at = now() - interval '5 minutes';
set local role service_role;
select throws_ok($$ select pg_temp.save('rv-new', 5, null, many.id) from many where n = 11 $$, 'P0001', 'rating_new_account_limit',
  'a new account rates at most 10 apps');
select lives_ok($$ select pg_temp.save('rv-new', 4, null, many.id) from many where n = 1 $$, 'but can still change a rating');
reset role;

select * from finish();
rollback;
