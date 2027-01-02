-- Source tracker, detect stage (decision 0004): who may read and call what,
-- the seed rows, claiming, the dry-run outcome rules, and the recheck cooldown.
begin;
create extension if not exists pgtap with schema extensions;
select plan(57);

-- ---------------------------------------------------------------- access
select has_table('public', 'app_sources', 'app_sources exists');
select ok((select relrowsecurity from pg_class where oid = 'public.app_sources'::regclass), 'app_sources has row level security');
select ok((select relrowsecurity from pg_class where oid = 'private.source_checks'::regclass), 'the dry-run log has row level security');
select ok(not has_table_privilege('anon', 'public.app_sources', 'select'), 'anonymous clients cannot read sources');
select ok(not has_table_privilege('authenticated', 'public.app_sources', 'insert')
  and not has_table_privilege('authenticated', 'public.app_sources', 'update')
  and not has_table_privilege('authenticated', 'public.app_sources', 'delete'), 'signed-in clients cannot change sources');
select ok(not has_table_privilege('authenticated', 'private.source_checks', 'select'), 'signed-in clients cannot read the log');
select ok(not has_function_privilege('authenticated', 'public.claim_sources(integer)', 'execute')
  and not has_function_privilege('anon', 'public.claim_sources(integer)', 'execute'), 'only the service role claims sources');
select ok(not has_function_privilege('authenticated', 'public.record_source_check(uuid, text, text, boolean, text, jsonb, text)', 'execute'),
  'only the service role records checks');
select ok(has_function_privilege('service_role', 'public.claim_sources(integer)', 'execute')
  and has_function_privilege('service_role', 'public.record_source_check(uuid, text, text, boolean, text, jsonb, text)', 'execute'),
  'the service role can claim and record');
select ok(has_function_privilege('authenticated', 'public.report_source_changed(uuid)', 'execute')
  and not has_function_privilege('anon', 'public.report_source_changed(uuid)', 'execute'), 'signed-in TVs can ask for a recheck');
select ok(not has_function_privilege('authenticated', 'private.request_tracking()', 'execute'), 'clients cannot start the tracker');
select is((select schedule from cron.job where jobname = 'freesail-source-tracker'), '7,37 * * * *', 'the tracker runs every 30 minutes');

-- ---------------------------------------------------------------- seed rows
select is((select kind || ' ' || locator || ' ' || last_seen || ' ' || asset_name from public.app_sources s
  join public.apps a on a.id = s.app_id where a.package_name = 'com.v2ray.ang'),
  'github_release 2dust/v2rayNG 2.3.15 v2rayNG_2.3.15_arm64-v8a.apk', 'a GitHub release link: repo, listed tag and file');
select is((select kind || ' ' || locator || ' ' || last_seen from public.app_sources s
  join public.apps a on a.id = s.app_id where a.package_name = 'org.fdroid.fdroid'),
  'fdroid org.fdroid.fdroid 2000053', 'an F-Droid link: package and listed version code');
select is((select kind || ' ' || check_interval::text || ' ' || coalesce(last_seen, '-') from public.app_sources s
  join public.apps a on a.id = s.app_id where a.package_name = 'ar.tvplayer.tv'),
  'url_rolling 02:00:00 -', 'a latest-only link: HEAD every 2 hours, nothing seen yet');
select is((select count(*)::int from public.app_sources s join public.apps a on a.id = s.app_id
  where a.source_type not in ('apk_url', 'github')), 0, 'no source for any uploaded app');
select is((select count(*)::int from public.app_sources s join public.apps a on a.id = s.app_id
  where a.package_name in ('tv.emby.embyatv', 'org.videolan.vlc', 'org.xbmc.kodi') and s.kind = 'url_rolling'), 3, 'other versioned links are followed too (decision 0044)');

-- ---------------------------------------------------------------- test apps
-- Live apps of our own; the seeded sources are paused so claims are predictable.
update public.app_sources set enabled = false;
create temp table t (k text primary key, app uuid, ver uuid, src uuid);
create function pg_temp.app(key text, st public.listing_status, srct public.source_type) returns void language plpgsql as $$
declare a uuid; v uuid; begin
  insert into public.apps (package_name, cert_sha256, name, developer_name, source_type, status)
  values ('org.track.' || key, md5(key) || md5(key), 'Track ' || key, 'Dev', srct, 'draft') returning id into a;
  insert into public.versions (app_id, version_code, apk_url, file_sha256, cert_sha256,
    scan_status, scan_hits, scan_checked_at, scan_report_url, status)
  values (a, 1, 'https://example.org/' || key || '.apk', md5(key || 'f') || md5(key || 'f'), md5(key) || md5(key),
    'clean', 0, now(), 'https://www.virustotal.com/gui/file/' || md5(key || 'f') || md5(key || 'f'), 'live')
  returning id into v;
  update public.apps set status = st, latest_version_id = v where id = a;
  insert into t (k, app, ver) values (key, a, v);
end $$;
create function pg_temp.src(key text, kind text, locator text, seen text) returns void language sql as $$
  delete from public.app_sources where app_id = (select app from t where k = key);   -- its own source instead (decision 0044)
  insert into public.app_sources (app_id, kind, locator, last_seen) select app, kind, locator, seen from t where k = key;
  update t set src = (select id from public.app_sources where app_id = t.app) where k = key;
$$;
create function pg_temp.check(key text, seen text, etag text = null, nm boolean = false, hold text = null, err text = null)
returns text language sql as $$
  select public.record_source_check((select src from t where k = key), seen, etag, nm, hold, '{"tag":"x"}'::jsonb, err) $$;
create function pg_temp.s(key text) returns public.app_sources language sql as $$
  select * from public.app_sources where id = (select src from t where k = key) $$;
create function pg_temp.last_log(key text) returns private.source_checks language sql as $$
  select * from private.source_checks where source_id = (select src from t where k = key) order by id desc limit 1 $$;

select pg_temp.app('gh', 'live', 'github');      select pg_temp.src('gh', 'github_release', 'org/gh', 'v1');
select pg_temp.app('fd', 'live', 'apk_url');     select pg_temp.src('fd', 'fdroid', 'org.track.fd', '10');
select pg_temp.app('roll', 'live', 'apk_url');   select pg_temp.src('roll', 'url_rolling', 'https://example.org/roll.apk', null);
select pg_temp.app('hidden', 'removed', 'github'); select pg_temp.src('hidden', 'github_release', 'org/hidden', 'v1');
select pg_temp.app('off', 'live', 'github');     select pg_temp.src('off', 'github_release', 'org/off', 'v1');
update public.app_sources set enabled = false where id = (select src from t where k = 'off');
select pg_temp.app('later', 'live', 'github');   select pg_temp.src('later', 'github_release', 'org/later', 'v1');
update public.app_sources set next_check_at = now() + interval '1 hour' where id = (select src from t where k = 'later');
select pg_temp.app('none', 'live', 'apk_url');   delete from public.app_sources where app_id = (select app from t where k = 'none');
select pg_temp.app('up', 'live', 'upload');

select throws_ok(format($q$insert into public.app_sources (app_id, kind, locator) values (%L, 'url_rolling', 'https://example.org/a.apk')$q$,
  (select app from t where k = 'up')), '22023', 'source_not_trackable', 'an uploaded app cannot get a source');
select throws_ok(format($q$insert into public.app_sources (app_id, kind, locator) values (%L, 'github_release', 'a/b/c')$q$,
  (select app from t where k = 'none')), '23514', null, 'locators must have the shape of their kind');
select throws_ok(format($q$insert into public.app_sources (app_id, kind, locator) values (%L, 'url_rolling', 'http://example.org/a.apk')$q$,
  (select app from t where k = 'none')), '23514', null, 'latest-only links must be https');

-- ---------------------------------------------------------------- who can read
insert into auth.users (id) values (md5('app-sources-user')::uuid), (md5('app-sources-mod')::uuid);
update public.users set role = 'moderator' where id = md5('app-sources-mod')::uuid;
select set_config('test.user', json_build_object('role', 'authenticated', 'sub', md5('app-sources-user')::uuid)::text, true);
select set_config('test.mod', json_build_object('role', 'authenticated', 'sub', md5('app-sources-mod')::uuid)::text, true);
select set_config('test.ver', (select ver::text from t where k = 'gh'), true);
select set_config('test.ver_none', (select ver::text from t where k = 'none'), true);
select set_config('test.ver_off', (select ver::text from t where k = 'off'), true);
select set_config('test.ver_hidden', (select ver::text from t where k = 'hidden'), true);

set local role authenticated;
select set_config('request.jwt.claims', current_setting('test.user'), true);
select is((select count(*)::int from public.app_sources), 0, 'a signed-in user sees no sources');
select set_config('request.jwt.claims', current_setting('test.mod'), true);
select ok((select count(*) from public.app_sources) > 80, 'a moderator sees them all');
reset role;

-- ---------------------------------------------------------------- claiming
select set_config('request.jwt.claims', '{"role":"service_role"}', true);
select set_eq('select source_id from public.claim_sources(10)',
  'select src from t where k in (''gh'', ''fd'', ''roll'')', 'due, enabled sources of live apps are claimed');
select ok((select bool_and(next_check_at > now() + interval '19 minutes') from public.app_sources
  where id in (select src from t where k in ('gh', 'fd', 'roll'))), 'claimed sources are leased for 20 minutes');
select is((select count(*)::int from public.claim_sources(10)), 0, 'a leased source is not claimed twice');
update public.app_sources set next_check_at = now() - interval '1 minute' where id in (select src from t where k in ('gh', 'fd', 'roll'));
select is((select count(*)::int from public.claim_sources(2)), 2, 'the limit is respected');

-- ---------------------------------------------------------------- outcomes
select is(pg_temp.check('gh', 'v1'), 'unchanged', 'the same tag: unchanged');
select is((pg_temp.last_log('gh')).would, null, 'unchanged: nothing would happen');
select is(pg_temp.check('gh', 'v2', 'W/"e2"'), 'changed', 'a new tag: changed');
select is(((pg_temp.s('gh')).last_seen, (pg_temp.s('gh')).etag), ('v2'::text, 'W/"e2"'::text), 'the new tag and its ETag are remembered');
select is((pg_temp.last_log('gh')).would, 'inspect', 'a change would be inspected');
select is(pg_temp.check('gh', 'v3', null, false, 'asset_renamed'), 'changed', 'a change that needs a person');
select is(((pg_temp.last_log('gh')).would, (pg_temp.last_log('gh')).detail ->> 'hold', (pg_temp.last_log('gh')).detail ->> 'tag'),
  ('hold'::text, 'asset_renamed'::text, 'x'::text), 'would hold, with the reason and the details kept');
select is(pg_temp.check('gh', null, null, true), 'unchanged', 'GitHub''s 304: unchanged');
select is(((pg_temp.s('gh')).last_seen, (pg_temp.s('gh')).etag), ('v3'::text, 'W/"e2"'::text), 'and nothing remembered is lost');
select ok((pg_temp.s('gh')).next_check_at between now() + interval '5 hours 59 minutes' and now() + interval '6 hours 1 minute',
  'the next look is one interval away');

select is(pg_temp.check('roll', '"e" | Mon | 10'), 'baseline', 'the first value seen is a baseline');
select is((pg_temp.last_log('roll')).would, 'inspect', 'and the file is inspected: it may have changed since it was listed');
select is(pg_temp.check('roll', null), 'unknown', 'no validators: unknown');
select is((pg_temp.last_log('roll')).would, 'inspect', 'unknown would be inspected (download and hash)');
select ok((pg_temp.s('roll')).next_check_at >= now() + interval '23 hours 59 minutes', 'and is looked at again only daily');
select is((pg_temp.s('roll')).last_seen, '"e" | Mon | 10', 'unknown keeps the last value seen');

select is(pg_temp.check('fd', null, null, false, null, 'fdroid_http_500'), 'error', 'an error is recorded');
select is(((pg_temp.s('fd')).consecutive_failures, (pg_temp.s('fd')).last_error, (pg_temp.s('fd')).last_seen),
  (1, 'fdroid_http_500'::text, '10'::text), 'failures are counted and the last value seen is kept');
select pg_temp.check('fd', null, null, false, null, 'timeout');
select ok((pg_temp.s('fd')).next_check_at between now() + interval '11 hours 59 minutes' and now() + interval '12 hours 1 minute',
  'repeated failures back off (doubling)');
select is(pg_temp.check('fd', '11'), 'changed', 'success after failures');
select is(((pg_temp.s('fd')).consecutive_failures, (pg_temp.s('fd')).last_error), (0, null::text), 'clears the failure count');
select throws_ok($q$select public.record_source_check(gen_random_uuid(), 'x', null, false, null, null, null)$q$,
  'P0002', 'source_not_found', 'an unknown source is an error');

-- ---------------------------------------------------------------- recheck requests
set local role authenticated;
select set_config('request.jwt.claims', '{"role":"authenticated"}', true);
select throws_ok(format('select public.report_source_changed(%L)', current_setting('test.ver')), 'P0001', 'not_signed_in',
  'a recheck needs a signed-in account');
select set_config('request.jwt.claims', current_setting('test.user'), true);
select is(public.report_source_changed(current_setting('test.ver')::uuid), 'queued', 'a recheck is queued');
select is(public.report_source_changed(current_setting('test.ver')::uuid), 'cooldown', 'a second one within 10 minutes is not');
reset role;
select ok((pg_temp.s('gh')).next_check_at <= now(), 'the queued source is due at the next run');
update public.app_sources set recheck_requested_at = now() - interval '11 minutes' where id = (select src from t where k = 'gh');
set local role authenticated;
select set_config('request.jwt.claims', current_setting('test.mod'), true);
select is(public.report_source_changed(current_setting('test.ver')::uuid), 'queued', 'after 10 minutes anyone can ask again');
select is(public.report_source_changed(current_setting('test.ver_none')::uuid), 'not_tracked', 'an app without a source');
select is(public.report_source_changed(current_setting('test.ver_off')::uuid), 'not_tracked', 'an app whose source is off');
select throws_ok(format('select public.report_source_changed(%L)', current_setting('test.ver_hidden')), 'P0002', 'version_not_found',
  'a version that is not live');
reset role;

select lives_ok('select private.request_tracking()', 'without the Vault secrets the cron job does nothing');

select * from finish();
rollback;
