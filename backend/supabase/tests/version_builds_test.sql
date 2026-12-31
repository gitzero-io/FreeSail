-- The other builds of a version (decision 0039, issue #125).
begin;
create extension if not exists pgtap with schema extensions;
select plan(34);
-- Only the apps below.
insert into private.build_looks (version_id, done_at) select id, now() from public.versions on conflict do nothing;
delete from public.version_builds;
create temp table t (k text primary key, app uuid, ver uuid, cert text);
grant select on t to anon;
create function pg_temp.app(key text, url text, adult boolean default false) returns void language plpgsql as $$
declare a uuid; v uuid; c text := md5(key) || md5(key); begin
  insert into public.apps (package_name, cert_sha256, name, developer_name, source_type, status, is_adult)
  values ('org.vb.' || key, c, 'Vb ' || key, 'Dev', 'github', 'draft', adult) returning id into a;
  insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256,
    scan_status, scan_hits, scan_checked_at, scan_report_url, status)
  values (a, 10, '1', url, c, c, 'clean', 0, now(), 'https://www.virustotal.com/gui/file/' || c, 'live') returning id into v;
  update public.apps set status = 'live' where id = a;
  insert into t values (key, a, v, c);
end $$;
create function pg_temp.b(key text, p_abi text) returns uuid language sql as $$
  select b.id from public.version_builds b join t on t.ver = b.version_id where t.k = key and b.abi = p_abi $$;
create function pg_temp.facts(key text, sha text, code int default 11) returns jsonb language sql as $$
  select jsonb_build_object('package_name', 'org.vb.' || key, 'cert_sha256', cert, 'file_sha256', repeat(sha, 64),
    'version_code', code, 'file_size', 5, 'min_sdk', 23) from t where k = key $$;
create function pg_temp.due() returns void language sql as $$ update private.build_work set next_at = now() - interval '1 minute' $$;

select pg_temp.app('gh', 'https://github.com/dev/gh/releases/download/v1/app-arm64-v8a.apk');
select pg_temp.app('site', 'https://example.org/app.apk');
select pg_temp.app('xxx', 'https://github.com/dev/xxx/releases/download/v1/x-arm64.apk', true);

-- Looking at the release
select bag_eq($$ select version_id from public.claim_build_looks(10) $$, $$ select ver from t where k in ('gh', 'xxx') $$, 'only files on GitHub releases are looked at');
select is((select count(*)::int from public.claim_build_looks(10)), 0, 'once at a time');
select is(public.record_build_look((select ver from t where k = 'gh'), null, 'github_http_403'), 0, 'GitHub had no answer');
update private.build_looks set next_at = now() where version_id = (select ver from t where k = 'gh');
select is((select count(*)::int from public.claim_build_looks(10)), 1, 'so it is asked again');
select is(public.record_build_look((select ver from t where k = 'gh'),
  '[{"abi":"armeabi-v7a","url":"https://github.com/dev/gh/releases/download/v1/app-armeabi-v7a.apk"},
    {"abi":"x86","url":"https://github.com/dev/gh/releases/download/v1/app-x86.apk"},
    {"abi":"universal","url":"https://github.com/dev/gh/releases/download/v1/app-universal.apk"},
    {"abi":"x86_64","url":"https://github.com/dev/gh/releases/download/v1/app-x86_64.apk"}]', null), 4, 'four other builds');
select public.record_build_look((select ver from t where k = 'xxx'), '[{"abi":"x86","url":"https://github.com/dev/xxx/releases/download/v1/x-x86.apk"}]', null);
update private.build_looks set next_at = now() where done_at is not null;
select is((select count(*)::int from public.claim_build_looks(10)), 0, 'a release is looked at once');
select throws_ok($$ insert into public.version_builds (version_id, abi, apk_url) select ver, 'arm64-v8a', 'https://evil.example/a.apk' from t where k = 'gh' $$,
  '23514', null, 'only files on GitHub');

-- Reading
select isnt((select build_id from public.claim_build_read()), null, 'one is read');
select is((select count(*)::int from private.build_work where reads = 1), 1, 'one at a time');
select is(public.record_build_read(pg_temp.b('gh', 'armeabi-v7a'), null, 'worker:timeout', false), 'retry', 'a busy worker: later');
select is(public.record_build_read(pg_temp.b('gh', 'armeabi-v7a'), pg_temp.facts('gh', 'a'), null, false), 'read', 'the same app and signer');
select is(public.record_build_read(pg_temp.b('gh', 'x86'), pg_temp.facts('gh', 'b') || '{"package_name":"org.other"}', null, false), 'wrong_package', 'another app');
select is(public.record_build_read(pg_temp.b('gh', 'x86_64'), pg_temp.facts('gh', 'c') || jsonb_build_object('cert_sha256', repeat('0', 64)), null, false), 'wrong_signer', 'another signer');
select is(public.record_build_read(pg_temp.b('gh', 'universal'), pg_temp.facts('gh', 'd'), null, false), 'read', 'another version code is fine');
select is((select array_agg(status::text order by abi) from public.version_builds where version_id = (select ver from t where k = 'gh')),
  array['review', 'review', 'rejected', 'rejected'], 'read ones wait for their scan');
select throws_ok($$ select public.record_build_read(pg_temp.b('gh', 'x86'), pg_temp.facts('gh', 'b'), null, false) $$, 'P0002', 'build_not_found', 'a refused one stays refused');
select is(public.record_build_read(pg_temp.b('xxx', 'x86'), pg_temp.facts('xxx', 'e'), null, false), 'read', 'an 18+ app''s too');

-- Scanning
select throws_ok($$ update public.version_builds set status = 'live' where id = pg_temp.b('gh', 'universal') $$, '23514', null, 'nothing is offered without a clean scan');
set local role anon;
select is((select count(*)::int from public.version_builds), 0, 'nothing is public yet');
reset role;
update private.build_work set next_at = now() + interval '1 day' where build_id <> pg_temp.b('gh', 'armeabi-v7a');
update private.build_work set next_at = now() where build_id = pg_temp.b('gh', 'armeabi-v7a');
select is((select file_sha256 from public.claim_build_scan()), repeat('a', 64), 'the next one due');
select is((select count(*)::int from public.claim_build_scan()), 0, 'not twice');
select is(public.record_build_scan(pg_temp.b('gh', 'armeabi-v7a'), 'pending', null), 'pending', 'no answer yet');
select is(public.record_build_scan(pg_temp.b('gh', 'armeabi-v7a'), 'clean', 0), 'live', 'clean: offered');
select public.note_build_unseen(pg_temp.b('gh', 'universal'));
select is(public.record_build_scan(pg_temp.b('gh', 'universal'), 'clean', 0), 'second_check', 'new to VirusTotal: a second check');
select pg_temp.due();
select is(public.record_build_scan(pg_temp.b('gh', 'universal'), 'clean', 0), 'second_check', 'an hour apart');
update private.build_work set first_clean = now() - interval '61 minutes' where build_id = pg_temp.b('gh', 'universal');
select is(public.record_build_scan(pg_temp.b('gh', 'universal'), 'clean', 0), 'live', 'then it is offered');
select is(public.record_build_scan(pg_temp.b('xxx', 'x86'), 'clean', 0), 'live', 'the 18+ app''s is ready too');
select is(public.record_build_scan(pg_temp.b('gh', 'universal'), 'clean', 0), 'not_waiting', 'only while it waits');

-- Reading as a TV
set local role anon;
select results_eq($$ select b.abi from public.version_builds b order by 1 $$, array['armeabi-v7a', 'universal'], 'a TV sees the ready builds, and none of an 18+ app');
select throws_ok($$ insert into public.version_builds (version_id, abi, apk_url) select ver, 'x86', 'https://github.com/a' from t limit 1 $$, '42501', null, 'and changes nothing');
reset role;
update public.versions set status = 'removed' where id = (select ver from t where k = 'gh');
set local role anon;
select is((select count(*)::int from public.version_builds), 0, 'a withdrawn version takes its builds along');
reset role;

-- An engine objects
insert into public.version_builds (version_id, abi, apk_url) select ver, 'arm64-v8a', 'https://github.com/dev/xxx/releases/download/v1/x2.apk' from t where k = 'xxx';
insert into private.build_work (build_id) values (pg_temp.b('xxx', 'arm64-v8a'));
select public.record_build_read(pg_temp.b('xxx', 'arm64-v8a'), pg_temp.facts('xxx', 'f'), null, false);
select is(public.record_build_scan(pg_temp.b('xxx', 'arm64-v8a'), 'unknown', 1), 'rejected', 'one engine is enough to leave it out');
select ok(not has_function_privilege('authenticated', 'public.record_build_scan(uuid,public.scan_status,integer)', 'execute')
  and has_function_privilege('service_role', 'public.claim_build_read()', 'execute'), 'for the job only');
select is((select count(*)::int from cron.job where jobname = 'freesail-builds'), 1, 'the job is scheduled');
select * from finish();
rollback;
