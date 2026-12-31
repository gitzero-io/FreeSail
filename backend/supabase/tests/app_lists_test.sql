-- The apps on a TV as a code (decision 0040, issue #126).
begin;
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select plan(20);
insert into auth.users (id, is_anonymous) values (md5('al-1')::uuid, true), (md5('al-2')::uuid, true);
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult)
select md5('al-' || k)::uuid, 'org.al.' || k, repeat('d', 64), 'Zal ' || k, 'Dev', 'github', st::public.listing_status, adult
from (values ('one', 'live', false), ('two', 'live', false), ('grown', 'live', true), ('draft', 'draft', false)) v(k, st, adult);
create temp table c (n int primary key, code text);
grant all on c to anon, authenticated;
create function pg_temp.ids(variadic k text[]) returns uuid[] language sql as $$ select array_agg(md5('al-' || x)::uuid) from unnest(k) x $$;
create function pg_temp.shown(p_n int) returns text[] language sql as $$
  select coalesce(array_agg(a.name order by a.name), '{}') from c, public.lookup_codes(c.code) l, public.app_list(l.id) i(id), public.apps a where c.n = p_n and a.id = i.id $$;

grant execute on function pg_temp.ids(text[]), pg_temp.shown(int) to anon, authenticated;

set local role anon;
select throws_ok($$ select public.save_app_list('{}') $$, '42501', null, 'an account is needed');
reset role;
set local role authenticated;
select set_config('request.jwt.claims', json_build_object('sub', md5('al-1')::uuid, 'role', 'authenticated')::text, true);
insert into c select 1, public.save_app_list(pg_temp.ids('two', 'one', 'grown', 'draft', 'nothing'));
select matches((select code from c where n = 1), '^[0-9]{7}$', 'a code of 7 digits');
select set_config('request.jwt.claims', json_build_object('sub', md5('al-2')::uuid, 'role', 'authenticated')::text, true);
insert into c select 2, public.save_app_list(pg_temp.ids('two'));
select isnt((select code from c where n = 1), (select code from c where n = 2), 'another account, another code');

reset role; set local role anon;
select is(pg_temp.shown(1), array['Zal one', 'Zal two'], 'the live apps, without 18+');
select is(pg_temp.shown(2), array['Zal two'], 'each its own');
select results_eq($$ select l.source, l.kind::text, l.name, l.short_code from public.lookup_codes((select code from c where n = 1)) l $$,
  $$ select 'freesail', 'stack', 'Apps on a TV', code from c where n = 1 $$, 'Enter code finds it, without saying whose it is');
select is((select kind::text from public.lookup_code((select code from c where n = 1))), 'stack', 'older TVs too');
select throws_ok($$ select * from private.app_lists $$, '42501', null, 'the table itself is closed');
select throws_ok($$ select public.stop_app_list() $$, '42501', null, 'and only its account can stop it');
reset role;

set local role authenticated;
select set_config('request.jwt.claims', json_build_object('sub', md5('al-1')::uuid, 'role', 'authenticated')::text, true);
select is(public.save_app_list(pg_temp.ids('one')), (select code from c where n = 1), 'saved again: the same code');
select is(pg_temp.shown(1), array['Zal one'], 'with the new list');
select throws_ok($$ select public.save_app_list((select array_agg(gen_random_uuid()) from generate_series(1, 1001))) $$, '22023', 'too_many_apps', 'no endless lists');
select lives_ok($$ select public.stop_app_list() $$, 'sharing stops');
select is((select count(*)::int from public.lookup_codes((select code from c where n = 1))), 0, 'its code finds nothing');
select is(pg_temp.shown(2), array['Zal two'], 'the other list stays');
select is(public.save_app_list(pg_temp.ids('two')), (select code from c where n = 1), 'sharing again: still the same code');
select is(pg_temp.shown(1), array['Zal two'], 'and only what is saved now');
reset role;

update public.apps set status = 'removed' where id = md5('al-two')::uuid;
select is(pg_temp.shown(1), '{}'::text[], 'a withdrawn app goes from lists');
delete from auth.users where id = md5('al-1')::uuid;
select is((select count(*)::int from private.app_lists where user_id = md5('al-1')::uuid), 0, 'an account takes its list along');
select isnt((select retired_at from public.short_codes where code = (select code from c where n = 1)), null, 'and its code is retired');
select * from finish();
rollback;
