-- Starting the update tracker and publishing chosen updates (migration 20261230005000).
begin;
create extension if not exists pgtap with schema extensions;
select plan(19);
update public.app_sources set enabled = false;
delete from private.tracker_inspections;
create temp table t (k text primary key, app uuid, src uuid, cert text);
create function pg_temp.app(key text) returns void language plpgsql as $$
declare a uuid; c text := md5(key) || md5(key); begin
  insert into public.apps (package_name, cert_sha256, name, developer_name, source_type, status)
  values ('org.st.' || key, c, 'St ' || key, 'Dev', 'github', 'draft') returning id into a;
  insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256,
    scan_status, scan_hits, scan_checked_at, scan_report_url, status)
  values (a, 10, '1', 'https://example.org/' || key, md5(key || '1') || md5(key), c,
    'clean', 0, now(), 'https://www.virustotal.com/gui/file/' || md5(key || '1') || md5(key), 'live');
  update public.apps set status = 'live' where id = a;
  delete from public.app_sources where app_id = a;   -- its own source instead (decision 0044)
  insert into public.app_sources (app_id, kind, locator, asset_name, last_seen) values (a, 'github_release', 'st/' || key, 'a.apk', 'v1');
  insert into t values (key, a, (select id from public.app_sources where app_id = a), c);
end $$;
create function pg_temp.run(key text) returns text language sql as $$
  select public.record_tracker_inspection(
    (select id from private.tracker_inspections where source_id = (select src from t where k = key) and status = 'queued'),
    jsonb_build_object('package_name', 'org.st.' || key, 'version_code', 11, 'version_name', '2', 'min_sdk', 23,
      'cert_sha256', (select cert from t where k = key), 'file_sha256', md5(key || '2') || md5(key), 'file_size', 9, 'label', 'St'), null, false) $$;
create function pg_temp.live(key text) returns text language sql as $$
  select v.version_name from public.apps a join public.versions v on v.id = a.latest_version_id where a.id = (select app from t where k = key) $$;
select pg_temp.app('a'); select pg_temp.app('b'); select pg_temp.app('c');

-- The dry run finds two updates.
update private.tracker_settings set tracker_user_id = null, autopublish = false;
insert into private.tracker_inspections (source_id, apk_url) select src, 'https://github.com/st/x/releases/download/v2/a.apk' from t where k in ('a', 'b');
select is(pg_temp.run('a') || pg_temp.run('b'), 'would_createwould_create', 'dry run');

select ok(not has_function_privilege('service_role', 'private.start_tracker()', 'execute')
  and not has_function_privilege('authenticated', 'private.publish_tracked(text[])', 'execute'), 'owner SQL only');
select is(private.start_tracker(), 2, 'both are queued again');
select is(private.start_tracker(), 0, 'once');
select is((select autopublish from private.tracker_settings), false, 'nothing publishes itself');
select is((select display_name || ' ' || role from public.users where id = private.tracker_user()), 'FreeSail updates user', 'an ordinary account');
select ok((select email is null and encrypted_password is null from auth.users where id = private.tracker_user())
  and not exists (select 1 from auth.identities where user_id = private.tracker_user()), 'that nobody can sign in to');
select is(pg_temp.run('a') || pg_temp.run('b'), 'createdcreated', 'now they wait in review');
select is(public.publish_tracked_versions(), 0, 'the job leaves them there');

select is((select count(*)::int from private.publish_tracked('{org.st.a}')), 0, 'not before the scan');
select public.record_scan(id, 'clean', 0) from public.versions where app_id in (select app from t) and status = 'review';
select results_eq($$ select * from private.publish_tracked('{org.st.a,org.st.c}') $$, $$ values ('org.st.a'::text, '2'::text) $$, 'the chosen one');
select is(pg_temp.live('a'), '2', 'is live');
select is(pg_temp.live('b'), '1', 'the other waits');
update public.versions set scan_status = 'unknown' where app_id = (select app from t where k = 'b') and status = 'review';
select is((select count(*)::int from private.publish_tracked('{org.st.b}')), 0, 'not when an engine objects');
update public.versions set scan_status = 'clean' where app_id = (select app from t where k = 'b') and status = 'review';
update public.posts set review_reasons = review_reasons || 'tracker_hold:asset_renamed'::text where app_id = (select app from t where k = 'b');
select is((select count(*)::int from private.publish_tracked('{org.st.b}')), 0, 'nor when it was held');
select is(private.start_tracker(), 0, 'and nothing is queued twice');

-- A live file that was new to VirusTotal gets its second check.
update public.versions set scan_status = 'clean', scan_unseen = true, scan_checked_at = now() - interval '61 minutes' where app_id = (select app from t where k = 'c');
insert into private.scan_results (version_id, status, hits, checked_at)
select id, 'clean', 0, now() - interval '61 minutes' from public.versions where app_id = (select app from t where k = 'c');
create function pg_temp.due() returns boolean language sql as $$ select private.scan_due(v) from public.versions v where app_id = (select app from t where k = 'c') $$;
select ok(pg_temp.due(), 'due an hour after the first');
insert into private.scan_results (version_id, status, hits, checked_at) select id, 'clean', 0, now() from public.versions where app_id = (select app from t where k = 'c');
select ok(not pg_temp.due(), 'done after two clean results');
update public.versions set scan_unseen = false where app_id = (select app from t where k = 'c');
select ok(not pg_temp.due(), 'files VirusTotal knew need one');
select * from finish();
rollback;
