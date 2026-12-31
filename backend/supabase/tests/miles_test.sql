-- Nautical Miles (migration 20261231002000, decision 0031).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

update public.apps set status = 'removed' where status = 'live';
delete from public.likes;
delete from private.miles;
insert into auth.users (id) select md5('mi-' || g)::uuid from generate_series(1, 40) g;
create function pg_temp.who(g int) returns uuid language sql immutable as $$ select md5('mi-' || g)::uuid $$;
create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('mi-app-' || k)::uuid $$;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, owner_id)
select pg_temp.app(k), 'org.miles.' || k, repeat('c', 64), k, 'Dev', 'apk_url', 'live', k = 'adult', case when k in ('posted', 'few') then pg_temp.who(30) when k = 'own' then pg_temp.who(1) end
from unnest(array['hit','five','adult','own','posted','few','bad','fine','p1','p2','p3','p4','p5','p6']) k;
insert into public.versions (id, app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status)
select md5('mi-v-' || a.name)::uuid, a.id, 1, '1', 'https://example.org/a.apk', md5(a.name) || md5(a.name), a.cert_sha256, 'live' from public.apps a where a.package_name like 'org.miles.%';

-- The time of a like is set by a trigger; the order matters here.
alter table public.likes disable trigger user;
create function pg_temp.likes(k text, first int, n int, at timestamptz) returns void language sql as $$
  insert into public.likes (user_id, app_id, created_at) select pg_temp.who(g), pg_temp.app(k), at + g * interval '1 minute' from generate_series(first, first + n - 1) g $$;
create function pg_temp.total(g int) returns bigint language sql as $$ select coalesce(sum(miles), 0) from private.miles where user_id = pg_temp.who(g) $$;

select pg_temp.likes('hit', 1, 6, '2026-11-02'), pg_temp.likes('five', 7, 5, '2026-11-02'), pg_temp.likes('adult', 12, 8, '2026-11-02'), pg_temp.likes('own', 1, 6, '2026-11-09');
select private.award_miles();
select results_eq($$ select user_id from private.miles where app_id = pg_temp.app('hit') and kind = 'first_aboard' order by 1 $$,
  $$ select pg_temp.who(g) from generate_series(1, 3) g order by 1 $$, 'the first three get miles once five others followed');
select is((select count(*) from private.miles where app_id in (pg_temp.app('five'), pg_temp.app('adult'))), 0::bigint, 'five favorites are not enough, and 18+ apps do not count');
select is((select count(*) from private.miles where app_id = pg_temp.app('own') and user_id = pg_temp.who(1)), 0::bigint, 'nobody is first aboard their own app');
select is(private.award_miles(), 0, 'running it again gives nothing twice');

delete from public.likes where app_id = pg_temp.app('hit');
select private.award_miles();
select is((select count(*) from private.miles where app_id = pg_temp.app('hit')), 3::bigint, 'taking a favorite back keeps what was earned');

-- Person 20 favorites six new apps in one week and all of them take off.
insert into public.likes (user_id, app_id, created_at) select pg_temp.who(20), pg_temp.app('p' || g), timestamptz '2026-11-17' + g * interval '1 hour' from generate_series(1, 6) g;
select pg_temp.likes('p' || g, 21, 6, '2026-12-01') from generate_series(1, 6) g;
select private.award_miles();
select is(pg_temp.total(20), 250::bigint, 'only the first five favorites of a week count');

insert into public.installs (device_id, app_id) select gen_random_uuid(), pg_temp.app('posted') from generate_series(1, 10);
insert into public.installs (device_id, app_id) select md5('same')::uuid, pg_temp.app('few') from generate_series(1, 30);
select private.award_miles();
select results_eq($$ select app_id, miles from private.miles where kind = 'good_post' $$, $$ values (pg_temp.app('posted'), 100) $$, 'a posted app counts from ten devices, not ten installs of one');

insert into public.reports (user_id, app_id, version_id, kind) select pg_temp.who(31), pg_temp.app(k), md5('mi-v-' || k)::uuid, 'broken' from unnest(array['bad', 'fine']) k;
insert into private.version_withdrawals (version_id, reason, withdrawn_at) values (md5('mi-v-bad')::uuid, 'Broken', now() + interval '1 hour');
select private.award_miles();
select results_eq($$ select app_id from private.miles where kind = 'right_report' $$, $$ values (pg_temp.app('bad')) $$, 'a report pays only when the version was withdrawn afterwards');

select results_eq($$ select r.rank from (values (0), (49), (50), (249), (250), (999), (1000), (90000)) v(m), private.miles_rank(v.m) r order by v.m $$,
  array['deckhand','deckhand','sailor','sailor','navigator','navigator','captain','captain'], 'the ranks start where they should');

set local role authenticated;
select set_config('request.jwt.claims', json_build_object('sub', md5('mi-20')::uuid)::text, true);
select is(public.my_miles() - 'latest', '{"total": 250, "rank": "navigator", "next_rank": "captain", "next_at": 1000}'::jsonb, 'someone sees their total and what comes next');
select is(jsonb_array_length(public.my_miles() -> 'latest'), 5, 'and what it was for');
select set_config('request.jwt.claims', json_build_object('sub', md5('mi-40')::uuid)::text, true);
select is(public.my_miles(), '{"total": 0, "rank": "deckhand", "next_rank": "sailor", "next_at": 50, "latest": []}'::jsonb, 'everyone starts as a deckhand');
select throws_ok($$ select * from private.miles $$, '42501', null, 'the list of everyone''s miles is not readable');
select throws_ok($$ select private.award_miles() $$, '42501', null, 'nobody can hand them out');
set local role anon;
select throws_ok($$ select public.my_miles() $$, '42501', null, 'without an account there is nothing to see');
reset role;
select * from finish();
rollback;
