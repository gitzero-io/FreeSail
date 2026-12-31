-- Automatic screenshots (migration 20261231010000, decision 0037).
begin;
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select plan(14);

update public.apps set status = 'removed' where status = 'live';
create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('as-' || k)::uuid $$;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, source_url, preview_urls)
select pg_temp.app(k), 'org.shots.' || k, repeat('d', 64), k, 'Dev', 'apk_url', 'live', k = 'adult', u, case when k = 'has' then '{https://example.org/mine.png}'::text[] else '{}' end
from (values ('plain', 'https://github.com/me/plain'), ('git', 'https://github.com/me/dotted.app.git'), ('has', 'https://github.com/me/has'), ('adult', 'https://github.com/me/adult'),
  ('twin1', 'https://github.com/me/both'), ('twin2', 'https://github.com/Me/Both/tree/main/two'), ('elsewhere', 'https://example.org/app'), ('release', 'https://example.org/site')) x (k, u);
insert into public.versions (id, app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status)
values (md5('as-v')::uuid, pg_temp.app('release'), 1, '1', 'https://github.com/me/release/releases/download/v1/a.apk', repeat('e', 64), repeat('d', 64), 'live');
update public.apps set latest_version_id = md5('as-v')::uuid where id = pg_temp.app('release');

select results_eq($$ select repo from private.screenshot_candidates() order by 1 $$, $$ values ('me/dotted.app'), ('me/plain'), ('me/release') $$,
  'apps without pictures whose own repository is known; nothing 18+, and nothing shared by two apps');
select is((select count(*) from public.claim_screenshots(10)), 3::bigint, 'they are handed out');
select is((select count(*) from public.claim_screenshots(10)), 0::bigint, 'once');

create function pg_temp.raw(f text) returns text language sql immutable as $$ select 'https://raw.githubusercontent.com/me/plain/' || repeat('a', 40) || '/' || f $$;
create function pg_temp.shots(k text) returns text[] language sql as $$ select preview_urls from public.apps where id = pg_temp.app(k) $$;
select public.record_screenshots(pg_temp.app('plain'), 'me/plain', 'found',
  array[pg_temp.raw('s/1.png'), 'https://evil.example/x.png', 'https://raw.githubusercontent.com/me/plain/main/2.png', pg_temp.raw('x.svg'), pg_temp.raw('a"b.png'), 'https://github.com/user-attachments/assets/01234567-89ab-cdef-0123-456789abcdef']);
select is(pg_temp.shots('plain'), array[pg_temp.raw('s/1.png'), 'https://github.com/user-attachments/assets/01234567-89ab-cdef-0123-456789abcdef'],
  'only pictures on GitHub that can''t be swapped later');
select is((select next_check_at from private.screenshot_checks where app_id = pg_temp.app('plain')), null, 'an app with pictures is done');

update public.apps set preview_urls = '{https://example.org/chosen.png}' where id = pg_temp.app('git');
select public.record_screenshots(pg_temp.app('git'), 'me/dotted.app', 'found', array[pg_temp.raw('1.png')]);
select is(pg_temp.shots('git'), '{https://example.org/chosen.png}'::text[], 'pictures added in the meantime stay');

select public.record_screenshots(pg_temp.app('release'), 'me/release', 'none', '{}');
select ok((select outcome = 'none' and next_check_at > now() + interval '29 days' from private.screenshot_checks where app_id = pg_temp.app('release')), 'nothing found: again in a month');
select public.record_screenshots(pg_temp.app('has'), 'me/has', 'found', array[pg_temp.raw('1.png')]);
select is(pg_temp.shots('has'), '{https://example.org/mine.png}'::text[], 'an app that was never handed out is left alone');

select is(private.remove_auto_screenshots('no-such'), 'no automatic pictures', 'taking off needs an app that has them');
select public.allocate_short_code('app', pg_temp.app('plain'));
select is(private.remove_auto_screenshots((select short_code::text from public.apps where id = pg_temp.app('plain'))), 'removed', 'the owner can take them off');
select is(pg_temp.shots('plain'), '{}'::text[], 'and they are gone');
update private.screenshot_checks set next_check_at = now() - interval '1 minute' where next_check_at is not null;
select is((select array_agg(repo order by repo) from public.claim_screenshots(10)), array['me/release'], 'for good; only the one without pictures comes back');

set local role authenticated;
select throws_ok($$ select * from public.claim_screenshots(1) $$, '42501', null, 'not for visitors');
select throws_ok($$ select public.record_screenshots(gen_random_uuid(), 'a/b', 'found', '{}') $$, '42501', null, 'nor is recording');
reset role;
select * from finish();
rollback;
