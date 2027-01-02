-- Posted apps are followed for new versions (migration 20261231011000, issue #60).
begin;
create extension if not exists pgtap with schema extensions;
select plan(10);
insert into auth.users (id) values ('00000000-0000-0000-0000-00000000fa01');
-- Goes live the way a post does: the version first, then the app.
create function pg_temp.app(key text, url text, src public.source_type, usr uuid default '00000000-0000-0000-0000-00000000fa01', st public.listing_status default 'live')
returns uuid language plpgsql as $$
declare a uuid; c text := md5(key) || md5(key); begin
  insert into public.apps (package_name, cert_sha256, name, developer_name, owner_id, source_type, status)
  values ('org.fo.' || key, c, 'Fo ' || key, 'Dev', usr, src, 'draft') returning id into a;
  insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256,
    scan_status, scan_hits, scan_checked_at, scan_report_url, status)
  values (a, 10, '1', url, c, c, 'clean', 0, now(), 'https://www.virustotal.com/gui/file/' || c, 'live');
  update public.apps set status = st where id = a;
  return a;
end $$;
create function pg_temp.src(key text) returns text language sql as $$
  select string_agg(concat_ws(' ', s.kind, s.locator, s.last_seen, s.asset_name), '; ') from public.app_sources s
  join public.apps a on a.id = s.app_id where a.package_name = 'org.fo.' || key $$;

select pg_temp.app('gh', 'https://github.com/dev/tv-app/releases/download/v1.1.9/tv-1.1.9.apk', 'github');
select is(pg_temp.src('gh'), 'github_release dev/tv-app v1.1.9 tv-1.1.9.apk', 'a posted GitHub app is followed');
select pg_temp.app('link', 'https://github.com/dev/link/releases/download/v2/a.apk', 'apk_url');
select is(pg_temp.src('link'), 'github_release dev/link v2 a.apk', 'also when posted as a link');
select pg_temp.app('fd', 'https://f-droid.org/repo/org.fo.fd_12.apk', 'apk_url');
select is(pg_temp.src('fd'), 'fdroid org.fo.fd 12', 'an F-Droid app too');
select pg_temp.app('fdother', 'https://f-droid.org/repo/org.somebody.else_12.apk', 'apk_url');
select is(pg_temp.src('fdother'), 'url_rolling https://f-droid.org/repo/org.somebody.else_12.apk', 'another app''s F-Droid page isn''t, only the file');
select pg_temp.app('site', 'https://example.org/app.apk', 'apk_url');
select is(pg_temp.src('site'), 'url_rolling https://example.org/app.apk', 'other links by the file (decision 0044)');
select pg_temp.app('up', 'https://github.com/dev/up/releases/download/v1/a.apk', 'upload');
select is(pg_temp.src('up'), null, 'nor do uploads');
select pg_temp.app('ours', 'https://github.com/dev/ours/releases/download/v1/a.apk', 'github', null);
select is(pg_temp.src('ours'), 'github_release dev/ours v1 a.apk', 'apps FreeSail added too (decision 0044)');
select pg_temp.app('wait', 'https://github.com/dev/wait/releases/download/v1/a.apk', 'github', st => 'review');
select is(pg_temp.src('wait'), null, 'not while in review');

update public.app_sources set enabled = false where app_id = (select id from public.apps where package_name = 'org.fo.gh');
update public.apps set status = 'review' where package_name = 'org.fo.gh';
update public.apps set status = 'live' where package_name = 'org.fo.gh';
select is((select array_agg(enabled) from public.app_sources where app_id = (select id from public.apps where package_name = 'org.fo.gh')),
  array[false], 'switched off stays off');
select ok(not has_function_privilege('authenticated', 'private.follow_app(uuid)', 'execute'), 'nobody can call it');
select * from finish();
rollback;
