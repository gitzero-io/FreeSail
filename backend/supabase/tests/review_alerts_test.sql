-- Push alert when a post enters the review queue.
begin;
create extension if not exists pgtap with schema extensions;
select plan(9);
select set_config('request.jwt.claims', '{"role":"service_role"}', true);

insert into auth.users (id) values ('00000000-0000-0000-0000-0000000009a1');
create temp table t (k text primary key, v jsonb);
create function pg_temp.draft(key text, pkg text, n text, scan text default 'clean', reasons jsonb default '["modified_version"]') returns void language sql as $$
  insert into t select key, public.create_draft('00000000-0000-0000-0000-0000000009a1', jsonb_build_object(
    'package_name', pkg, 'cert_sha256', repeat(n, 32), 'file_sha256', repeat(n, 32), 'file_size', 1000,
    'version_code', 1, 'version_name', '1', 'min_sdk', 23, 'apk_url', 'https://example.org/' || n || '.apk',
    'apk_label', pkg, 'permissions', '[]'::jsonb, 'scan_status', scan, 'name', key || ' Alert Test App',
    'description', 'x', 'tags', '[]'::jsonb, 'developer_name', 'Dev', 'preview_urls', '[]'::jsonb,
    'is_adult', false, 'source_type', 'apk_url', 'source_url', 'https://example.org', 'review_reasons', reasons));
$$;
create function pg_temp.confirm(key text) returns void language sql as
  $$ select public.confirm_post((select (v ->> 'post_id')::uuid from t where k = key), '00000000-0000-0000-0000-0000000009a1') $$;
create function pg_temp.alerts() returns int language sql as
  $$ select count(*)::int from net.http_request_queue where url like 'https://ntfy.sh%' $$;

-- No topic in Vault: nothing is sent, and the submission still goes through.
delete from vault.secrets where name = 'freesail_ntfy_topic';
select pg_temp.draft('quiet', 'org.alert.quiet', 'a1');
select lives_ok($$ select pg_temp.confirm('quiet') $$, 'without a topic, confirming still works');
select is(pg_temp.alerts(), 0, 'and sends nothing');

select vault.create_secret('freesail-test-topic', 'freesail_ntfy_topic');
select pg_temp.draft('loud', 'org.alert.loud', 'a2');
select is(pg_temp.alerts(), 0, 'a draft sends nothing');
select pg_temp.confirm('loud');
select is(pg_temp.alerts(), 1, 'moving into review sends one alert');
select ok((select convert_from(body, 'utf8') from net.http_request_queue where url like 'https://ntfy.sh%' order by id desc limit 1)
  ~ 'freesail-test-topic.*loud Alert Test App|loud Alert Test App.*freesail-test-topic',
  'to the topic, naming the app');

update public.posts set review_reasons = review_reasons || 'x'::text
where id = (select (v ->> 'post_id')::uuid from t where k = 'loud');
update public.posts set status = 'review'
where id = (select (v ->> 'post_id')::uuid from t where k = 'loud');
select is(pg_temp.alerts(), 1, 'staying in review sends nothing more');

-- Only posts that need a person send one (decision 0013).
select pg_temp.draft('waits', 'org.alert.waits', 'a3', 'pending', '["human_review"]');
select pg_temp.confirm('waits');
select is(pg_temp.alerts(), 1, 'waiting for the scan sends nothing');
update public.posts set review_reasons = review_reasons || 'scan_stuck'::text
where id = (select (v ->> 'post_id')::uuid from t where k = 'waits');
select is(pg_temp.alerts(), 2, 'a scan that never finishes does');
select pg_temp.draft('clean', 'org.alert.clean', 'a4', 'clean', '["human_review"]');
select pg_temp.confirm('clean');
select is(pg_temp.alerts(), 2, 'a post that goes live by itself sends nothing');

select * from finish();
rollback;
