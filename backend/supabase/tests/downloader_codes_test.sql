-- Downloader codes (decision 0025).
begin;
create extension if not exists pgtap with schema extensions;
select plan(24);

insert into public.apps (id, package_name, cert_sha256, name, developer_name, source_type, status, is_adult)
select ('00000000-0000-4000-8000-0000000dc00' || n)::uuid, 'com.dlcode.app' || n, repeat(n::text, 64), 'App ' || n, 'Dev', 'apk_url', st::public.listing_status, adult
from (values (1, 'live', false), (2, 'live', false), (3, 'live', true), (4, 'removed', false)) v (n, st, adult);
insert into public.short_codes (code, kind, ref_id) values
  ('48311', 'app', '00000000-0000-4000-8000-0000000dc001'), ('48312', 'app', '00000000-0000-4000-8000-0000000dc002');
update public.apps set short_code = '48311' where id = '00000000-0000-4000-8000-0000000dc001';
update public.apps set short_code = '48312' where id = '00000000-0000-4000-8000-0000000dc002';
insert into private.downloader_codes (code, app_id) values
  ('5038271', '00000000-0000-4000-8000-0000000dc001'),
  ('48312',   '00000000-0000-4000-8000-0000000dc001'),   -- also app 2's FreeSail code
  ('48311',   '00000000-0000-4000-8000-0000000dc001'),   -- the same app's own FreeSail code
  ('5038273', '00000000-0000-4000-8000-0000000dc003'),
  ('5038274', '00000000-0000-4000-8000-0000000dc004');

set local role anon;
select results_eq($$ select source, kind::text, name, short_code from public.lookup_codes('5038271') $$,
  $$ values ('downloader', 'app', 'App 1', '48311') $$, 'a Downloader code finds its app');
select results_eq($$ select source, name from public.lookup_codes('48312') $$,
  $$ values ('freesail', 'App 2'), ('downloader', 'App 1') $$, 'a number that is both finds both, the FreeSail code first');
select results_eq($$ select source, name from public.lookup_codes('48311') $$,
  $$ values ('freesail', 'App 1') $$, 'the same app is only listed once');
select is_empty($$ select * from public.lookup_codes('5038273') $$, 'not an 18+ app');
select is_empty($$ select * from public.lookup_codes('5038274') $$, 'not a removed app');
select is_empty($$ select * from public.lookup_codes('5038279') $$, 'an unknown code finds nothing');
select is_empty($$ select * from public.lookup_codes('not a code') $$, 'junk finds nothing without an error');
select is_empty($$ select * from public.lookup_codes(null) $$, 'nor does nothing at all');

-- TVs up to 0.14.0.
select results_eq($$ select kind::text, id from public.lookup_code('5038271') $$,
  $$ values ('app', '00000000-0000-4000-8000-0000000dc001'::uuid) $$, 'the old lookup finds Downloader codes too');
select results_eq($$ select kind::text, id from public.lookup_code('48312') $$,
  $$ values ('app', '00000000-0000-4000-8000-0000000dc002'::uuid) $$, 'and gives one answer, the FreeSail code''s');

-- Search, on the TV and the website.
select results_eq($$ select name from public.search_apps('5038271') $$, $$ values ('App 1') $$, 'search finds a Downloader code');
select results_eq($$ select name from public.search_apps(' 5038271 ', p_sort => 'popular') $$, $$ values ('App 1') $$, 'in any order, with spaces around it');
select results_eq($$ select name from public.search_apps('48312') $$, $$ values ('App 2'), ('App 1') $$, 'the FreeSail code comes first');
select results_eq($$ select name from public.search_apps('48312', p_limit => 1, p_cursor => (select cursor from public.search_apps('48312', p_limit => 1))) $$,
  $$ values ('App 1') $$, 'and the next page has the other');
select is_empty($$ select * from public.search_apps('503827') $$, 'part of a code finds nothing');
select is_empty($$ select * from public.search_apps('5038273', p_adult => true) $$, 'not an 18+ app');
select is_empty($$ select * from public.search_apps('5038274') $$, 'not a removed app');
select throws_ok('select * from private.downloader_codes', '42501', null, 'visitors can''t read the list');
select throws_ok($$ insert into private.downloader_codes (code, app_id) values ('5038275', '00000000-0000-4000-8000-0000000dc001') $$,
  '42501', null, 'or add to it');
reset role;
set local role authenticated;
select throws_ok('select * from private.downloader_codes', '42501', null, 'nor can someone signed in');
reset role;

select ok(public.is_reserved_code('5038271'), 'FreeSail won''t give that number to another app');
select ok(not public.is_reserved_code('5038279'), 'other numbers stay free');
select throws_ok($$ insert into private.downloader_codes (code, app_id) values ('5038271', '00000000-0000-4000-8000-0000000dc002') $$,
  '23505', null, 'a Downloader code belongs to one app');
select throws_ok($$ insert into private.downloader_codes (code, app_id) values ('12a45', '00000000-0000-4000-8000-0000000dc002') $$,
  '23514', null, 'and is 5 to 7 digits');
select * from finish();
rollback;
