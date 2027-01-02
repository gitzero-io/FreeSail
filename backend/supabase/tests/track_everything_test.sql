-- Updates for everything in the catalog (decision 0044, migration 20270101004000).
begin;
create extension if not exists pgtap with schema extensions;
select plan(64);
delete from private.file_updates; delete from private.download_checks; delete from private.tracker_inspections;
update public.downloads set status = 'removed' where status = 'live';   -- only the entries below
update public.app_sources set enabled = false;
insert into auth.users (id) values ('00000000-0000-0000-0000-00000000ee01'), ('00000000-0000-0000-0000-00000000ee02');
update public.users set role = 'moderator' where id = '00000000-0000-0000-0000-00000000ee01';
select private.start_tracker();
create function pg_temp.h(k text) returns text language sql as $$ select md5(k) || md5(k || 'x') $$;
create function pg_temp.app(key text, url text, src public.source_type default 'apk_url', usr uuid default null) returns uuid language plpgsql as $$
declare a uuid; begin
  insert into public.apps (package_name, cert_sha256, name, developer_name, owner_id, source_type, status)
  values ('org.te.' || key, pg_temp.h(key), 'Te ' || key, 'Dev', usr, src, 'draft') returning id into a;
  insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, permissions, scan_status, scan_hits, scan_checked_at, scan_report_url, status)
  values (a, 10, '1.0', url, pg_temp.h(key), pg_temp.h(key), '{android.permission.INTERNET}', 'clean', 0, now(), 'https://www.virustotal.com/gui/file/' || pg_temp.h(key), 'live');
  update public.apps set status = 'live' where id = a;
  return a;
end $$;
create function pg_temp.id(key text) returns uuid language sql as $$ select id from public.apps where name = 'Te ' || key $$;
create function pg_temp.src(key text) returns text language sql as $$
  select string_agg(concat_ws(' ', kind, locator, last_seen), '; ') from public.app_sources where app_id = pg_temp.id(key) $$;

-- ---- Every Android app
select pg_temp.app('gh', 'https://github.com/dev/a/releases/download/v1/a.apk', 'github');
select is(pg_temp.src('gh'), 'github_release dev/a v1', 'an app FreeSail added is followed on GitHub');
select pg_temp.app('fd', 'https://f-droid.org/repo/org.te.fd_10.apk');
select is(pg_temp.src('fd'), 'fdroid org.te.fd 10', 'on F-Droid');
select pg_temp.app('site', 'https://example.org/app-1.0.apk');
select is(pg_temp.src('site'), 'url_rolling https://example.org/app-1.0.apk', 'and anywhere else by its link');
select pg_temp.app('up', 'https://example.org/up.apk', 'upload');
select is(pg_temp.src('up'), null, 'uploads never are');
select is((select count(*)::int from public.apps a where a.status = 'live' and a.source_type in ('apk_url', 'github') and a.latest_version_id is not null
  and not exists (select 1 from public.app_sources s where s.app_id = a.id)), 0, 'no live app is left out');

select public.record_source_check((select id from public.app_sources where app_id = pg_temp.id('site')), '1.0', null, false, null,
  '{"version":"1.0","apk_url":"https://example.org/app-1.0.apk"}', null);
select is((select count(*)::int from private.tracker_inspections), 0, 'the site names the listed version: nothing to fetch');
update public.app_sources set last_seen = null where app_id = pg_temp.id('site');
select public.record_source_check((select id from public.app_sources where app_id = pg_temp.id('site')), '1.1', null, false, null,
  '{"version":"1.1","apk_url":"https://example.org/app-1.1.apk"}', null);
select is((select apk_url from private.tracker_inspections where status = 'queued'), 'https://example.org/app-1.1.apk', 'a newer one on the first look is fetched');
insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, scan_status, scan_hits, scan_checked_at, scan_report_url, status)
values (pg_temp.id('site'), 11, '1.1', 'https://other.example/b.apk', pg_temp.h('site2'), pg_temp.h('site'), 'clean', 0, now(), 'https://www.virustotal.com/gui/file/' || pg_temp.h('site2'), 'live');
select is((select locator from public.app_sources where app_id = pg_temp.id('site')), 'https://other.example/b.apk', 'a link changed by hand is followed from then on');

select is((select count(*)::int from public.app_source(pg_temp.id('site'))), 1, 'the TV may say where new versions come from');
update public.app_sources set locator = 'https://pixeldrain.com/api/filesystem/x' where app_id = pg_temp.id('site');
select is((select count(*)::int from public.app_source(pg_temp.id('site'))), 0, 'but never that a fixed link leads to the latest version');

-- ---- Files for other systems
create function pg_temp.dl(key text, plat public.platform, k public.download_kind, link text, a text, f text) returns uuid language sql as $$
  insert into public.downloads (app_id, platform, kind, url, version_name, arch, format, file_sha256, file_size, scan_status, status)
  values (pg_temp.id(key), plat, k, link, case when k = 'file' then '1.0' end, a, f, case when k = 'file' then pg_temp.h(link) end, case when k = 'file' then 100 end, 'clean', 'live') returning id $$;
create temp table d as select
  pg_temp.dl('gh', 'windows', 'file', 'https://github.com/dev/a/releases/download/v1/a-x64.exe', 'x64', 'exe') as exe,
  pg_temp.dl('gh', 'macos', 'file', 'https://github.com/dev/a/releases/download/v1/a.dmg', 'universal', 'dmg') as dmg,
  pg_temp.dl('gh', 'ios', 'store', 'https://apps.apple.com/app/id5', null, null) as ios;
create function pg_temp.facts(sha text, fmt text default 'exe', a text default 'x64', plat text default 'windows') returns jsonb language sql as $$
  select jsonb_build_object('file_sha256', pg_temp.h(sha), 'file_size', 200, 'format', fmt, 'arch', a, 'platform', plat) $$;

select is((select count(*)::int from public.claim_download_checks(20)), 3, 'every live entry is looked at');
select is((select count(*)::int from public.claim_download_checks(20)), 0, 'once at a time');
select is(public.record_download_check((select dmg from d), '1', null, null, null), 'ok', 'nothing new');
select is(public.record_download_check((select ios from d), null, null, null, 'gone_from_store'), 'error', 'a page that is gone is an error');
select ok((select next_at > now() + interval '5 hours' from private.download_checks where download_id = (select dmg from d)), 'files again in 6 hours');
select is(public.record_download_check((select ios from d), '3', 'https://example.org/x', null, null), 'ok', 'a store page never gets a file');
select is(public.record_download_check((select exe from d), '2', 'https://github.com/dev/a/releases/download/v2/a-x64.exe', null, null), 'found', 'a newer file is found');
select is(public.record_download_check((select exe from d), '2', 'https://github.com/dev/a/releases/download/v2/a-x64.exe', null, null), 'ok', 'once');
select is(public.record_download_check((select exe from d), '3', 'https://github.com/dev/a/releases/download/v3/a-x64.exe', null, null), 'found', 'then a newer one still');
select is((select string_agg(version_name || ' ' || status, ', ' order by version_name) from private.file_updates), '2 replaced, 3 queued', 'which takes the place of the unread one');

select is((select url from public.claim_file_read()), 'https://github.com/dev/a/releases/download/v3/a-x64.exe', 'it is read');
create function pg_temp.u(v text) returns uuid language sql as $$ select id from private.file_updates where version_name = v and url like '%.exe' $$;
select is(public.record_file_read(pg_temp.u('3'), null, 'worker:busy', false), 'retry', 'a busy worker: again later');
select is(public.record_file_read(pg_temp.u('3'), pg_temp.facts('v3', 'exe', 'x86'), null, false), 'waiting', 'a 32-bit installer of a 64-bit program is fine');
select is((select hold from private.file_updates where id = pg_temp.u('3')), null, 'and not held');
select results_eq($$ select n.status::text, n.scan_status::text, n.arch, n.version_name from public.downloads n join private.file_updates u on u.new_id = n.id where u.id = pg_temp.u('3') $$,
  $$ values ('draft', 'pending', 'x64', '3') $$, 'it is a draft to be scanned');
select ok(private.download_scan_due(n), 'the scan job takes it') from public.downloads n join private.file_updates u on u.new_id = n.id where u.version_name = '3';
update public.apps set owner_id = '00000000-0000-0000-0000-00000000ee02' where id = pg_temp.id('gh');
select ok(private.download_scan_due(n), 'also when the app has an owner') from public.downloads n join private.file_updates u on u.new_id = n.id where u.version_name = '3';

set local role anon;
select is((select count(*)::int from public.downloads where version_name = '3'), 0, 'nobody sees it yet');
reset role;

-- Refused files
select public.record_download_check((select dmg from d), '2', 'https://github.com/dev/a/releases/download/v2/a.dmg', null, null);
select is(public.record_file_read((select id from private.file_updates where url like '%v2/a.dmg'), pg_temp.facts('m2', 'zip', null, 'macos'), null, false), 'wrong_type', 'another type of file is refused');
select public.record_download_check((select dmg from d), '3', 'https://github.com/dev/a/releases/download/v3/a.dmg', null, null);
select is(public.record_file_read((select id from private.file_updates where url like '%v3/a.dmg'), pg_temp.facts('v3', 'dmg', null, 'macos'), null, false), 'known_file', 'so is a file FreeSail has');

-- ---- Who decides
create function pg_temp.as(who text) returns void language sql as $$ select set_config('request.jwt.claims', case when who is null then '' else json_build_object('sub', '00000000-0000-0000-0000-00000000' || who, 'role', 'authenticated')::text end, true) $$;
grant select on d to authenticated;
select pg_temp.as('ee02');
select throws_ok($$ select public.update_center() $$, 'P0001', 'not_allowed', 'the page is for moderators');
select throws_ok($$ select * from public.publish_updates('{}', array[pg_temp.u('3')]) $$, 'P0001', 'not_allowed', 'so is publishing');
select throws_ok($$ select public.skip_updates('{}', array[pg_temp.u('3')]) $$, 'P0001', 'not_allowed', 'and skipping');
select throws_ok($$ select public.check_app_now(pg_temp.id('gh')) $$, 'P0001', 'not_allowed', 'and asking again');
select ok(not has_function_privilege('anon', f, 'execute'), f || ' is closed to visitors')
from unnest(array['public.update_center()', 'public.publish_updates(uuid[],uuid[])', 'public.skip_updates(uuid[],uuid[])', 'public.check_app_now(uuid)']) f;
select ok(not has_function_privilege('authenticated', f, 'execute'), f || ' is for the service')
from unnest(array['public.claim_download_checks(integer)', 'public.record_download_check(uuid,text,text,text,text)', 'public.claim_file_read()', 'public.record_file_read(uuid,jsonb,text,boolean)']) f;

select pg_temp.as('ee01');
create function pg_temp.w(v text) returns jsonb language sql as $$ select x from jsonb_array_elements(public.update_center() -> 'waiting') x where x ->> 'version' = v $$;
select is(pg_temp.w('3') ->> 'scan', 'wait', 'listed, not scanned yet');
select is((select count(*)::int from public.publish_updates('{}', array[pg_temp.u('3')])), 0, 'not before the scan');
update public.downloads set scan_status = 'unknown', scan_hits = 1 where version_name = '3';
select is((select count(*)::int from public.publish_updates('{}', array[pg_temp.u('3')])), 0, 'not when an engine objects');
update public.downloads set scan_status = 'clean', scan_hits = 0, scan_unseen = true where version_name = '3';
select is(pg_temp.w('3') ->> 'scan', 'wait_second_check', 'a file new to VirusTotal needs two clean results');
select is((select count(*)::int from public.publish_updates('{}', array[pg_temp.u('3')])), 0, 'not before the second');
update public.downloads set scan_unseen = false where version_name = '3';
select results_eq($$ select * from public.publish_updates('{}', array[pg_temp.u('3')]) $$, $$ values ('Te gh', '3') $$, 'clean: it goes live');
select results_eq($$ select version_name, status::text from public.downloads where app_id = pg_temp.id('gh') and format = 'exe' order by 1 $$,
  $$ values ('1.0', 'removed'), ('3', 'live') $$, 'in the place of the old one');
select is((select decided_by from private.file_updates where id = pg_temp.u('3')), '00000000-0000-0000-0000-00000000ee01'::uuid, 'who decided is kept');
select is((select count(*)::int from public.claim_download_checks(20)), 1, 'the new file is watched from now on');

-- ---- Android on the same page
create function pg_temp.upd(key text, code int, ver text, perms text[] default '{android.permission.INTERNET}', held text default null) returns uuid language plpgsql as $$
declare v uuid; h text := pg_temp.h(key || ver); begin
  insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, permissions, scan_status, scan_hits, scan_checked_at, scan_report_url, status)
  values (pg_temp.id(key), code, ver, 'https://example.org/' || ver, h, pg_temp.h(key), perms, 'clean', 0, now(), 'https://www.virustotal.com/gui/file/' || h, 'review') returning id into v;
  insert into public.posts (user_id, app_id, version_id, kind, status, review_reasons)
  values (private.tracker_user(), pg_temp.id(key), v, 'update', 'review', array['tracker_update'] || case when held is null then '{}'::text[] else array[held] end);
  return v;
end $$;
create temp table v as select pg_temp.upd('fd', 11, 'f11') as f11, pg_temp.upd('fd', 12, 'f12', '{android.permission.INTERNET,android.permission.RECORD_AUDIO}', 'tracker_hold:asset_renamed') as f12,
  pg_temp.upd('fd', 13, 'f13', held => 'scanner_hits:1') as f13;
select is(pg_temp.w('f12') -> 'new_permissions', '["android.permission.RECORD_AUDIO"]', 'a new permission is shown');
select is(pg_temp.w('f12') -> 'holds', '["tracker_hold:asset_renamed"]', 'and why it was held');
select is((select count(*)::int from public.publish_updates(array[(select f13 from v)], '{}')), 0, 'engine hits are not overruled here');
select results_eq($$ select * from public.publish_updates(array[(select f12 from v)], '{}') $$, $$ values ('Te fd', 'f12') $$, 'a held one may pass, picked by a person');
select is((select status::text from public.versions where id = (select f11 from v)), 'rejected', 'the older one goes');
select is(public.skip_updates(array[(select f13 from v)], '{}'), 1, 'skipped');
select is(pg_temp.w('f13'), null, 'and gone from the page');

-- ---- Problems, and what a person has to look up
update public.app_sources set consecutive_failures = 3, last_error = 'github_no_release', enabled = true where app_id = pg_temp.id('gh');
update private.download_checks set note = 'file_missing_in_release' where download_id = (select dmg from d);
select bag_has($$ select x ->> 'name' n, x ->> 'platform' p, x ->> 'problem' w from jsonb_array_elements(public.update_center() -> 'problems') x $$,
  $$ values ('Te gh', 'android', 'github_no_release'), ('Te gh', 'macos', 'file_missing_in_release') $$, 'problems are listed');
select ok(private.link_is_fixed('https://flujjotv.app/flujotv-8121.apk', '8.12.1') and private.link_is_fixed('https://pixeldrain.com/api/filesystem/x', '1')
  and not private.link_is_fixed('https://files.tivimate.com/tivimate.apk', '6.0.0') and not private.link_is_fixed('https://v13.example/app.apk', '1.3'), 'which links can''t show a new version');
select ok(public.update_center() -> 'by_hand' @> jsonb_build_array(jsonb_build_object('name', 'Te up')), 'uploads are looked up by hand');
select ok(not public.update_center() -> 'by_hand' @> '[{"name":"Te site"}]', 'a fixed link isn''t there before its first look');
update public.app_sources set last_checked_at = now(), enabled = true where app_id = pg_temp.id('site');
delete from private.source_checks where source_id = (select id from public.app_sources where app_id = pg_temp.id('site'));
select ok(public.update_center() -> 'by_hand' @> '[{"name":"Te site"}]', 'and is after it');
update private.download_checks set next_at = now() + interval '1 day';
select public.check_app_now(pg_temp.id('gh'));
select is((select count(*)::int from private.download_checks_due()), 3, 'asked again now');
select * from finish();
rollback;
