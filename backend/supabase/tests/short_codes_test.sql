-- pgTAP tests for short codes (migration 02). Run: supabase test db
begin;
create extension if not exists pgtap with schema extensions;
select plan(38);

-- ---------------------------------------------------------------------------
-- Reserved codes
-- ---------------------------------------------------------------------------
select ok(public.is_reserved_code(c), c || ' is reserved')
from unnest(array[
  '00000', '11111', '99999', '7777777',   -- repeated digit
  '12345', '54321', '01234', '3456789',   -- runs
  '12121', '123123', '696969',            -- repeating patterns
  '69420', '80085', '8675309'             -- explicit list
]) as c;

select ok(not public.is_reserved_code(c), c || ' is not reserved')
from unnest(array['48213', '90817', '120934', '5038271']) as c;

select throws_ok(
  $$ insert into public.short_codes (code, kind, ref_id) values ('11111', 'app', gen_random_uuid()) $$,
  'P0001', 'code_reserved',
  'a reserved code cannot be inserted into the registry directly'
);

-- ---------------------------------------------------------------------------
-- Scrambling
-- ---------------------------------------------------------------------------
select is(
  (select count(distinct private.scramble(n, 5)) from generate_series(0, 99999) n),
  100000::bigint,
  'scramble is one-to-one over the whole 5-digit space'
);

select ok(
  (select max(private.scramble(n, 5)) from generate_series(0, 99999) n) < 100000,
  'scramble stays inside the 5-digit space'
);

select ok(
  (select count(*) from generate_series(0, 9998) n
   where abs(private.scramble(n + 1, 5) - private.scramble(n, 5)) <= 1) < 50,
  'consecutive counters almost never give neighbouring codes'
);

-- ---------------------------------------------------------------------------
-- Allocation
-- ---------------------------------------------------------------------------
insert into public.apps (package_name, cert_sha256, name, developer_name, source_type)
select 'org.test.app' || g, repeat('a', 64), 'App ' || g, 'Dev', 'apk_url'
from generate_series(1, 10000) g;

create temp table alloc as
select a.id, public.allocate_short_code('app', a.id) as code
from public.apps a where a.package_name like 'org.test.app%';

select is((select count(distinct code) from alloc), 10000::bigint, '10,000 allocations give 10,000 distinct codes');
select is((select count(*) from alloc where public.is_reserved_code(code)), 0::bigint, 'no reserved code is allocated');
select is((select count(*) from alloc where char_length(code) <> 5), 0::bigint, 'early allocations are 5 digits');
select is(
  (select count(*) from alloc join public.apps a using (id) where a.short_code is distinct from alloc.code),
  0::bigint,
  'apps.short_code is set to the allocated code'
);
select is(
  (select count(*) from alloc join public.short_codes c on c.code = alloc.code
   where c.kind = 'app' and c.ref_id = alloc.id and not c.is_custom),
  10000::bigint,
  'every allocation has a matching registry row'
);

select throws_ok(
  format($$ select public.allocate_short_code('app', %L) $$, (select id from alloc limit 1)),
  'P0001', 'already_has_code',
  'an app cannot get a second code'
);

-- Rollover: pretend 70% of the 5-digit space is used.
update private.code_allocator set next_counter = 70000 where length = 5;
insert into public.apps (package_name, cert_sha256, name, developer_name, source_type)
values ('org.test.rollover', repeat('b', 64), 'Rollover', 'Dev', 'apk_url');
select is(
  char_length(public.allocate_short_code('app', (select id from public.apps where package_name = 'org.test.rollover'))),
  6,
  'allocation moves to 6 digits once 70% of 5 digits is used'
);

-- ---------------------------------------------------------------------------
-- Custom codes
-- ---------------------------------------------------------------------------
insert into auth.users (id) values ('00000000-0000-0000-0000-0000000000a1');
insert into public.apps (package_name, cert_sha256, name, developer_name, source_type)
values ('org.test.custom', repeat('c', 64), 'Custom', 'Dev', 'apk_url'),
       ('org.test.custom2', repeat('c', 64), 'Custom 2', 'Dev', 'apk_url');

select throws_ok(
  $$ select public.claim_custom_code('48213', 'app',
       (select id from public.apps where package_name = 'org.test.custom'),
       '00000000-0000-0000-0000-0000000000a1') $$,
  'P0001', 'custom_code_not_allowed',
  'custom code refused before the first approved post'
);

update public.users set approved_post_count = 1 where id = '00000000-0000-0000-0000-0000000000a1';

select throws_ok(
  $$ select public.claim_custom_code('4821', 'app',
       (select id from public.apps where package_name = 'org.test.custom'),
       '00000000-0000-0000-0000-0000000000a1') $$,
  'P0001', 'code_invalid',
  'a 4-digit custom code is invalid'
);

select throws_ok(
  $$ select public.claim_custom_code('12345', 'app',
       (select id from public.apps where package_name = 'org.test.custom'),
       '00000000-0000-0000-0000-0000000000a1') $$,
  'P0001', 'code_reserved',
  'a reserved custom code is refused'
);

select throws_ok(
  format($$ select public.claim_custom_code(%L, 'app',
       (select id from public.apps where package_name = 'org.test.custom'),
       '00000000-0000-0000-0000-0000000000a1') $$, (select code from alloc limit 1)),
  'P0001', 'code_taken',
  'a code already in use is refused'
);

-- Pick a free, non-reserved code for the happy path.
create temp table claimed as
select public.claim_custom_code(
  (select lpad(n::text, 7, '0') from generate_series(5038271, 5039271) n
   where not public.is_reserved_code(lpad(n::text, 7, '0'))
     and not exists (select 1 from public.short_codes c where c.code = lpad(n::text, 7, '0'))
   limit 1),
  'app',
  (select id from public.apps where package_name = 'org.test.custom'),
  '00000000-0000-0000-0000-0000000000a1') as code;

select is(
  (select short_code::text from public.apps where package_name = 'org.test.custom'),
  (select code from claimed),
  'an approved poster can claim a free custom code'
);

-- ---------------------------------------------------------------------------
-- Retirement
-- ---------------------------------------------------------------------------
update public.apps set status = 'removed' where package_name = 'org.test.custom';

select isnt(
  (select c.retired_at from public.short_codes c
   join public.apps a on a.short_code = c.code where a.package_name = 'org.test.custom'),
  null,
  'removing an app retires its code'
);

select throws_ok(
  format($$ select public.claim_custom_code(%L, 'app',
       (select id from public.apps where package_name = 'org.test.custom2'),
       '00000000-0000-0000-0000-0000000000a1') $$,
     (select short_code from public.apps where package_name = 'org.test.custom')),
  'P0001', 'code_taken',
  'a retired code is never handed out again'
);

-- ---------------------------------------------------------------------------
-- Privileges
-- ---------------------------------------------------------------------------
select ok(
  not has_function_privilege('anon', 'public.allocate_short_code(public.code_kind, uuid)', 'execute')
  and not has_function_privilege('authenticated', 'public.allocate_short_code(public.code_kind, uuid)', 'execute'),
  'app clients cannot allocate codes'
);
select ok(
  not has_function_privilege('anon', 'public.claim_custom_code(text, public.code_kind, uuid, uuid)', 'execute')
  and not has_function_privilege('authenticated', 'public.claim_custom_code(text, public.code_kind, uuid, uuid)', 'execute'),
  'app clients cannot claim custom codes directly'
);

select * from finish();
rollback;
