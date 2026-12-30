-- Community picks (migration 20261224001000, decision 0015).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();

-- Only this test's apps, whatever the local database holds.
update public.apps set status = 'removed' where status = 'live';
insert into auth.users (id) select md5('cp-' || g)::uuid from generate_series(1, 40) g;

create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('cp-app-' || k)::uuid $$;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult)
select pg_temp.app(k), 'org.picks.' || k, repeat('c', 64), k, 'Dev', 'apk_url', s::public.listing_status, k = 'adult'
from (values ('liked','live'), ('rated','live'), ('allround','live'), ('one','live'), ('broken','live'), ('bad','live'),
             ('installs','live'), ('draft','draft'), ('adult','live')) v(k, s);
insert into public.versions (id, app_id, version_code, version_name, apk_url, file_sha256, cert_sha256, status)
select md5('cp-v-' || a.name)::uuid, a.id, 1, '1', 'https://example.org/a.apk', md5(a.name) || md5(a.name), a.cert_sha256, 'live' from public.apps a where a.package_name like 'org.picks.%';

create function pg_temp.likes(k text, n int) returns void language sql as $$
  insert into public.likes (user_id, app_id) select md5('cp-' || g)::uuid, pg_temp.app(k) from generate_series(1, n) g $$;
create function pg_temp.stars(k text, n int, s int, body text default null) returns void language sql as $$
  insert into public.reviews (user_id, app_id, stars, body) select md5('cp-' || g)::uuid, pg_temp.app(k), s, body from generate_series(1, n) g $$;
create function pg_temp.says(k text, n int, what text, first int default 1) returns void language sql as $$
  insert into public.reports (user_id, app_id, version_id, kind)
  select md5('cp-' || g)::uuid, pg_temp.app(k), md5('cp-v-' || k)::uuid, what::public.report_kind from generate_series(first, first + n - 1) g $$;
create function pg_temp.installs(k text, n int) returns void language sql as $$
  insert into public.installs (device_id, app_id) select gen_random_uuid(), pg_temp.app(k) from generate_series(1, n) $$;

select pg_temp.likes('liked', 10), pg_temp.says('liked', 1, 'broken');
select pg_temp.stars('rated', 4, 5);
select pg_temp.likes('allround', 8), pg_temp.stars('allround', 5, 5, 'Great'), pg_temp.says('allround', 2, 'working'), pg_temp.installs('allround', 10);
select pg_temp.likes('one', 1), pg_temp.stars('one', 1, 5), pg_temp.installs('one', 30);
select pg_temp.likes('broken', 20), pg_temp.says('broken', 1, 'working'), pg_temp.says('broken', 2, 'broken', 2);
select pg_temp.likes('bad', 20), pg_temp.stars('bad', 10, 1);
select pg_temp.installs('installs', 500);
select pg_temp.likes('draft', 10), pg_temp.likes('adult', 10);

set local role anon;
select results_eq($$ select name from public.community_picks() $$, array['allround', 'liked', 'rated'],
  'several kinds of approval beat more likes, and one broken report doesn''t rule an app out; one person, bad ratings, broken, installs alone, drafts and 18+ stay out');
select results_eq($$ select rank, like_count, rating_avg, rating_count from public.community_picks(1) $$,
  $$ values (1::bigint, 8, 5.00::numeric, 5) $$, 'the limit holds, and the numbers for the card are there');
reset role;

select pg_temp.installs('liked', 200);
select is((select name from public.community_picks(1)), 'allround', 'a flood of installs doesn''t buy the top place');

select * from finish();
rollback;
