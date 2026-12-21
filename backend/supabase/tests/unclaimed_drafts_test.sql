-- An app we seeded as an unpublished draft has no owner. Posting the same
-- package and signing cert must be rejected cleanly (app_pending_elsewhere),
-- not fall through to "new app" and hit the unique key on insert.
begin;
create extension if not exists pgtap with schema extensions;
select plan(4);

insert into auth.users (id) values ('00000000-0000-0000-0000-0000000000c1');

insert into public.apps (package_name, cert_sha256, name, description, tags, developer_name, status, source_type, source_url)
values ('org.example.seeddraft', repeat('5e', 32), 'Seed draft', 'Seeded, not yet published.',
        '{tools}', 'Example', 'draft', 'apk_url', 'https://example.org');

select is((select owner_id from public.apps where package_name = 'org.example.seeddraft'), null,
  'fixture: the seeded draft has no owner');

select is(
  public.classify_submission('org.example.seeddraft', repeat('5e', 32), repeat('f9', 32), 1,
                             '00000000-0000-0000-0000-0000000000c1'),
  '{"outcome": "reject", "reason": "app_pending_elsewhere"}'::jsonb,
  'same package and cert as an unclaimed draft -> app_pending_elsewhere');

select is(
  public.classify_submission('org.example.seeddraft', repeat('5e', 32), repeat('f9', 32), 1, null),
  '{"outcome": "reject", "reason": "app_pending_elsewhere"}'::jsonb,
  'no user id either -> still app_pending_elsewhere');

-- A different cert is a different app; the draft does not block it.
select is(
  public.classify_submission('org.example.seeddraft', repeat('6f', 32), repeat('fa', 32), 1,
                             '00000000-0000-0000-0000-0000000000c1') ->> 'outcome',
  'new_app',
  'different cert -> new app, as before');

select * from finish();
rollback;
