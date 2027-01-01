-- Replies to reviews, and the download count (migration 20270101002000, decision 0043).
begin;
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();
create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('rr-app-' || k)::uuid $$;
create function pg_temp.review(k text) returns uuid language sql immutable as $$ select md5('rr-r-' || k)::uuid $$;
create function pg_temp.as_user(k text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('rr-' || k)::uuid)::text, true) $$;

grant execute on function pg_temp.app(text) to anon, authenticated;
grant execute on function pg_temp.review(text) to anon, authenticated;
grant execute on function pg_temp.as_user(text) to anon, authenticated;
insert into auth.users (id) select md5('rr-' || k)::uuid from unnest(array['dev', 'poster', 'tv', 'fan', 'fan2', 'fan3', 'new']) k;
insert into auth.identities (provider_id, user_id, identity_data, provider)
select 'rr-' || k, md5('rr-' || k)::uuid, jsonb_build_object('sub', 'rr-' || k, 'user_name', 'rr-' || k), 'github' from unnest(array['dev', 'poster', 'new']) k;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, owner_id, is_adult)
select pg_temp.app(k), 'org.replies.' || k, repeat('c', 64), 'Replies ' || k, 'Dev', 'apk_url', 'live', md5('rr-' || o)::uuid, k = 'grown'
from (values ('made', 'dev'), ('posted', 'poster'), ('box', 'tv'), ('grown', 'dev')) v(k, o);
insert into public.versions (id, app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status, scan_checked_at)
select md5('rr-v-' || a.name || n)::uuid, a.id, n, n::text, 'https://example.org/a.apk', md5(a.name || n) || md5(a.name), a.cert_sha256, 'live', 'clean', now()
from public.apps a, generate_series(1, 2) n where a.package_name like 'org.replies.%';
delete from private.developer_claims where app_id in (select id from public.apps where package_name like 'org.replies.%');
insert into private.developer_claims (app_id, user_id, cert_sha256, method, origin, state, proved_at, decided_at)
values (pg_temp.app('made'), md5('rr-dev')::uuid, repeat('c', 64), 'repo_file', 'rr/made', 'confirmed', now(), now());
insert into public.reviews (id, user_id, app_id, stars, body) values
  (pg_temp.review('made'), md5('rr-fan')::uuid, pg_temp.app('made'), 3, 'Subtitles are late.'),
  (pg_temp.review('stars'), md5('rr-fan2')::uuid, pg_temp.app('made'), 5, null),
  (pg_temp.review('hidden'), md5('rr-fan3')::uuid, pg_temp.app('made'), 1, 'Something rude'),
  (pg_temp.review('posted'), md5('rr-fan')::uuid, pg_temp.app('posted'), 4, 'Nice'),
  (pg_temp.review('box'), md5('rr-fan')::uuid, pg_temp.app('box'), 4, 'Nice'),
  (pg_temp.review('grown'), md5('rr-fan')::uuid, pg_temp.app('grown'), 4, 'Nice');
insert into private.review_locks (user_id, app_id) values (md5('rr-fan3')::uuid, pg_temp.app('made'));

-- ---- Who may
set local role authenticated;
select pg_temp.as_user('dev');
select is(public.may_reply(pg_temp.app('made')), 'developer', 'the developer may');
select is(public.may_reply(pg_temp.app('posted')), null, 'not on someone else''s app');
select lives_ok($$ select public.reply_to_review(pg_temp.review('made'), E'  Fixed in 2.1.\nThanks! ') $$, 'a reply is saved');
select throws_ok($$ select public.reply_to_review(pg_temp.review('posted'), 'Hello there') $$, 'P0001', 'not_your_app', 'not under someone else''s app');
select throws_ok($$ select public.reply_to_review(pg_temp.review('stars'), 'Hello there') $$, 'P0001', 'review_not_found', 'not to stars without words');
select throws_ok($$ select public.reply_to_review(pg_temp.review('hidden'), 'Hello there') $$, 'P0001', 'review_not_found', 'not to a hidden review');
select throws_ok($$ select public.reply_to_review(pg_temp.review('made'), 'x') $$, 'P0001', 'reply_length', 'too short');
select throws_ok($$ select public.reply_to_review(pg_temp.review('made'), repeat('a', 501)) $$, 'P0001', 'reply_length', 'too long');
select throws_ok(format('select public.reply_to_review(pg_temp.review(''made''), %L)', t), 'P0001', 'reply_link', 'no addresses: ' || t)
from unnest(array['See https://example.org/x', 'Look at example.com please', 'Ask @example']) t;
select lives_ok($$ select public.reply_to_review(pg_temp.review('grown'), 'Thank you') $$, '18+ apps take reviews, so replies too');
select throws_ok($$ select * from private.review_replies $$, '42501', null, 'the table itself is closed');
select throws_ok($$ select public.remove_review_reply(pg_temp.review('made')) $$, 'P0001', 'not_allowed', 'removing by id is for moderators');
select pg_temp.as_user('poster');
select is(public.may_reply(pg_temp.app('posted')), 'user', 'a poster may, without the badge');
select lives_ok($$ select public.reply_to_review(pg_temp.review('posted'), 'I passed it on') $$, 'and does');
select pg_temp.as_user('tv');
select throws_ok($$ select public.reply_to_review(pg_temp.review('box'), 'Hello there') $$, 'P0001', 'not_your_app', 'an account without GitHub can''t');
set local role anon;
select throws_ok($$ select public.reply_to_review(pg_temp.review('made'), 'Hello there') $$, '42501', null, 'nor can a visitor');

-- ---- What everyone sees
select results_eq($$ select body, reply, reply_by, replied_at is not null from public.app_reviews(pg_temp.app('made')) $$,
  $$ values ('Subtitles are late.', 'Fixed in 2.1. Thanks!', 'developer', true) $$, 'the reply comes with its review');
select results_eq($$ select reply, reply_by from public.app_reviews(pg_temp.app('posted')) $$, $$ values ('I passed it on', 'user') $$, 'and says who it is from');
select results_eq($$ select reply, reply_by from public.app_reviews(pg_temp.app('box')) $$, $$ values (null::text, null::text) $$, 'nothing where there is none');

-- ---- Changing, limits, and going away
set local role authenticated;
select pg_temp.as_user('dev');
select lives_ok($$ select public.reply_to_review(pg_temp.review('made'), 'Fixed in 2.2.') $$, 'it can be changed');
select is((select reply from public.app_reviews(pg_temp.app('made'))), 'Fixed in 2.2.', 'to the new words');
select lives_ok($$ select public.reply_to_review(pg_temp.review('made'), ' ') $$, 'and taken back');
select is((select reply from public.app_reviews(pg_temp.app('made'))), null, 'then it is gone');
reset role;
insert into private.review_reply_events (user_id) select md5('rr-dev')::uuid from generate_series(1, 46);
set local role authenticated;
select lives_ok($$ select public.reply_to_review(pg_temp.review('made'), 'Number fifty') $$ , '50 a day');
select throws_ok($$ select public.reply_to_review(pg_temp.review('made'), 'One too many') $$, 'P0001', 'reply_rate_limited', 'and no more');
reset role;
update public.apps set owner_id = md5('rr-new')::uuid where id = pg_temp.app('made');
select is((select reply from public.app_reviews(pg_temp.app('made'))), null, 'a new owner doesn''t get the old one''s words');
update public.apps set owner_id = md5('rr-dev')::uuid where id = pg_temp.app('made');
select set_config('request.jwt.claims', '{"role":"service_role"}', true);
select lives_ok($$ select public.remove_review_reply(pg_temp.review('made')) $$, 'a moderator can remove it');
select throws_ok($$ select public.remove_review_reply(pg_temp.review('made')) $$, 'P0001', 'reply_not_found', 'once');
delete from public.reviews where id = pg_temp.review('posted');
select is((select count(*)::int from private.review_replies where review_id = pg_temp.review('posted')), 0, 'a reply goes with its review');

-- ---- Downloads
select is(public.app_downloads(pg_temp.app('made')), 0::bigint, 'none yet');
insert into public.installs (device_id, app_id, version_id)
select md5('rr-d' || d)::uuid, pg_temp.app('made'), md5('rr-v-Replies made' || v)::uuid from (values (1, 1), (1, 1), (1, 2), (2, 2)) x(d, v);
select is(public.app_downloads(pg_temp.app('made')), 3::bigint, 'each version once per device');
select set_config('request.headers', '{"cf-connecting-ip":"203.0.113.9","user-agent":"A"}', true);
set local role anon;
select public.record_app_event(pg_temp.app('made'), 'download');
select public.record_app_event(pg_temp.app('made'), 'download');
select public.record_app_event(pg_temp.app('made'), 'view');
select is(public.app_downloads(pg_temp.app('made')), 4::bigint, 'a website download counts once a day, a view doesn''t');
reset role;
update private.app_events set day = day - 1 where app_id = pg_temp.app('made');
select is(public.app_downloads(pg_temp.app('made')), 4::bigint, 'yesterday, before the nightly totals');
select private.roll_up_app_events();
select is(public.app_downloads(pg_temp.app('made')), 4::bigint, 'and after them: not twice');
delete from private.app_events where app_id = pg_temp.app('made');
select is(public.app_downloads(pg_temp.app('made')), 4::bigint, 'still there when the rows are gone');
select public.record_app_event(pg_temp.app('grown'), 'download');
set local role anon;
select is(public.app_downloads(pg_temp.app('grown')), null, 'nothing for 18+');
reset role;
insert into public.apps (id, name, developer_name, source_type, source_url, status) values
  (pg_temp.app('link'), 'Rr link', 'Dev', 'github', 'https://github.com/rr/link', 'live'), (pg_temp.app('file'), 'Rr file', 'Dev', 'github', 'https://github.com/rr/file', 'live');
insert into public.downloads (app_id, platform, kind, url, status) values (pg_temp.app('link'), 'web', 'web', 'https://example.org', 'live');
insert into public.downloads (app_id, platform, kind, url, arch, format, file_sha256, file_size, scan_status, status)
values (pg_temp.app('file'), 'windows', 'file', 'https://example.org/rr.exe', 'x64', 'exe', repeat('9', 64), 10, 'clean', 'live');
select is(public.app_downloads(pg_temp.app('link')), null, 'nothing for a link');
select is(public.app_downloads(pg_temp.app('file')), 0::bigint, 'a computer file counts too');

select * from finish();
rollback;
