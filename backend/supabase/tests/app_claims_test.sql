-- Developers claim an app FreeSail added (decision 0041).
begin;
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();
insert into auth.users (id, is_anonymous) values (md5('ac-tv')::uuid, true), (md5('ac-dev')::uuid, false), (md5('ac-copy')::uuid, false), (md5('ac-mod')::uuid, true);
insert into auth.identities (provider_id, user_id, provider, identity_data) values
  ('ac-1', md5('ac-dev')::uuid, 'github', '{"sub": "ac-1", "user_name": "RealDev"}'), ('ac-2', md5('ac-copy')::uuid, 'github', '{"sub": "ac-2", "user_name": "copycat"}');
update public.users set role = 'moderator' where id = md5('ac-mod')::uuid;
create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('ac-app-' || k)::uuid $$;
create function pg_temp.who(k text) returns uuid language sql immutable as $$ select md5('ac-' || k)::uuid $$;
create function pg_temp.act(k text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', pg_temp.who(k))::text, true) $$;
create function pg_temp.list(k text, who text, src text, file text) returns void language sql as $$
  insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, owner_id, source_url, is_adult)
  values (pg_temp.app(k), 'org.claims.' || k, repeat('b', 64), 'Claim ' || k, 'Dev', 'github', 'live', case when who is not null then pg_temp.who(who) end, src, k = 'lab');
  insert into public.versions (app_id, version_code, apk_url, file_sha256, cert_sha256, status, scan_status)
  values (pg_temp.app(k), 1, file, md5('ac' || k) || md5(k), repeat('b', 64), 'live', 'clean'); $$;
create function pg_temp.start(k text, who text) returns jsonb language sql as $$ select public.start_app_claim(pg_temp.who(who), pg_temp.app(k)) $$;
create function pg_temp.saw(k text, who text, ok boolean) returns text language sql as $$ select public.record_app_claim(pg_temp.app(k), pg_temp.who(who), ok, '{"fork": false}') $$;
grant execute on all functions in schema pg_temp to anon, authenticated;
select pg_temp.list('lab',    null,  'https://gitlab.com/realdev/lab',      'https://gitlab.com/realdev/lab/-/raw/abc/updates/a.apk');
select pg_temp.list('own',    null,  'https://github.com/realdev/own',      'https://github.com/RealDev/own/releases/download/v1/a.apk');
select pg_temp.list('fdroid', null,  'https://github.com/org/fd',           'https://f-droid.org/repo/a.apk');
select pg_temp.list('shared', null,  'https://www.dropbox.com/a',           'https://www.dropbox.com/a.apk');
select pg_temp.list('posted', 'copy', 'https://github.com/realdev/posted',  'https://github.com/realdev/posted/releases/download/v1/a.apk');

-- Where a link can be proved.
select results_eq($$ select u.n, p.method, p.origin from (values (1, 'https://gitlab.com/g/sub/app/-/releases/v1/downloads/a.apk'), (2, 'https://gitlab.com/g/app/uploads/0a/a.apk'),
    (3, 'https://gitlab.com/app/-/raw/a.apk'), (4, 'https://gitlab.com.evil.org/g/app/-/a.apk'), (5, 'https://github.com/o/r'), (6, 'https://Site.example.org'), (7, 'https://apps.apple.com/app/x'), (8, null)) u(n, url)
  cross join lateral private.proof_place(u.url) p order by 1 $$,
  $$ values (1, 'gitlab_file', 'g/sub/app'), (4, 'website', 'gitlab.com.evil.org'), (5, 'repo_file', 'o/r'), (6, 'website', 'site.example.org') $$,
  'GitLab projects count, files attached to comments and look-alike names don''t');

set local role anon;
select is(public.app_claim(pg_temp.app('lab')), '{"state": "open", "method": "gitlab_file", "origin": "realdev/lab"}', 'anyone sees that an app can be claimed, and how');
select is(public.app_claim(pg_temp.app('fdroid')) ->> 'origin', 'org/fd', 'F-Droid''s build: by the project page');
select is(public.app_claim(pg_temp.app('shared')) ->> 'state', 'impossible', 'not on a shared site');
select is(public.app_claim(pg_temp.app('posted')), '{"state": "taken"}', 'somebody''s post isn''t up for claiming');
select is(public.app_claim(gen_random_uuid()), null, 'no such app');
select throws_ok($$ select public.approve_app_claim(pg_temp.app('lab'), pg_temp.who('dev')) $$, '42501', null, 'visitors approve nothing');
reset role;
set local role authenticated;
select pg_temp.act('dev');
select throws_ok($$ select pg_temp.start('lab', 'dev') $$, '42501', null, 'claims go through the Edge Function');
select throws_ok($$ select public.approve_app_claim(pg_temp.app('lab'), pg_temp.who('dev')) $$, 'P0001', 'not_allowed', 'and nobody approves their own');
select throws_ok($$ select * from public.app_claims_waiting() $$, 'P0001', 'not_allowed', 'or sees who is waiting');
reset role;

select throws_ok($$ select pg_temp.start('lab', 'tv') $$, 'P0001', 'claim_sign_in', 'only with GitHub');
select throws_ok($$ select pg_temp.start('posted', 'dev') $$, 'P0001', 'claim_taken', 'not somebody''s post');
select throws_ok($$ select pg_temp.start('shared', 'dev') $$, 'P0001', 'claim_no_proof_possible', 'nor what can''t be proved');
create temp table k as select pg_temp.start('lab', 'dev') as dev, pg_temp.start('lab', 'copy') as copy;
select is((select dev - 'token' from k), '{"state": "proof", "method": "gitlab_file", "origin": "realdev/lab", "github_id": "ac-1"}', 'a claim starts');
select ok((select dev ->> 'token' <> copy ->> 'token' and dev ->> 'token' ~ '^freesail-[0-9a-f]{32}$' from k), 'everyone gets their own code');
select is(pg_temp.start('own', 'dev') ->> 'method', 'github_owner', 'your own GitHub repository needs no code');
select is(pg_temp.start('own', 'copy') ->> 'method', 'repo_file', 'somebody else''s does');
select is(pg_temp.saw('lab', 'copy', false), 'proof', 'not found: try again');
select is(pg_temp.saw('lab', 'dev', true), 'waiting', 'found: a person is next');
select is(pg_temp.start('lab', 'dev') ->> 'state', 'waiting', 'asking again changes nothing');
select is((select owner_id from public.apps where id = pg_temp.app('lab')), null, 'nobody owns it before that');

set local role authenticated;
select pg_temp.act('mod');
select results_eq($$ select app_name, github, method, origin from public.app_claims_waiting() where app_name like 'Claim %' $$,
  $$ values ('Claim lab', 'realdev', 'gitlab_file', 'realdev/lab') $$, 'moderators see who waits, with the proof');
select throws_ok($$ select public.approve_app_claim(pg_temp.app('lab'), pg_temp.who('copy')) $$, 'P0001', 'claim_not_proved', 'no approval without proof');
select lives_ok($$ select public.approve_app_claim(pg_temp.app('lab'), pg_temp.who('dev')) $$, 'a moderator approves');
select is(public.app_claim(pg_temp.app('lab')) ->> 'state', 'taken', 'it has an owner now');
select pg_temp.act('dev');
select is(public.app_claim(pg_temp.app('lab')) ->> 'state', 'yours', 'the right one');
select results_eq($$ select state, method from public.my_developer_claims() where name = 'Claim lab' $$, $$ values ('confirmed', 'gitlab_file') $$, 'with the badge');
select is(public.app_badge(pg_temp.app('lab')), 'developer', 'for everyone to see');
reset role;
select throws_ok($$ select pg_temp.start('lab', 'copy') $$, 'P0001', 'claim_taken', 'the others are too late');

-- Changes in between.
select pg_temp.saw('own', 'dev', true);
insert into public.versions (app_id, version_code, apk_url, file_sha256, cert_sha256, status, scan_status)
values (pg_temp.app('own'), 2, 'https://github.com/realdev/own/releases/download/v2/a.apk', md5('ac2') || md5('ac2'), repeat('c', 64), 'live', 'clean');
set local role authenticated;
select pg_temp.act('mod');
select throws_ok($$ select public.approve_app_claim(pg_temp.app('own'), pg_temp.who('dev')) $$, 'P0001', 'claim_changed', 'another signing key: proof again');
reset role;
select is(pg_temp.start('own', 'dev') ->> 'state', 'proof', 'which they can give');
select pg_temp.saw('own', 'dev', true);
set local role authenticated;
select pg_temp.act('mod');
select lives_ok($$ select public.refuse_app_claim(pg_temp.app('own'), pg_temp.who('dev')) $$, 'a moderator says no');
reset role;
select is(pg_temp.start('own', 'dev') ->> 'state', 'refused', 'and asking again doesn''t undo that');
select pg_temp.start('fdroid', 'dev');
update private.app_claims set checks = 20 where app_id = pg_temp.app('fdroid');
select throws_ok($$ select pg_temp.start('fdroid', 'dev') $$, 'P0001', 'developer_rate_limited', 'at most 20 looks a day');
select * from finish();
rollback;
