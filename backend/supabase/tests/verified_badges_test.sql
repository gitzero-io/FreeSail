-- Verified badges (decision 0018) and the developer check (decision 0029).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

-- tv: a TV's anonymous account. dev and copy: signed in with GitHub. mod: a moderator.
insert into auth.users (id, is_anonymous, raw_user_meta_data) values
  (md5('vb-tv')::uuid, true, '{"user_name": "realdev"}'), -- metadata anyone can set
  (md5('vb-dev')::uuid, false, '{}'), (md5('vb-copy')::uuid, false, '{}'), (md5('vb-mod')::uuid, true, '{}');
insert into auth.identities (provider_id, user_id, provider, identity_data) values
  ('vb-1', md5('vb-dev')::uuid, 'github', '{"sub": "vb-1", "user_name": "RealDev"}'),
  ('vb-2', md5('vb-copy')::uuid, 'github', '{"sub": "vb-2", "user_name": "copycat"}');
update public.users set role = 'moderator' where id = md5('vb-mod')::uuid;

create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('vb-app-' || k)::uuid $$;
create function pg_temp.act(k text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('vb-' || k)::uuid)::text, true) $$;
create function pg_temp.list(k text, who text, src text, file text, st text default 'live') returns void language sql as $$
  insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, owner_id, source_url)
  values (pg_temp.app(k), 'org.badges.' || k, repeat('b', 64), 'Badge ' || k, 'Dev', 'github', st::public.listing_status,
          case when who is not null then md5('vb-' || who)::uuid end, src);
  insert into public.versions (app_id, version_code, apk_url, file_sha256, cert_sha256, status, scan_status)
  values (pg_temp.app(k), 1, file, md5(k) || md5(k), repeat('b', 64), st::public.listing_status, 'clean');
$$;
select pg_temp.list('own',    'dev',  'https://github.com/realdev/app',    'https://github.com/realdev/app/releases/download/v1/a.apk');
select pg_temp.list('other',  'dev',  'https://github.com/someoneelse/x',  'https://github.com/someoneelse/x/releases/download/v1/a.apk');
select pg_temp.list('swap',   'dev',  'https://github.com/realdev/y',      'https://example.org/a.apk');
select pg_temp.list('trick',  'dev',  'https://github.com.evil.org/realdev/z', 'https://github.com.evil.org/realdev/z.apk');
select pg_temp.list('copy',   'copy', 'https://github.com/copycat/app',    'https://github.com/copycat/app/releases/download/v1/a.apk');
select pg_temp.list('tv',     'tv',   'https://github.com/realdev/tv',     'https://github.com/realdev/tv/releases/download/v1/a.apk');
select pg_temp.list('seed',   null,   'https://github.com/realdev/seed',   'https://github.com/realdev/seed/releases/download/v1/a.apk');
select pg_temp.list('draft',  'dev',  'https://github.com/realdev/draft',  'https://github.com/realdev/draft/releases/download/v1/a.apk', 'draft');
select pg_temp.list('modded', 'dev',  'https://github.com/realdev/modded', 'https://github.com/realdev/modded/releases/download/v1/a.apk');
update public.apps set modified_of_app_id = pg_temp.app('seed') where id = pg_temp.app('modded');
-- It goes live as a modified version.
update public.apps set status = 'review' where id = pg_temp.app('modded');
delete from private.developer_claims where app_id = pg_temp.app('modded');
update public.apps set status = 'live' where id = pg_temp.app('modded');
grant execute on all functions in schema pg_temp to anon, authenticated;

-- What the Edge Function does once it has looked.
create function pg_temp.st(k text) returns text language sql security definer as $$
  select state from private.developer_claims where app_id = pg_temp.app(k) $$;
create function pg_temp.start(k text, who text) returns jsonb language sql as $$
  select public.start_developer_claim(md5('vb-' || who)::uuid, pg_temp.app(k)) $$;
create function pg_temp.saw(k text, who text, ok boolean, facts jsonb default '{}') returns text language sql as $$
  select public.record_developer_check(pg_temp.app(k), md5('vb-' || who)::uuid, ok, facts) $$;
grant execute on function pg_temp.st(text) to anon, authenticated;
select pg_temp.list('org',  'dev', 'https://github.com/bigorg/app', 'https://github.com/BigOrg/app/releases/download/v1/a.apk');
select pg_temp.list('site', 'dev', 'https://app.example.org/',      'https://App.example.org/dl/a.apk');
select pg_temp.list('host', 'dev', 'https://gitlab.com/realdev/a',  'https://gitlab.com/realdev/a/uploads/0a/a.apk'); -- anyone can attach files there

-- Which apps are noticed by themselves.
select is((select array_agg(k order by k) from unnest(array['own','other','swap','trick','copy','tv','seed','draft','modded','org','site','host']) k
           where pg_temp.st(k) = 'queued'), array['copy', 'own'], 'going live from your own repository queues a check');

set local role anon;
select is(public.app_badge(pg_temp.app('own')), 'user', 'signed in: a verified user, but no developer before a moderator says so');
select is(public.app_badge(pg_temp.app('tv')), null, 'a TV''s own account gets nothing, whatever its metadata says');
select is(public.app_badge(pg_temp.app('seed')), null, 'nor does an app FreeSail added');
select is(public.app_badge(pg_temp.app('draft')), null, 'nor one that isn''t live');
select throws_ok($$ select public.verify_developer(pg_temp.app('own')) $$, '42501', null, 'visitors can''t verify anyone');
select throws_ok($$ select * from public.my_developer_claims() $$, '42501', null, 'nor ask where an app stands');
reset role;

set local role authenticated;
select pg_temp.act('dev');
select throws_ok($$ select public.verify_developer(pg_temp.app('own')) $$, 'P0001', 'not_allowed', 'nor can developers themselves');
select throws_ok($$ select * from public.developer_candidates() $$, 'P0001', 'not_allowed', 'nor see who is waiting');
select throws_ok($$ select public.record_developer_check(pg_temp.app('own'), md5('vb-dev')::uuid, true) $$, '42501', null, 'nor say it was proved');
select throws_ok($$ select public.start_developer_claim(md5('vb-dev')::uuid, pg_temp.app('own')) $$, '42501', null, 'nor skip the Edge Function');
select set_eq($$ select short_code is null, name, state, method, origin from public.my_developer_claims() where name like 'Badge %' $$,
  $$ values (true, 'Badge own', 'none', 'github_owner', 'realdev/app'), (true, 'Badge other', 'none', 'repo_file', 'someoneelse/x'),
            (true, 'Badge swap', 'none', 'website', 'example.org'), (true, 'Badge trick', 'none', 'website', 'github.com.evil.org'),
            (true, 'Badge org', 'none', 'repo_file', 'BigOrg/app'), (true, 'Badge site', 'none', 'website', 'app.example.org') $$,
  'your live apps and how to prove each; not modified ones or those on shared sites');
select pg_temp.act('mod');
select is((select count(*)::int from public.developer_candidates() where app_name like 'Badge %'), 0, 'nobody waits before the check');
select throws_ok($$ select public.verify_developer(pg_temp.app('own')) $$, 'P0001', 'developer_not_proved', 'and a moderator can''t skip it');
reset role;

-- The job.
update private.developer_claims set checks = 9 where app_id <> pg_temp.app('own');
select results_eq($$ select app_id, method, github_id from public.claim_developer_check() $$,
  $$ values (pg_temp.app('own'), 'github_owner', 'vb-1') $$, 'the job gets it, with the GitHub account number');
select is((select count(*)::int from public.claim_developer_check()), 0, 'not twice in a row');
select is(pg_temp.saw('own', 'copy', true), null, 'another account''s proof does not count');
select is(pg_temp.saw('own', 'dev', true, '{"fork": false}'), 'waiting', 'proved: a person is next');

-- Asking, with a code.
select throws_ok($$ select pg_temp.start('org', 'copy') $$, 'P0001', 'developer_not_your_app', 'only for your own apps');
select throws_ok($$ select pg_temp.start('tv', 'tv') $$, 'P0001', 'developer_sign_in', 'only signed in');
select throws_ok($$ select pg_temp.start('host', 'dev') $$, 'P0001', 'developer_no_proof_possible', 'not from a shared site');
select ok(pg_temp.start('org', 'dev') ->> 'token' ~ '^freesail-[0-9a-f]{32}$', 'you get a code');
select is(pg_temp.start('org', 'dev') ->> 'token', pg_temp.start('org', 'dev') ->> 'token', 'the same one each time');
select is(pg_temp.saw('org', 'dev', false), 'proof', 'not found: try again');
select is(pg_temp.saw('org', 'dev', true, '{"fork": true}'), 'waiting', 'found');
select is(pg_temp.start('org', 'dev') ->> 'state', 'waiting', 'asking again changes nothing');
select pg_temp.start('site', 'dev');
update private.developer_claims set checks = 20, checked_at = now() where app_id = pg_temp.app('site');
select throws_ok($$ select pg_temp.start('site', 'dev') $$, 'P0001', 'developer_rate_limited', 'at most 20 a day');

set local role authenticated;
select pg_temp.act('mod');
select set_eq($$ select app_id, github, method, origin, (facts ->> 'fork')::boolean from public.developer_candidates() where app_name like 'Badge %' $$,
  $$ values (pg_temp.app('own'), 'realdev', 'github_owner', 'realdev/app', false), (pg_temp.app('org'), 'realdev', 'repo_file', 'BigOrg/app', true) $$,
  'moderators see who waits, the proof, and signs of a copy');
select lives_ok($$ select public.verify_developer(pg_temp.app('own')) $$, 'a moderator confirms');
select lives_ok($$ select public.verify_developer(pg_temp.app('own')) $$, 'twice does no harm');
reset role;

set local role anon;
select is(public.app_badge(pg_temp.app('own')), 'developer', 'a verified developer');
select is(public.app_badge(pg_temp.app('org')), 'user', 'for that app only, not the next one from the same person');
select is(public.app_badge(pg_temp.app('modded')), 'user', 'nor for a modified version');
select is(public.app_badge(pg_temp.app('copy')), 'user', 'and nobody else');
reset role;

-- The badge belongs to the signing key.
insert into public.versions (app_id, version_code, apk_url, file_sha256, cert_sha256, status, scan_status)
values (pg_temp.app('own'), 2, 'https://github.com/realdev/app/releases/download/v2/a.apk', md5('n') || md5('n'), repeat('c', 64), 'live', 'clean');
select is(public.app_badge(pg_temp.app('own')), 'user', 'another signing key: no badge');
select is(pg_temp.start('own', 'dev') ->> 'state', 'proof', 'and the proof starts over');
delete from public.versions where app_id = pg_temp.app('own') and version_code = 2;
select pg_temp.start('own', 'dev'); select pg_temp.saw('own', 'dev', true);

set local role authenticated;
select pg_temp.act('mod');
select public.verify_developer(pg_temp.app('own'));
select lives_ok($$ select public.unverify_developer(pg_temp.app('own')) $$, 'a moderator can take it back');
reset role;
select is(public.app_badge(pg_temp.app('own')), 'user', 'then it''s a verified user again');
select is(pg_temp.start('own', 'dev') ->> 'state', 'refused', 'and asking again doesn''t undo that');

insert into public.reviews (user_id, app_id, stars, body) values
  (md5('vb-copy')::uuid, pg_temp.app('own'), 5, 'Signed in'), (md5('vb-tv')::uuid, pg_temp.app('own'), 4, 'From the TV');
set local role anon;
select results_eq($$ select body, verified from public.app_reviews(pg_temp.app('own')) order by body $$,
  $$ values ('From the TV'::text, false), ('Signed in', true) $$, 'reviews say who is signed in');
reset role;
select * from finish();
rollback;
