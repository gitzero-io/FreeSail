-- Crew picks: the owner's own list (migration 20261231008000, decision 0035).
begin;
create extension if not exists pgtap with schema extensions;
select no_plan();

delete from private.crew_picks;
create function pg_temp.app(k text) returns uuid language sql immutable as $$ select md5('cp-app-' || k)::uuid $$;
insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult, tv_ready, like_count)
select pg_temp.app(k), 'org.picks.' || k, repeat('c', 64), k, 'Dev', 'apk_url', s::public.listing_status, k = 'adult', k <> 'phone', likes
from (values ('second', 'live', 50), ('first', 'live', 0), ('phone', 'live', 0), ('draft', 'draft', 0), ('adult', 'live', 0), ('loved', 'live', 9000)) v(k, s, likes);
insert into private.crew_picks (app_id, position)
select pg_temp.app(k), p from (values ('first', 1), ('phone', 2), ('second', 3), ('draft', 4), ('adult', 5)) v(k, p);

set local role anon;
select results_eq($$ select rank, name from public.community_picks() $$, $$ values (1::bigint, 'first'), (2::bigint, 'second') $$,
  'only chosen apps, in the chosen order; favorites, drafts, phone-only and 18+ apps change nothing');
select results_eq($$ select name from public.community_picks(p_every => true) $$, array['first', 'phone', 'second'], 'the website gets phone apps too');
select results_eq($$ select name, is_adult from public.community_picks(p_adult => true) $$, $$ values ('first', false), ('second', false), ('adult', true) $$,
  '18+ apps only for those who ask, and marked');
select results_eq($$ select name from public.community_picks(1) $$, array['first'], 'the limit holds');
select throws_ok($$ select * from private.crew_picks $$, '42501', null, 'the list itself is closed');
reset role;

select * from finish();
rollback;
