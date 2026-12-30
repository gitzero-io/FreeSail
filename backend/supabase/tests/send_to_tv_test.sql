-- "Send to my TV" (20261229004000, decision 0022).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
select plan(43);
create function pg_temp.id(k text) returns uuid language sql immutable as $$ select md5('tv-' || k)::uuid $$;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, icon_url)
select pg_temp.id(k), 'org.sendtv.' || k, repeat('e', 64), 'Tv ' || k, 'Dev', 'apk_url', s::public.listing_status, k = 'grown', 'https://example.org/i.png'
from (values ('app', 'live'), ('grown', 'live'), ('phone', 'live'), ('draft', 'draft'), ('nofile', 'live')) v(k, s);
insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status)
select pg_temp.id(k), 7, '1.7', 'https://example.org/tv-' || k || '.apk', md5(k) || md5('tv'), repeat('e', 64), 'live', 'clean'
from unnest(array['app', 'grown', 'phone', 'draft']) k;
update public.apps set tv_ready = false where id = pg_temp.id('phone');
insert into auth.users (id, aud, role, email) select pg_temp.id(u), 'authenticated', 'authenticated', u || '@sendtv.test' from unnest(array['living', 'bedroom']) u;
create temp table kept (k text primary key, v text);
grant all on kept to anon, authenticated;
grant execute on all functions in schema pg_temp to anon, authenticated;
create function pg_temp.be(k text) returns text language sql as $$
  select set_config('request.jwt.claims', json_build_object('role', 'authenticated', 'sub', md5('tv-' || k)::uuid)::text, true) $$;
create function pg_temp.kept(p text) returns text language sql as $$ select v from kept where k = p $$;
grant execute on all functions in schema pg_temp to anon, authenticated;

-- Who may do what.
set local role anon;
select throws_ok('select * from public.start_tv_link()', '42501', null, 'a visitor gets no TV code');
select throws_ok('select * from public.tv_inbox()', '42501', null, 'nor an inbox');
select throws_ok('select * from private.tv_links', '42501', null, 'nor the links');
reset role;

-- The TV shows a code, the browser types it.
set local role authenticated;
select pg_temp.be('living');
insert into kept select 'old', code from public.start_tv_link();
insert into kept select 'code', code from public.start_tv_link();
select matches(pg_temp.kept('code'), '^[0-9]{8}$', 'a TV gets a code of 8 digits');
reset role;
select is((select expires_at from private.tv_codes where tv_user = pg_temp.id('living')), now() + interval '15 minutes', 'good for 15 minutes');
select is((select count(*)::int from private.tv_codes where tv_user = pg_temp.id('living')), 1, 'and only the newest works');

set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select set_config('request.headers', '{"x-forwarded-for":"203.0.113.7"}', true);
select is(public.link_tv(pg_temp.kept('old')), null, 'an older code links nothing');
insert into kept select 'token', public.link_tv(pg_temp.kept('code'), 'Chrome on <b>Mac</b>');
select matches(pg_temp.kept('token'), '^[0-9a-f]{64}$', 'the right one gives a token');
select is(public.link_tv(pg_temp.kept('code')), null, 'once');
select ok(public.tv_linked(pg_temp.kept('token')), 'the browser can see that it is linked');
select ok(not public.tv_linked('nope'), 'a made-up token is not');
select ok(not public.tv_linked(null), 'nor none');

-- Sending.
select lives_ok($$ select public.send_to_tv(pg_temp.kept('token'), pg_temp.id('app')) $$, 'an app can be sent');
select lives_ok($$ select public.send_to_tv(pg_temp.kept('token'), pg_temp.id('app')) $$, 'twice');
select lives_ok($$ select public.send_to_tv(pg_temp.kept('token'), pg_temp.id('grown')) $$, 'an 18+ one too');
select throws_ok(format('select public.send_to_tv(pg_temp.kept(''token''), %L)', pg_temp.id(k)), 'P0001', 'app_not_for_tv', k || ': not for a TV')
from unnest(array['phone', 'draft', 'nofile', 'unknown']) k;
select throws_ok($$ select public.send_to_tv('nope', pg_temp.id('app')) $$, 'P0001', 'tv_not_linked', 'not without a link');
select throws_ok($$ select public.send_to_tv(null, pg_temp.id('app')) $$, 'P0001', 'tv_not_linked', 'nor with none');
reset role;
select ok(not exists (select 1 from private.tv_links where token_hash = convert_to(pg_temp.kept('token'), 'UTF8')), 'the token itself is not kept');

-- The TV's side.
set local role authenticated;
select pg_temp.be('living');
select is((select browser from public.my_tv_links()), 'Chrome on bMacb', 'the TV sees which browser, as plain letters');
select is((select count(*)::int from public.tv_inbox()), 2, 'the same app twice is one question');
select is((select name from public.tv_inbox() where app_id = pg_temp.id('app')), 'Tv app', 'with its name');
select ok((select is_adult and name is null and icon_url is null from public.tv_inbox() where app_id = pg_temp.id('grown')), 'an 18+ app comes without name or icon');
select pg_temp.be('bedroom');
select is((select count(*)::int from public.tv_inbox()), 0, 'another TV sees nothing');
select is((select count(*)::int from public.my_tv_links()), 0, 'nor the link');
reset role;
insert into kept select 'send', id::text from private.tv_sends where app_id = pg_temp.id('app');
insert into kept select 'link', id::text from private.tv_links;
set local role authenticated;
select lives_ok($$ select public.answer_tv_send(pg_temp.kept('send')::uuid) $$, 'another TV answering does nothing');
select lives_ok($$ select public.unlink_tv(pg_temp.kept('link')::uuid) $$, 'nor removing the link');
select pg_temp.be('living');
select is((select count(*)::int from public.tv_inbox()), 2, 'both are still there');
select public.answer_tv_send(pg_temp.kept('send')::uuid);
select is((select count(*)::int from public.tv_inbox()), 1, 'answered, it is gone');
select lives_ok($$ select public.send_to_tv(pg_temp.kept('token'), pg_temp.id('app')) $$, 'and can be sent again');
select is((select count(*)::int from public.tv_inbox()), 2, 'which asks again');
reset role;
update private.tv_sends set created_at = now() - interval '8 days' where app_id = pg_temp.id('grown');
update public.apps set status = 'removed' where id = pg_temp.id('app');
set local role authenticated;
select is((select count(*)::int from public.tv_inbox()), 0, 'not after a week, nor for a removed app');
reset role;
update public.apps set status = 'live' where id = pg_temp.id('app');

-- Limits.
insert into private.tv_sends (tv_user, link_id, app_id, answered_at) select pg_temp.id('living'), pg_temp.kept('link')::uuid, pg_temp.id('app'), now() from generate_series(1, 20);
delete from private.tv_sends where app_id = pg_temp.id('grown');
set local role anon;
select throws_ok($$ select public.send_to_tv(pg_temp.kept('token'), pg_temp.id('grown')) $$, 'P0001', 'tv_send_rate_limited', '20 an hour');
do $$ begin for i in 1..8 loop perform public.link_tv('00000000'); end loop; end $$;
select throws_ok($$ select public.link_tv('00000000') $$, 'P0001', 'tv_link_rate_limited', 'guessing stops after 10 wrong codes');
select set_config('request.headers', '{"x-forwarded-for":"203.0.113.8"}', true);
select is(public.link_tv('00000000'), null, 'for that network only');
reset role;

-- An old code; the ten newest links stay; removing.
set local role authenticated;
select pg_temp.be('living');
insert into kept select 'late', code from public.start_tv_link();
reset role;
update private.tv_codes set expires_at = now() - interval '1 second';
select is(public.link_tv(pg_temp.kept('late')), null, 'a code stops working after its time');
insert into private.tv_links (tv_user, token_hash, browser, created_at) select pg_temp.id('living'), sha256(n::text::bytea), 'B' || n, now() - interval '1 day' * n from generate_series(1, 11) n;
delete from private.tv_codes;
insert into private.tv_codes values (pg_temp.id('living'), '12345678', now() + interval '1 minute');
select isnt(public.link_tv('12345678', ''), null, 'another browser links');
select results_eq($$ select count(*)::int, bool_or(browser = 'Browser') from private.tv_links where tv_user = pg_temp.id('living') $$, $$ values (10, true) $$, 'ten a TV; without a name it is "Browser"');
select ok(public.tv_linked(pg_temp.kept('token')), 'the one used lately stays');
select public.forget_tv(pg_temp.kept('token'));
select ok(not public.tv_linked(pg_temp.kept('token')) and not exists (select 1 from private.tv_sends where link_id = pg_temp.kept('link')::uuid), 'a browser can forget the TV; what it sent goes too');
select * from finish();
rollback;
