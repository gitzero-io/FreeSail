-- No Android file goes live without a finished, recorded scan (decision 0027).
begin;
select plan(20);

insert into auth.users (id, instance_id, aud, role, email)
values ('00000000-0000-0000-0000-0000000000e1', '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', 'gate@example.org');
update public.users set approved_post_count = 5 where id = '00000000-0000-0000-0000-0000000000e1';

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status)
values (md5('gate-app')::uuid, 'org.gate.app', repeat('a', 64), 'Gate', 'Dev', 'apk_url', 'live');

create function pg_temp.v(code int, st text default 'review') returns uuid language sql as $$
  insert into public.versions (id, app_id, version_code, apk_url, file_sha256, cert_sha256, status)
  values (md5('gate-v' || code)::uuid, md5('gate-app')::uuid, code, 'https://example.org/' || code || '.apk',
          md5('gate-f' || code) || md5('gate-f' || code), repeat('a', 64), st::public.listing_status) returning id $$;
create function pg_temp.live(code int) returns text language sql as $$
  select format('update public.versions set status = ''live'' where id = %L', md5('gate-v' || code)::uuid) $$;

-- However a version is published, the scan comes first.
select throws_ok($$ select pg_temp.v(1, 'live') $$, 'P0001', 'scan_not_finished', 'an unscanned version cannot be added as live');
select pg_temp.v(1);
select throws_ok(pg_temp.live(1), 'P0001', 'scan_not_finished', 'nor made live');
update public.versions set scan_status = 'clean' where id = md5('gate-v1')::uuid;
select throws_ok(pg_temp.live(1), 'P0001', 'scan_not_finished', '"clean" without a recorded result is not enough');
select public.record_scan(md5('gate-v1')::uuid, 'clean', 0);
select lives_ok(pg_temp.live(1), 'a recorded clean scan is');
select is((select latest_version_id from public.apps where id = md5('gate-app')::uuid), md5('gate-v1')::uuid, 'and it is the one people get');

select pg_temp.v(2);
select public.record_scan(md5('gate-v2')::uuid, 'flagged', 4);
select throws_ok(pg_temp.live(2), 'P0001', 'malware_flagged', 'a flagged update cannot go live');
select is((select latest_version_id from public.apps where id = md5('gate-app')::uuid), md5('gate-v1')::uuid, 'the old version stays');

select pg_temp.v(3);
select public.record_scan(md5('gate-v3')::uuid, 'unknown', 1);
select lives_ok(pg_temp.live(3), 'one engine objecting does not block it (decision 0013)');

select pg_temp.v(4);
select public.note_scan_unseen(md5('gate-v4')::uuid);
select public.record_scan(md5('gate-v4')::uuid, 'clean', 0);
select throws_ok(pg_temp.live(4), 'P0001', 'scan_not_finished', 'a file new to VirusTotal needs its second check');
update private.scan_results set checked_at = now() - interval '61 minutes' where version_id = md5('gate-v4')::uuid;
select public.record_scan(md5('gate-v4')::uuid, 'clean', 0);
select lives_ok(pg_temp.live(4), 'and can go live after it');

select lives_ok($$ update public.versions set scan_status = 'pending', scan_attempts = 0, scan_checked_at = null
                   where id = md5('gate-v1')::uuid $$, 'a live version can be scanned again');

-- The lookup made at posting time is kept.
create function pg_temp.post(pkg text, h text, scan text, reasons jsonb) returns uuid language sql as $$
  select (public.create_draft('00000000-0000-0000-0000-0000000000e1', jsonb_build_object(
    'package_name', pkg, 'cert_sha256', md5(h) || md5(h), 'file_sha256', md5(h || 'f') || md5(h || 'f'), 'file_size', 1,
    'version_code', 1, 'version_name', '1.0', 'min_sdk', 21, 'apk_url', 'https://example.org/' || h || '.apk',
    'apk_label', pkg, 'permissions', '[]'::jsonb, 'scan_status', scan, 'name', h || ' Kettle Program',
    'tags', '["video"]'::jsonb, 'preview_urls', '[]'::jsonb, 'source_type', 'apk_url',
    'review_reasons', reasons)) ->> 'version_id')::uuid $$;
create temp table g (k text primary key, id uuid);
insert into g values ('iffy', pg_temp.post('org.gate.iffy', 'walrus', 'unknown', '["human_review","scanner_hits:2"]')),
                     ('good', pg_temp.post('org.gate.good', 'pelican', 'clean', '["human_review"]')),
                     ('wait', pg_temp.post('org.gate.wait', 'gazelle', 'pending', '["human_review"]'));
select is((select v.scan_hits from public.versions v join g using (id) where k = 'iffy'), 2, 'the hits are kept');
select ok((select v.scan_checked_at is not null and v.scan_report_url = 'https://www.virustotal.com/gui/file/' || v.file_sha256
           from public.versions v join g using (id) where k = 'iffy'), 'with the time and the report link');
select is((select count(*)::int from private.scan_results r join g on g.id = r.version_id where k = 'iffy'), 1, 'and logged');
select is((select p.review_reasons from public.posts p join g on g.id = p.version_id where k = 'iffy'),
  array['human_review', 'scanner_hits:2'], 'the reasons are not doubled');
select is((select v.scan_hits from public.versions v join g using (id) where k = 'good'), 0, 'clean is no hits');
select is((select v.status::text from public.versions v join g using (id) where k = 'good'), 'draft', 'a draft stays a draft');
select ok((select v.scan_hits is null and v.scan_report_url is null from public.versions v join g using (id) where k = 'wait'),
  'an unfinished scan records nothing');
select public.confirm_post((select p.id from public.posts p join g on g.id = p.version_id where k = 'iffy'), '00000000-0000-0000-0000-0000000000e1');
select is((select v.status::text from public.versions v join g using (id) where k = 'iffy'), 'live', 'and such a post still publishes itself');

-- Nothing already live is left without a result.
select is((select count(*)::int from public.versions
           where status = 'live' and scan_status = 'clean' and id <> md5('gate-v1')::uuid
             and (scan_report_url is null or scan_checked_at is null or scan_hits is null)), 0, 'every clean live version has its report');

select * from finish();
rollback;
