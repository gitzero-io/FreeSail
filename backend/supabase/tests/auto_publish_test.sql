-- Automatic publishing of user posts (decision 0013).
begin;
create extension if not exists pgtap with schema extensions;
select plan(26);
select set_config('request.jwt.claims', '{"role":"service_role"}', true);

insert into auth.users (id) values ('00000000-0000-0000-0000-00000000aa01'), ('00000000-0000-0000-0000-00000000aa02');
create temp table t (k text primary key, v jsonb, c jsonb);
-- Post and confirm in one go.
create function pg_temp.go(key text, pkg text, cert text, file text, code int, name text,
  scan text default 'clean', reasons text default '["human_review","images_unchecked"]',
  usr uuid default '00000000-0000-0000-0000-00000000aa01') returns void language plpgsql as $$
declare d jsonb; begin
  d := public.create_draft(usr, jsonb_build_object(
    'package_name', pkg, 'cert_sha256', repeat(cert, 32), 'file_sha256', repeat(file, 32), 'file_size', 1000,
    'version_code', code, 'version_name', '1', 'min_sdk', 23, 'apk_url', 'https://example.org/' || file || '.apk',
    'apk_label', name, 'permissions', '[]'::jsonb, 'scan_status', scan, 'name', name,
    'description', 'x', 'tags', '[]'::jsonb, 'developer_name', 'Dev', 'preview_urls', '[]'::jsonb,
    'is_adult', false, 'source_type', 'apk_url', 'source_url', 'https://example.org', 'review_reasons', reasons::jsonb));
  insert into t values (key, d, public.confirm_post((d ->> 'post_id')::uuid, usr));
end $$;
create function pg_temp.st(key text) returns text language sql as
  $$ select status::text from public.posts where id = (select (v ->> 'post_id')::uuid from t where k = key) $$;
create function pg_temp.app_st(key text) returns text language sql as
  $$ select status::text from public.apps where id = (select (v ->> 'app_id')::uuid from t where k = key) $$;
create function pg_temp.ver(key text) returns uuid language sql as $$ select (v ->> 'version_id')::uuid from t where k = key $$;

-- Scanned clean: live at once, even as a first post with unchecked photos.
select pg_temp.go('first', 'org.auto.first', 'd1', '11', 1, 'Zephyr Almanac');
select is((select c ->> 'status' from t where k = 'first'), 'live', 'a clean first post goes live');
select is(pg_temp.app_st('first'), 'live', 'and so does its app');
select is((select approved_post_count from public.users where id = '00000000-0000-0000-0000-00000000aa01'), 1, 'it counts as approved');

-- Not scanned yet: waits, then goes live by itself.
select pg_temp.go('wait', 'org.auto.wait', 'd1', '12', 1, 'Walnut Ledger', 'pending');
select is(pg_temp.st('wait'), 'review', 'an unscanned post waits');
select public.record_scan(pg_temp.ver('wait'), 'clean', 0);
select is(pg_temp.st('wait'), 'live', 'and goes live when the scan is clean');
select is(pg_temp.app_st('wait'), 'live', 'with its app');
select is((select approved_post_count from public.users where id = '00000000-0000-0000-0000-00000000aa01'), 2, 'and counts as approved');

-- Harmful files never go live.
select pg_temp.go('bad', 'org.auto.bad', 'd1', '13', 1, 'Crimson Teapot', 'pending');
select public.record_scan(pg_temp.ver('bad'), 'flagged', 5);
select is(pg_temp.st('bad'), 'review', 'a flagged file does not go live');

-- One or two engines: live. The same on a file nobody had seen before: a person.
select pg_temp.go('iffy', 'org.auto.iffy', 'd1', '14', 1, 'Marble Pigeon', 'unknown', '["human_review","scanner_hits:1"]');
select is(pg_temp.st('iffy'), 'live', 'one or two objections do not hold a known file');
select pg_temp.go('newiffy', 'org.auto.newiffy', 'd1', '15', 1, 'Velvet Anchor', 'pending');
select public.note_scan_unseen(pg_temp.ver('newiffy'));
select public.record_scan(pg_temp.ver('newiffy'), 'unknown', 1);
select is(pg_temp.st('newiffy'), 'review', 'they do hold a brand-new file');

-- A brand-new file needs two clean checks an hour apart (decision 0003).
select pg_temp.go('fresh', 'org.auto.fresh', 'd1', '16', 1, 'Copper Lantern', 'pending');
select public.note_scan_unseen(pg_temp.ver('fresh'));
select public.record_scan(pg_temp.ver('fresh'), 'clean', 0);
select is(pg_temp.st('fresh'), 'review', 'a brand-new file waits for its second check');
update private.scan_results set checked_at = now() - interval '61 minutes' where version_id = pg_temp.ver('fresh');
select public.record_scan(pg_temp.ver('fresh'), 'clean', 0);
select is(pg_temp.st('fresh'), 'live', 'and goes live after it');

-- Possible fakes are held.
select pg_temp.go('fake', 'org.auto.fake', 'd2', '17', 1, 'Zephyr Almanac', usr => '00000000-0000-0000-0000-00000000aa02');
select is(pg_temp.st('fake'), 'review', 'a look-alike is held');
select pg_temp.go('mod', 'org.auto.first', 'd2', '18', 1, 'Tin Whistle', usr => '00000000-0000-0000-0000-00000000aa02');
select is(pg_temp.st('mod'), 'review', 'a changed copy of a listed app is held');
select pg_temp.go('brand', 'org.auto.brand', 'd1', '19', 1, 'Quilted Radio', reasons => '["filter:review:netflix"]');
select is(pg_temp.st('brand'), 'review', 'a brand-name match is held');
select pg_temp.go('odd', 'org.auto.odd', 'd1', '1a', 1, 'Paper Comet', reasons => '["something_new"]');
select is(pg_temp.st('odd'), 'review', 'an unknown reason is held');

-- Updates.
select pg_temp.go('upd', 'org.auto.first', 'd1', '1b', 2, 'Zephyr Almanac', usr => '00000000-0000-0000-0000-00000000aa02');
select is(pg_temp.st('upd'), 'live', 'an update with the same signature goes live, whoever posts it');
select throws_ok($$ select pg_temp.go('dup', 'org.auto.dup', 'd1', '11', 1, 'Other Name') $$, 'P0001', 'identical_file', 'a duplicate file is refused');
select public.reject_post((select (v ->> 'post_id')::uuid from t where k = 'brand'), array['No.']);
select pg_temp.go('again', 'org.auto.brand', 'd1', '1c', 2, 'Quilted Radio');
select is(pg_temp.st('again'), 'review', 'an update cannot bring back a rejected app by itself');

-- The off switch.
update private.post_settings set auto_publish = false;
select pg_temp.go('off', 'org.auto.off', 'd1', '1d', 1, 'Birch Compass');
select is(pg_temp.st('off'), 'review', 'switched off, a person checks every post');
update private.post_settings set auto_publish = true;

-- Look-alike names of several words match whole words only.
insert into public.apps (package_name, cert_sha256, name, developer_name, source_type, status) values
  ('org.auto.zqbro', repeat('d3', 32), 'Zq Bro', 'Dev', 'apk_url', 'live'),
  ('org.auto.zqodi', repeat('d3', 32), 'Zqodi', 'Dev', 'apk_url', 'live');
create function pg_temp.looks(n text) returns bigint language sql as
  $$ select count(*) from public.find_lookalikes(n, 'org.auto.none', null, '00000000-0000-0000-0000-00000000aa01') where name in ('Zq Bro', 'Zqodi') $$;
select is(pg_temp.looks('New Zq Browser'), 0::bigint, '"New Zq Browser" is not a look-alike of "Zq Bro"');
select is(pg_temp.looks('Zq Bro Free'), 1::bigint, '"Zq Bro Free" is');
select is(pg_temp.looks('Zq-Br0'), 1::bigint, 'so is a disguised spelling');
select is(pg_temp.looks('Zqodiplus'), 1::bigint, 'a one-word name still matches anywhere');

select ok(not has_function_privilege('authenticated', 'private.auto_publish_version(uuid)', 'execute'), 'users cannot publish a post themselves');
select ok(not has_table_privilege('authenticated', 'private.post_settings', 'select'), 'or read the switch');

select * from finish();
rollback;
