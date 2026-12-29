-- What the posting page and My posts read (decision 0021, step 3).
begin;
create extension if not exists pgtap with schema extensions;
select plan(11);
insert into auth.users (id) values ('00000000-0000-0000-0000-00000000aa01'), ('00000000-0000-0000-0000-00000000aa02');
update private.post_settings set other_systems = false;
insert into public.apps (id, name, developer_name, owner_id, status, source_type)
values ('00000000-0000-0000-0000-0000000000f1', 'Quartz Heron', 'D', '00000000-0000-0000-0000-00000000aa01', 'review', 'github');
insert into public.posts (id, user_id, app_id, kind, status) values
  ('00000000-0000-0000-0000-0000000000e1', '00000000-0000-0000-0000-00000000aa01', '00000000-0000-0000-0000-0000000000f1', 'new_app', 'review'),
  ('00000000-0000-0000-0000-0000000000e2', '00000000-0000-0000-0000-00000000aa01', '00000000-0000-0000-0000-0000000000f1', 'update', 'draft');
insert into public.downloads (app_id, post_id, platform, kind, url) values
  ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000e1', 'ios', 'store', 'https://apps.apple.com/app/id1'),
  ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000e1', 'web', 'web', 'https://x.org/');

set local role authenticated;
select set_config('request.jwt.claims', '{"role":"authenticated","sub":"00000000-0000-0000-0000-00000000aa01"}', true);
select ok(not public.other_systems_open(), 'closed at first');
select is((select count(*)::int from public.my_posts()), 1, 'your posts, without drafts');
select is((select name from public.my_posts()), 'Quartz Heron', 'with the name of a project without an Android version');
select is((select platforms::text from public.my_posts()), '{ios,web}', 'and its systems');
select is((select count(*)::int from public.apps where name = 'Quartz Heron'), 0, 'which the apps table still hides');
select set_config('request.jwt.claims', '{"role":"authenticated","sub":"00000000-0000-0000-0000-00000000aa02"}', true);
select is((select count(*)::int from public.my_posts()), 0, 'nobody else''s');
reset role;
update public.users set role = 'moderator' where id = '00000000-0000-0000-0000-00000000aa02';
set local role authenticated;
select ok(public.other_systems_open(), 'open to a moderator');
reset role;
update private.post_settings set other_systems = true;
set local role anon;
select set_config('request.jwt.claims', '{"role":"anon"}', true);
select ok(public.other_systems_open(), 'open to all once switched on');
select throws_ok('select * from public.my_posts()', '42501', null, 'my_posts needs an account');
reset role;
select is((select provolatile::text from pg_proc where proname = 'my_posts'), 's', 'it only reads');
select is((select provolatile::text from pg_proc where proname = 'other_systems_open'), 's', 'so does the switch check');
select * from finish();
rollback;
