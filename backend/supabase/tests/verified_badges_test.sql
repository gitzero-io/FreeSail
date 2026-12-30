-- Verified badges (migration 20261227002000).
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
grant execute on all functions in schema pg_temp to anon, authenticated;

set local role anon;
select is(public.app_badge(pg_temp.app('own')), 'user', 'signed in: a verified user, but no developer before a moderator says so');
select is(public.app_badge(pg_temp.app('tv')), null, 'a TV''s own account gets nothing, whatever its metadata says');
select is(public.app_badge(pg_temp.app('seed')), null, 'nor does an app FreeSail added');
select is(public.app_badge(pg_temp.app('draft')), null, 'nor one that isn''t live');
select throws_ok($$ select public.verify_developer(pg_temp.app('own')) $$, '42501', null, 'visitors can''t verify anyone');
reset role;

set local role authenticated;
select pg_temp.act('dev');
select throws_ok($$ select public.verify_developer(pg_temp.app('own')) $$, 'P0001', 'not_allowed', 'nor can developers themselves');
select throws_ok($$ select * from public.developer_candidates() $$, 'P0001', 'not_allowed', 'nor see who is waiting');
select pg_temp.act('mod');
select set_eq($$ select app_id from public.developer_candidates() where app_name like 'Badge %' $$,
  array[pg_temp.app('own'), pg_temp.app('copy')], 'waiting: those whose GitHub owns the repository and the file');
select throws_ok($$ select public.verify_developer(pg_temp.app('other')) $$, 'P0001', 'not_repo_owner', 'not for someone else''s app');
select throws_ok($$ select public.verify_developer(pg_temp.app('swap')) $$, 'P0001', 'not_repo_owner', 'nor when the file comes from elsewhere');
select throws_ok($$ select public.verify_developer(pg_temp.app('trick')) $$, 'P0001', 'not_repo_owner', 'nor from a site that only looks like GitHub');
select lives_ok($$ select public.verify_developer(pg_temp.app('own')) $$, 'a moderator confirms the developer');
select lives_ok($$ select public.verify_developer(pg_temp.app('own')) $$, 'twice does no harm');
reset role;

set local role anon;
select is(public.app_badge(pg_temp.app('own')), 'developer', 'a verified developer');
select is(public.app_badge(pg_temp.app('other')), 'user', 'only for their own apps: others they post stay "user"');
select is(public.app_badge(pg_temp.app('modded')), 'user', 'nor for a modified version');
select is(public.app_badge(pg_temp.app('copy')), 'user', 'and nobody else');
reset role;

set local role authenticated;
select pg_temp.act('mod');
select lives_ok($$ select public.unverify_developer(pg_temp.app('own')) $$, 'a moderator can take it back');
reset role;
select is(public.app_badge(pg_temp.app('own')), 'user', 'then it''s a verified user again');

insert into public.reviews (user_id, app_id, stars, body) values
  (md5('vb-copy')::uuid, pg_temp.app('own'), 5, 'Signed in'), (md5('vb-tv')::uuid, pg_temp.app('own'), 4, 'From the TV');
set local role anon;
select results_eq($$ select body, verified from public.app_reviews(pg_temp.app('own')) order by body $$,
  $$ values ('From the TV'::text, false), ('Signed in', true) $$, 'reviews say who is signed in');
reset role;
select * from finish();
rollback;
