-- Malware scan queue, results, and the approval gate.
begin;
create extension if not exists pgtap with schema extensions;
select plan(21);
select set_config('request.jwt.claims', '{"role":"service_role"}', true);

insert into auth.users (id) values ('00000000-0000-0000-0000-0000000008a1');
create temp table t (k text primary key, v jsonb);
create function pg_temp.add(key text, pkg text, n text) returns void language sql as $$
  insert into t select key, public.create_draft('00000000-0000-0000-0000-0000000008a1', jsonb_build_object(
    'package_name', pkg, 'cert_sha256', repeat(n, 32), 'file_sha256', repeat(n, 32), 'file_size', 1000,
    'version_code', 1, 'version_name', '1', 'min_sdk', 23, 'apk_url', 'https://example.org/' || n || '.apk',
    'apk_label', pkg, 'permissions', '[]'::jsonb, 'scan_status', 'pending', 'name', key || ' Test Application',
    'description', 'x', 'tags', '[]'::jsonb, 'developer_name', 'Dev', 'preview_urls', '[]'::jsonb,
    'is_adult', false, 'source_type', 'apk_url', 'source_url', 'https://example.org', 'review_reasons', '[]'::jsonb));
  select public.confirm_post((select (v ->> 'post_id')::uuid from t where k = key), '00000000-0000-0000-0000-0000000008a1');
$$;
create function pg_temp.post(key text) returns public.posts language sql as
  $$ select * from public.posts where id = (select (v ->> 'post_id')::uuid from t where k = key) $$;
create function pg_temp.approve(key text) returns text language sql as
  $$ select format('select public.approve_post(%L)', (pg_temp.post(key)).id) $$;

select pg_temp.add('zebra', 'org.scan.zebra', 'e1');
select pg_temp.add('quartz', 'org.scan.quartz', 'e2');
select pg_temp.add('mango', 'org.scan.mango', 'e3');

create function pg_temp.claims(n int) returns int language plpgsql as $$
declare c int := 0; begin
  for i in 1..n loop c := c + (select count(*) from public.claim_scan()); end loop; return c; end $$;
create function pg_temp.used() returns int language sql as $$ select coalesce(sum(used), 0)::int from private.scan_usage $$;
create function pg_temp.age(key text, mins int) returns void language sql as
  $$ update public.versions set scan_checked_at = now() - mins * interval '1 minute' where id = (pg_temp.post(key)).version_id $$;
-- Only this test's files, and a fresh day.
update public.versions set scan_status = 'unknown' where scan_status = 'pending' and apk_url not like 'https://example.org/e_.apk';
delete from private.scan_usage;

select is(pg_temp.claims(5), 3, 'new files are claimed, each once');
select is(pg_temp.used(), 3, 'and only real lookups count toward the cap');

-- Retries wait 10 minutes, then 20, 40...
select pg_temp.age('zebra', 11);
select is(pg_temp.claims(5), 1, 'the first retry comes after 10 minutes');
select pg_temp.age('zebra', 11);
select is(pg_temp.claims(5), 0, 'the next one waits longer');
select pg_temp.age('zebra', 21);
select is(pg_temp.claims(5), 1, 'until 20 minutes pass');

-- Giving up, and starting over.
update public.versions set scan_attempts = 8 where id = (pg_temp.post('zebra')).version_id;
select pg_temp.age('zebra', 100000);
select is(pg_temp.claims(5), 0, 'after 8 tries it gives up');
select ok('scan_stuck' = any((pg_temp.post('zebra')).review_reasons), 'and tells the reviewer');
select public.retry_scan((pg_temp.post('zebra')).version_id);
select is(pg_temp.claims(5), 1, 'the operator can start it over');

-- The daily cap.
update private.scan_usage set used = 399;
select ok(not public.take_scan_quota(2), 'requests past 400 a day are refused');
select pg_temp.age('zebra', 100000);
select pg_temp.age('mango', 100000);
select is(pg_temp.claims(5), 1, 'files wait once the cap is reached');
select is(pg_temp.used(), 400, 'which is never passed');

select throws_ok(pg_temp.approve('zebra'), 'P0001', 'scan_not_finished', 'an unscanned post cannot be approved');

select public.record_scan((pg_temp.post('zebra')).version_id, 'clean', 0);
select ok(not 'malware_scan_pending' = any((pg_temp.post('zebra')).review_reasons), 'a clean scan clears the pending reason');
select is((pg_temp.post('zebra')).status, 'live', 'and the post goes live by itself');

select public.record_scan((pg_temp.post('quartz')).version_id, 'flagged', 9);
select ok('malware_flagged:9' = any((pg_temp.post('quartz')).review_reasons), 'a flagged scan tells the reviewer');
select throws_ok(pg_temp.approve('quartz'), 'P0001', 'malware_flagged', 'and cannot be approved');

select public.record_scan((pg_temp.post('mango')).version_id, 'unknown', 2);
select ok('scanner_hits:2' = any((pg_temp.post('mango')).review_reasons), 'a couple of hits are shown to the reviewer');
select is((pg_temp.post('mango')).status, 'live', 'but do not hold the post');

select ok(not has_function_privilege('authenticated', 'public.record_scan(uuid, public.scan_status, int)', 'execute'),
  'users cannot record scan results');
-- Live listings are scanned too, after submissions.
delete from private.scan_usage;
update public.versions set scan_status = 'pending', scan_attempts = 0, scan_checked_at = null
where id in ((pg_temp.post('zebra')).version_id, (pg_temp.post('mango')).version_id);
update public.versions set status = 'review' where id = (pg_temp.post('mango')).version_id;
select is((select version_id from public.claim_scan()), (pg_temp.post('mango')).version_id, 'a submission goes before a live app');
select is((select version_id from public.claim_scan()), (pg_temp.post('zebra')).version_id, 'and the live app is next');
select * from finish();
rollback;
