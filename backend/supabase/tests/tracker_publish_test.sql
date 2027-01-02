-- Source tracker, inspect and publish (decision 0005): the queue, the checks
-- on inspected files, the three modes, scan quota by origin, automatic
-- publishing and its limits, and withdrawing a version.
begin;
create extension if not exists pgtap with schema extensions;
select plan(58);

-- ---------------------------------------------------------------- access
select ok((select relrowsecurity from pg_class where oid = 'private.tracker_settings'::regclass)
  and (select relrowsecurity from pg_class where oid = 'private.tracker_inspections'::regclass)
  and (select relrowsecurity from pg_class where oid = 'private.tracker_publishes'::regclass)
  and (select relrowsecurity from pg_class where oid = 'private.version_withdrawals'::regclass),
  'the tracker''s tables have row level security');
select ok(not has_table_privilege('authenticated', 'private.tracker_settings', 'select')
  and not has_table_privilege('authenticated', 'private.tracker_settings', 'update'), 'clients cannot see or change the settings');
select is((select row(autopublish, tracker_user_id)::text from private.tracker_settings), '(f,)',
  'by default: no automatic publishing and no tracker account (dry run)');
select ok(not has_function_privilege('authenticated', 'public.claim_tracker_inspection()', 'execute')
  and not has_function_privilege('authenticated', 'public.record_tracker_inspection(bigint, jsonb, text, boolean)', 'execute')
  and not has_function_privilege('authenticated', 'public.take_scan_quota_for(uuid, integer)', 'execute')
  and not has_function_privilege('authenticated', 'public.publish_tracked_versions()', 'execute'),
  'clients cannot run the tracker');
select ok(has_function_privilege('service_role', 'public.claim_tracker_inspection()', 'execute')
  and has_function_privilege('service_role', 'public.record_tracker_inspection(bigint, jsonb, text, boolean)', 'execute'),
  'the service role can');
select ok(not has_function_privilege('service_role', 'private.withdraw_version(uuid, text)', 'execute')
  and not has_function_privilege('authenticated', 'private.withdraw_version(uuid, text)', 'execute'),
  'withdrawing a version is owner SQL only');
select is((select count(*)::int from cron.job where jobname in ('freesail-tracker-inspect', 'freesail-tracker-publish')), 2,
  'the inspect and publish jobs are scheduled');

-- ---------------------------------------------------------------- test apps
update public.app_sources set enabled = false;
insert into auth.users (id) values (md5('tracker-account')::uuid), (md5('tracker-poster')::uuid);
create temp table t (k text primary key, app uuid, ver uuid, src uuid, cert text);
-- A live app with one live version (code 10) and a GitHub source.
create function pg_temp.app(key text) returns void language plpgsql as $$
declare a uuid; v uuid; c text := md5(key) || md5(key); begin
  insert into public.apps (package_name, cert_sha256, name, developer_name, source_type, status)
  values ('org.pub.' || key, c, 'Pub ' || key, 'Dev', 'github', 'draft') returning id into a;
  insert into public.versions (app_id, version_code, apk_url, file_sha256, cert_sha256,
    scan_status, scan_hits, scan_checked_at, scan_report_url, status)
  values (a, 10, 'https://github.com/o/' || key || '/releases/download/v1/app-1.apk', md5(key || 'f') || md5(key || 'f'), c,
    'clean', 0, now(), 'https://www.virustotal.com/gui/file/' || md5(key || 'f') || md5(key || 'f'), 'live')
  returning id into v;
  update public.apps set status = 'live' where id = a;
  delete from public.app_sources where app_id = a;   -- its own source instead (decision 0044)
  insert into public.app_sources (app_id, kind, locator, asset_name, last_seen) values (a, 'github_release', 'o/' || key, 'app-1.apk', 'v1');
  insert into t values (key, a, v, (select id from public.app_sources where app_id = a), c);
end $$;
-- An inspection for that app's source, as the detect stage would queue it.
create function pg_temp.queue(key text, hold text = null) returns bigint language sql as $$
  insert into private.tracker_inspections (source_id, apk_url, expected, hold)
  select src, 'https://github.com/o/' || key || '/releases/download/v2/app-2.apk', '{"tag":"v2","asset":"app-2.apk"}', hold from t where k = key
  on conflict (source_id) where status = 'queued' do update set hold = excluded.hold
  returning id $$;
create function pg_temp.facts(key text, code int, file text, cert text = null, pkg text = null) returns jsonb language sql as $$
  select jsonb_build_object('package_name', coalesce(pkg, 'org.pub.' || key), 'version_code', code, 'version_name', code::text,
    'min_sdk', 23, 'cert_sha256', coalesce(cert, (select t.cert from t where k = key)), 'file_sha256', md5(file) || md5(file),
    'file_size', 1000, 'label', 'Pub', 'permissions', '["android.permission.INTERNET"]'::jsonb,
    'icon', '{"base64":"AAAA"}'::jsonb) $$;
create function pg_temp.inspect(key text, f jsonb, hold text = null) returns text language sql as $$
  select public.record_tracker_inspection(pg_temp.queue(key, hold), f, null, false) $$;
create function pg_temp.last(key text) returns private.tracker_inspections language sql as $$
  select * from private.tracker_inspections where source_id = (select src from t where k = key) order by id desc limit 1 $$;
create function pg_temp.newest(key text) returns public.versions language sql as $$
  select * from public.versions where app_id = (select app from t where k = key) order by version_code desc limit 1 $$;

select pg_temp.app('a'); select pg_temp.app('b'); select pg_temp.app('c'); select pg_temp.app('d');
select pg_temp.app('e'); select pg_temp.app('f'); select pg_temp.app('g');

-- ---------------------------------------------------------------- queueing (record_source_check)
select public.record_source_check((select src from t where k = 'a'), 'v2', null, false, null,
  '{"tag":"v2","asset":"app-2.apk","apk_url":"https://github.com/o/a/releases/download/v2/app-2.apk"}', null);
select is((select apk_url || ' ' || status || ' ' || (expected ->> 'tag') from private.tracker_inspections
  where source_id = (select src from t where k = 'a')), 'https://github.com/o/a/releases/download/v2/app-2.apk queued v2',
  'a change with a file is queued for inspection');
select public.record_source_check((select src from t where k = 'a'), 'v3', null, false, null,
  '{"tag":"v3","apk_url":"https://github.com/o/a/releases/download/v3/app-3.apk"}', null);
select is((select string_agg(apk_url, ',') from private.tracker_inspections where source_id = (select src from t where k = 'a')),
  'https://github.com/o/a/releases/download/v3/app-3.apk', 'a newer change replaces the queued one');
select public.record_source_check((select src from t where k = 'a'), 'v3', null, false, null, '{}', null);
select is((select count(*)::int from private.tracker_inspections where source_id = (select src from t where k = 'a')), 1,
  'nothing new: nothing queued');
select public.record_source_check((select src from t where k = 'b'), 'v2', null, false, 'asset_renamed',
  '{"apk_url":"https://github.com/o/b/releases/download/v2/x.apk"}', null);
select is((select hold from private.tracker_inspections where source_id = (select src from t where k = 'b')), 'asset_renamed',
  'a held change is queued with its reason');
select public.record_source_check((select src from t where k = 'c'), 'v2', null, false, 'lower_version',
  '{"apk_url":"https://f-droid.org/repo/org.pub.c_9.apk"}', null);
select public.record_source_check((select src from t where k = 'd'), 'v2', null, false, 'asset_ambiguous', '{"tag":"v2"}', null);
select is((select count(*)::int from private.tracker_inspections where source_id in (select src from t where k in ('c', 'd'))), 0,
  'a lower version or no file to fetch: nothing queued');
update public.app_sources set kind = 'url_rolling', locator = 'https://example.org/e.apk', last_seen = null
where id = (select src from t where k = 'e');
select public.record_source_check((select src from t where k = 'e'), null, null, false, null, '{}', null);
select is((select apk_url from private.tracker_inspections where source_id = (select src from t where k = 'e')),
  'https://example.org/e.apk', 'a latest-only link with nothing to compare is queued (download and hash)');
delete from private.tracker_inspections;

-- ---------------------------------------------------------------- claiming
select pg_temp.queue('a');
select set_eq('select app_id from public.claim_tracker_inspection()', 'select app from t where k = ''a''', 'one inspection is claimed');
select ok((select attempts = 1 and next_attempt_at > now() + interval '29 minutes' from pg_temp.last('a')), 'and leased for 30 minutes');
select is((select count(*)::int from public.claim_tracker_inspection()), 0, 'a leased inspection is not claimed twice');
update private.tracker_inspections set attempts = 5, next_attempt_at = now() where source_id = (select src from t where k = 'a');
select is((select count(*)::int from public.claim_tracker_inspection()), 0, 'after 5 attempts it is not claimed again');
select is(((pg_temp.last('a')).status, (pg_temp.last('a')).decision), ('failed'::text, 'failed'::text), 'it is given up');

-- ---------------------------------------------------------------- inspection decisions (dry run: no tracker account)
select is(public.record_tracker_inspection(pg_temp.queue('a'), null, 'worker:timeout', false), 'retry', 'a timeout is retried');
select is(((pg_temp.last('a')).status, (pg_temp.last('a')).error), ('queued'::text, 'worker:timeout'::text), 'and stays queued');
select is(public.record_tracker_inspection(pg_temp.queue('a'), null, 'worker:multiple_signers', true), 'refused',
  'a file the worker refuses is not retried');
select is(public.record_tracker_inspection(pg_temp.queue('a'), '{"file_sha256":"nope","version_code":2}', null, false), 'refused',
  'facts that are not well formed are refused');
select is((pg_temp.last('a')).error, 'bad_facts', 'as bad facts');
select is(pg_temp.inspect('a', pg_temp.facts('a', 11, 'af')), 'known_file', 'the file already listed: nothing to do');
select is(pg_temp.inspect('a', pg_temp.facts('a', 11, 'x1', null, 'org.other.app')), 'wrong_package', 'another package is refused');
select is(pg_temp.inspect('a', pg_temp.facts('a', 11, 'x2', repeat('9', 64))), 'wrong_signer', 'another signer is refused');
select is(pg_temp.inspect('a', pg_temp.facts('a', 10, 'x3')), 'not_newer', 'the same or a lower version code is not an update');
select is(pg_temp.inspect('a', pg_temp.facts('a', 11, 'x4')), 'would_create', 'without a tracker account it is only logged');
select is((pg_temp.newest('a')).version_code, 10::bigint, 'and nothing is created');
select is((pg_temp.last('a')).facts ? 'icon', false, 'images from the worker are not kept');
select is((select asset_name from public.app_sources where id = (select src from t where k = 'a')), 'app-2.apk',
  'the tracked file name moves on with the release');
select throws_ok(format('select public.record_tracker_inspection(%s, null, null, false)', (pg_temp.last('a')).id),
  'P0002', 'inspection_not_found', 'a finished inspection cannot be recorded again');

-- ---------------------------------------------------------------- with the tracker account: review queue
update private.tracker_settings set tracker_user_id = md5('tracker-account')::uuid;
select is(pg_temp.inspect('a', pg_temp.facts('a', 11, 'x5')), 'created', 'with the tracker account a version is created');
select is(((pg_temp.newest('a')).version_code, (pg_temp.newest('a')).status::text, (pg_temp.newest('a')).scan_status::text,
  (pg_temp.newest('a')).apk_url), (11::bigint, 'review'::text, 'pending'::text, 'https://github.com/o/a/releases/download/v2/app-2.apk'::text),
  'in review, waiting for its scan, at the pinned link');
select is((select row(user_id = md5('tracker-account')::uuid, kind, status, review_reasons)::text from public.posts
  where version_id = (pg_temp.newest('a')).id), '(t,update,review,"{tracker_update,malware_scan_pending}")',
  'as an update post from the tracker account');
select is((pg_temp.last('a')).version_id, (pg_temp.newest('a')).id, 'the inspection points at it');
select is(pg_temp.inspect('b', pg_temp.facts('b', 11, 'y1'), 'asset_renamed'), 'created', 'a held change is created too');
select ok((select 'tracker_hold:asset_renamed' = any(review_reasons) from public.posts where version_id = (pg_temp.newest('b')).id),
  'with the reason it was held');

-- ---------------------------------------------------------------- scan quota by origin
insert into private.scan_usage (day, used) values ((now() at time zone 'utc')::date, 300)
on conflict (day) do update set used = 300;
select is(public.take_scan_quota_for((pg_temp.newest('a')).id, 1), false, 'the tracker''s share (300) is used up');
select is(public.take_scan_quota_for((select ver from t where k = 'a'), 1), true, 'user posts still have their reserve');
-- A user's post waiting for its scan is claimed although a tracker version comes first.
select set_config('test.user_post', (public.create_draft(md5('tracker-poster')::uuid, jsonb_build_object(
  'package_name', 'org.pub.user', 'cert_sha256', repeat('ab', 32), 'file_sha256', repeat('cd', 32), 'file_size', 1000,
  'version_code', 1, 'version_name', '1', 'min_sdk', 23, 'apk_url', 'https://example.org/u.apk', 'apk_label', 'U',
  'permissions', '[]'::jsonb, 'scan_status', 'pending', 'name', 'User Test App', 'description', 'x', 'tags', '[]'::jsonb,
  'developer_name', 'Dev', 'preview_urls', '[]'::jsonb, 'is_adult', false, 'source_type', 'apk_url',
  'source_url', 'https://example.org', 'review_reasons', '[]'::jsonb)) ->> 'version_id'), true);
-- Only these are due: the two tracker versions (first in line) and the user's post.
update public.versions set scan_attempts = 8 where scan_status = 'pending'
  and id not in ((pg_temp.newest('a')).id, (pg_temp.newest('b')).id, current_setting('test.user_post')::uuid);
update public.versions set scan_checked_at = null where id in ((pg_temp.newest('a')).id, (pg_temp.newest('b')).id);
update public.versions set scan_checked_at = now() - interval '1 hour' where id = current_setting('test.user_post')::uuid;
select is((select version_id from public.claim_scan()), current_setting('test.user_post')::uuid,
  'a full tracker share does not block user posts');
update private.scan_usage set used = 0;

-- ---------------------------------------------------------------- automatic publishing
select is(public.publish_tracked_versions(), 0, 'autopublish off: nothing is published');
update private.tracker_settings set autopublish = true;
select is(public.publish_tracked_versions(), 0, 'on, but the scan has not finished: nothing yet');
select public.record_scan((pg_temp.newest('a')).id, 'clean', 0);
select public.record_scan((pg_temp.newest('b')).id, 'clean', 0);
select is(public.publish_tracked_versions(), 1, 'a clean, eligible update is published (the held one is not)');
select is(((pg_temp.newest('a')).status::text, (select latest_version_id from public.apps where id = (select app from t where k = 'a'))),
  ('live'::text, (pg_temp.newest('a')).id), 'it is live and the app lists it');
select is((select status::text from public.posts where version_id = (pg_temp.newest('a')).id), 'live', 'its post is live');
select is((pg_temp.newest('b')).status::text, 'review', 'a held update stays in review for a person');
select is((select count(*)::int from private.tracker_publishes where app_id = (select app from t where k = 'a')), 1, 'the publish is logged');

-- At most one automatic publish per app per 24 hours.
select is(pg_temp.inspect('a', pg_temp.facts('a', 12, 'x6')), 'created', 'a second update the same day');
select public.record_scan((pg_temp.newest('a')).id, 'clean', 0);
select is(public.publish_tracked_versions(), 0, 'waits');
update private.tracker_publishes set published_at = now() - interval '25 hours';
select is(public.publish_tracked_versions(), 1, 'and is published after 24 hours');

-- Other conditions, each on its own.
select pg_temp.inspect('f', pg_temp.facts('f', 11, 'z1'));
select public.record_scan((pg_temp.newest('f')).id, 'unknown', 2);
select pg_temp.inspect('g', pg_temp.facts('g', 11, 'z2'));
select public.record_scan((pg_temp.newest('g')).id, 'clean', 0);
update public.app_sources set enabled = false where id = (select src from t where k = 'g');
select pg_temp.inspect('c', pg_temp.facts('c', 11, 'z3'));
select public.note_scan_unseen((pg_temp.newest('c')).id);
select public.record_scan((pg_temp.newest('c')).id, 'clean', 0);
select is(public.publish_tracked_versions(), 0, 'a few engines object, the source is off, or a new file has one clean check: none');
select is(((pg_temp.newest('f')).status::text, (pg_temp.newest('g')).status::text, (pg_temp.newest('c')).status::text),
  ('review'::text, 'review'::text, 'review'::text), 'all stay in review');
update private.tracker_settings set autopublish = false;

-- ---------------------------------------------------------------- withdrawing
select is(private.withdraw_version((pg_temp.newest('a')).id, 'bad build'),
  (select id from public.versions where app_id = (select app from t where k = 'a') and version_code = 11),
  'withdrawing the newest version lists the previous one again');
select is((select status::text from public.versions where app_id = (select app from t where k = 'a') and version_code = 12), 'removed',
  'the withdrawn version is removed');
select is((select reason from private.version_withdrawals order by id desc limit 1), 'bad build', 'with the reason logged');
select throws_ok(format('select private.withdraw_version(%L, %L)', (pg_temp.newest('b')).id, 'x'), 'P0002', 'live_version_not_found',
  'only a live version can be withdrawn');
select throws_ok(format('select private.withdraw_version(%L, %L)', (select ver from t where k = 'a'), ' '), '22023', 'reason_required',
  'a reason is required');

select * from finish();
rollback;
