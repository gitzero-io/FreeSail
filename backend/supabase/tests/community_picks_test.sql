-- Crew picks, chosen by the owner (migration 20261231008000, decision 0035).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();
delete from private.crew_picks;

create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('cp-app-' || k)::uuid $$;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, tv_ready)
select pg_temp.app(k), case when k <> 'mac' then 'org.picks.' || k end, case when k <> 'mac' then repeat('c', 64) end, k, 'Dev', 'apk_url', s::public.listing_status, k = 'adult', k <> 'phone'
from (values ('one', 'live'), ('two', 'live'), ('three', 'live'), ('phone', 'live'), ('mac', 'live'), ('adult', 'live'), ('draft', 'draft')) v (k, s);
insert into public.versions (app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status, scan_status)
select a.id, 1, '1', 'https://example.org/a.apk', md5(a.name) || md5(a.name), a.cert_sha256, 'live', 'clean' from public.apps a where a.package_name like 'org.picks.%';
insert into public.downloads (app_id, platform, kind, url, status) values (pg_temp.app('mac'), 'macos', 'store', 'https://apps.apple.com/app/id1', 'live');
select public.allocate_short_code('app', pg_temp.app(k)) from unnest(array['one', 'two', 'three', 'phone', 'mac', 'adult', 'draft']) k;
create function pg_temp.codes(variadic k text[]) returns text[] language sql as $$
  select array_agg(a.short_code::text order by x.n) from unnest(k) with ordinality x (k, n) join public.apps a on a.id = pg_temp.app(x.k) $$;
insert into auth.users (id) values (md5('cp-fan')::uuid);
insert into public.likes (user_id, app_id) values (md5('cp-fan')::uuid, pg_temp.app('three'));

select is_empty($$ select * from public.community_picks() $$, 'without picks there is nothing: favorites don''t fill in');
select results_eq($$ select pick::int, name from private.set_crew_picks(pg_temp.codes('two', 'phone', 'mac', 'one')) $$,
  $$ values (1, 'two'), (2, 'phone'), (3, 'mac'), (4, 'one') $$, 'the owner names them in order');
set local role anon;
select results_eq($$ select rank, name from public.community_picks() $$, $$ values (1::bigint, 'two'), (2, 'one') $$, 'a TV gets the ones it can install');
select results_eq($$ select name from public.community_picks(50, true) $$, array['two', 'phone', 'mac', 'one'], 'the website all of them');
select is((select count(*)::int from public.community_picks(1, true)), 1, 'the limit holds');
select throws_ok($$ select * from private.set_crew_picks('{}') $$, '42501', null, 'visitors can''t choose');
reset role;

select throws_like(format('select * from private.set_crew_picks(%L)', pg_temp.codes('one', k)), 'not_pickable%', k || ' can''t be picked') from unnest(array['adult', 'draft']) k;
select throws_like($$ select * from private.set_crew_picks('{nope}') $$, 'not_pickable%', 'nor a code nobody has');
select throws_ok($$ select * from private.set_crew_picks(pg_temp.codes('one', 'one')) $$, 'P0001', 'picked_twice', 'nor one twice');
select is((select count(*)::int from private.crew_picks), 4, 'a refused list changes nothing');

update public.apps set is_adult = true where id = pg_temp.app('two');
update public.apps set status = 'removed' where id = pg_temp.app('one');
select results_eq($$ select name from public.community_picks(50, true) $$, array['phone', 'mac'], 'a pick that becomes 18+ or is removed goes away by itself');
select is((select count(*)::int from private.set_crew_picks('{}')), 0, 'and an empty list clears them');

select * from finish();
rollback;
