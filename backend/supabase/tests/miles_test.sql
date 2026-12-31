-- Nautical Miles (migration 20261231002000, decision 0031).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

update public.apps set status = 'removed' where status = 'live';
delete from public.reviews;
delete from public.shares;
delete from private.miles;
insert into auth.users (id) select md5('mi-' || g)::uuid from generate_series(1, 40) g;
create function pg_temp.who(g int) returns uuid language sql immutable as $$ select md5('mi-' || g)::uuid $$;
create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('mi-app-' || k)::uuid $$;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, owner_id)
select pg_temp.app(k), 'org.miles.' || k, repeat('c', 64), k, 'Dev', 'apk_url', 'live', k = 'adult', case when k in ('posted', 'few') then pg_temp.who(30) when k = 'own' then pg_temp.who(1) end
from unnest(array['hit','five','adult','own','posted','few','bad','fine','p1','p2','p3','p4','p5','p6','poor','mixed','loved']) k;
insert into public.versions (id, app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status)
select md5('mi-v-' || a.name)::uuid, a.id, 1, '1', 'https://example.org/a.apk', md5(a.name) || md5(a.name), a.cert_sha256, 'live' from public.apps a where a.package_name like 'org.miles.%';

-- The time of a rating is set when it's saved; the order matters here.
create function pg_temp.rates(k text, first int, n int, at timestamptz, s int default 5) returns void language sql as $$
  insert into public.reviews (user_id, app_id, stars, created_at) select pg_temp.who(g), pg_temp.app(k), s, at + g * interval '1 minute' from generate_series(first, first + n - 1) g $$;
create function pg_temp.total(g int) returns bigint language sql as $$ select coalesce(sum(miles), 0) from private.miles where user_id = pg_temp.who(g) $$;

select pg_temp.rates('hit', 1, 6, '2026-11-02'), pg_temp.rates('five', 7, 5, '2026-11-02'), pg_temp.rates('adult', 12, 8, '2026-11-02'), pg_temp.rates('own', 1, 6, '2026-11-09');
select pg_temp.rates('poor', 32, 6, '2026-11-02', 2);                                                       -- rated by many, liked by none
select pg_temp.rates('mixed', 35, 1, '2026-11-09', 1), pg_temp.rates('mixed', 1, 6, '2026-11-16', 5);        -- the first one gave one star
insert into public.likes (user_id, app_id) select pg_temp.who(g), pg_temp.app('loved') from generate_series(1, 8) g;
select private.award_miles();
select results_eq($$ select user_id from private.miles where app_id = pg_temp.app('hit') and kind = 'first_aboard' order by 1 $$,
  $$ select pg_temp.who(g) from generate_series(1, 3) g order by 1 $$, 'the first three get miles once five others followed');
select is((select count(*) from private.miles where app_id in (pg_temp.app('five'), pg_temp.app('adult'))), 0::bigint, 'five ratings are not enough, and 18+ apps do not count');
select is((select count(*) from private.miles where app_id in (pg_temp.app('poor'), pg_temp.app('loved'))), 0::bigint, 'nor an app people rate badly, nor favorites');
select is(pg_temp.total(35), 50::bigint, 'an early low rating counts like a high one');
select is((select count(*) from private.miles where app_id = pg_temp.app('own') and user_id = pg_temp.who(1)), 0::bigint, 'nobody is first aboard their own app');
select is(private.award_miles(), 0, 'running it again gives nothing twice');

delete from public.reviews where app_id = pg_temp.app('hit');
select private.award_miles();
select is((select count(*) from private.miles where app_id = pg_temp.app('hit')), 3::bigint, 'taking a rating back keeps what was earned');

-- Person 20 rates six new apps in one week and all of them take off.
insert into public.reviews (user_id, app_id, stars, created_at) select pg_temp.who(20), pg_temp.app('p' || g), 5, timestamptz '2026-11-17' + g * interval '1 hour' from generate_series(1, 6) g;
select pg_temp.rates('p' || g, 21, 6, '2026-12-01') from generate_series(1, 6) g;
select private.award_miles();
select is(pg_temp.total(20), 250::bigint, 'only the first five ratings of a week count');

insert into public.installs (device_id, app_id) select gen_random_uuid(), pg_temp.app('posted') from generate_series(1, 10);
insert into public.installs (device_id, app_id) select md5('same')::uuid, pg_temp.app('few') from generate_series(1, 30);
select private.award_miles();
select results_eq($$ select app_id, miles from private.miles where kind = 'good_post' $$, $$ values (pg_temp.app('posted'), 100) $$, 'a posted app counts from ten devices, not ten installs of one');

-- Person 32 shares six apps in one week, one of them twice, then an 18+ one; person 33 shares one of them too.
insert into public.shares (user_id, app_id, channel, created_at)
select pg_temp.who(32), pg_temp.app(k), 'tv_qr', timestamptz '2026-11-17' + n * interval '1 hour' from unnest(array['p1', 'p1', 'p2', 'p3', 'p4', 'p5', 'p6']) with ordinality x (k, n);
insert into public.shares (user_id, app_id, channel, created_at) values
  (pg_temp.who(32), pg_temp.app('adult'), 'link', '2026-11-25'), (pg_temp.who(33), pg_temp.app('p1'), 'link', '2026-11-25');
insert into public.reports (user_id, app_id, version_id, kind) select pg_temp.who(31), pg_temp.app('bad'), md5('mi-v-bad')::uuid, 'broken';
insert into private.version_withdrawals (version_id, reason, withdrawn_at) values (md5('mi-v-bad')::uuid, 'Broken', now() + interval '1 hour');
select private.award_miles();
select results_eq($$ select app_id from private.miles where kind = 'shared' and user_id = pg_temp.who(32) order by id $$,
  $$ select a from unnest(array[pg_temp.app('p1'), pg_temp.app('p2'), pg_temp.app('p3'), pg_temp.app('p4'), pg_temp.app('p5')]) a $$, 'sharing pays once per app, five a week, nothing 18+');
select is((select sum(miles) from private.miles where kind = 'shared'), 60::bigint, 'ten miles each');
select is(pg_temp.total(31), 0::bigint, 'reports no longer earn miles');

-- Person 33 shared p1. Person 38 rates it after opening that link, as does 39; 36 rated it long ago, and 37 never did.
select public.allocate_short_code('app', pg_temp.app(k)) from unnest(array['p1', 'fine']) k;
create temp table link as select (select short_code::text from public.apps where id = pg_temp.app('p1')) as code,
  (select short_code::text from public.apps where id = pg_temp.app('fine')) as other, (select ref_code from public.users where id = pg_temp.who(33)) as ref;
grant select on link to authenticated;
select pg_temp.rates('p1', 36, 1, '2026-12-01');
insert into public.reviews (user_id, app_id, stars, created_at) values
  (pg_temp.who(38), pg_temp.app('p1'), 2, now()), (pg_temp.who(39), pg_temp.app('p1'), 5, now()), (pg_temp.who(33), pg_temp.app('p1'), 5, now()), (pg_temp.who(38), pg_temp.app('fine'), 5, now());
create function pg_temp.credit(g int, c text, r text) returns void language plpgsql as $$ begin
  perform set_config('request.jwt.claims', json_build_object('sub', pg_temp.who(g))::text, true); perform public.credit_share(c, r); end $$;
grant execute on all functions in schema pg_temp to authenticated;
set local role authenticated;
select pg_temp.credit(g, code, ref) from link, unnest(array[33, 36, 37, 38, 39, 39]) g;
select pg_temp.credit(38, other, ref), pg_temp.credit(38, 'nope', ref), pg_temp.credit(38, code, 'ffffffffff') from link;
reset role;
select results_eq($$ select friend_id from private.share_credits where sharer_id = pg_temp.who(33) order by 1 $$, $$ select pg_temp.who(g) from unnest(array[38, 39]) g order by 1 $$,
  'a new rating counts for the sharer; not their own, an old one, none at all, or an app they never shared');
select private.award_miles();
select results_eq($$ select app_id, miles from private.miles where kind = 'shipmate' $$, $$ values (pg_temp.app('p1'), 50) $$, 'and pays once per app, whatever stars the friend gave');

-- Person 34 installs an 18+ app, then six others, one of them twice.
create function pg_temp.installs(g int, a uuid) returns void language plpgsql as $$ begin
  perform set_config('request.jwt.claims', json_build_object('sub', pg_temp.who(g))::text, true); perform public.earn_install(a); end $$;
grant execute on all functions in schema pg_temp to authenticated;
create temp table cargo as select n, pg_temp.app(k) as app from unnest(array['adult', 'p1', 'p1', 'p2', 'p3', 'p4', 'p5', 'p6']) with ordinality x (k, n);
grant select on cargo to authenticated;
set local role authenticated;
do $$ declare c record; begin for c in select * from cargo order by n loop perform pg_temp.installs(34, c.app); end loop; end $$;
reset role;
select results_eq($$ select app_id, miles from private.miles where kind = 'installed' order by id $$, $$ select pg_temp.app('p' || g), 5 from generate_series(1, 5) g $$, 'installing pays once per app, five a week, nothing 18+');
update private.miles set earned_at = earned_at - interval '7 days' where kind = 'installed';
set local role authenticated;
select pg_temp.installs(34, app) from cargo where n = 8;
reset role;
select is(pg_temp.total(34), 30::bigint, 'and again the week after');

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
select throws_ok($$ select * from private.share_credits $$, '42501', null, 'or see who came through whom');
set local role anon;
select throws_ok($$ select public.my_miles() $$, '42501', null, 'without an account there is nothing to see');
reset role;
select * from finish();
rollback;
