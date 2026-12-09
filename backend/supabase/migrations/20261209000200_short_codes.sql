-- FreeSail M1 / migration 02: short codes.
-- Spec: docs/SPEC.md §4.5. Design note: docs/decisions/0001-short-codes.md.
--
-- Public entry points (backend only: service_role):
--   allocate_short_code(kind, ref_id)                 -> auto-assigned, scrambled code
--   claim_custom_code(code, kind, ref_id, user_id)    -> poster-chosen code
-- Both write the short_codes registry row AND set apps/stacks.short_code in
-- one step, so the two can't drift apart.
--
-- Errors are raised with SQLSTATE P0001 and a stable machine-readable message
-- (code_invalid, code_reserved, code_taken, custom_code_not_allowed, ...) that
-- the M2 endpoint maps to user-facing text.

-- `private` is not exposed through Supabase's REST API, so nothing in it can be
-- read or called by app clients.
create schema if not exists private;
revoke all on schema private from public;

-- ---------------------------------------------------------------------------
-- Reserved codes
-- ---------------------------------------------------------------------------

-- Pattern rules, no table lookups (so it can be IMMUTABLE):
--   * one repeated digit       00000, 7777777
--   * consecutive runs         01234, 12345, 54321, 3456789
--   * short repeating patterns 12121, 696969, 123123, 1231231
--     (period up to half the length)
create function public.is_pattern_code(p_code text)
returns boolean
language plpgsql
immutable
strict
set search_path = ''
as $$
declare
  n   int := char_length(p_code);
  i   int;
  p   int;
  asc_run  boolean := true;
  desc_run boolean := true;
  periodic boolean;
begin
  if p_code !~ '^[0-9]+$' then
    return false;
  end if;
  for i in 2..n loop
    if substr(p_code, i, 1)::int <> substr(p_code, i - 1, 1)::int + 1 then asc_run := false; end if;
    if substr(p_code, i, 1)::int <> substr(p_code, i - 1, 1)::int - 1 then desc_run := false; end if;
  end loop;
  if asc_run or desc_run then
    return true;
  end if;

  for p in 1..(n / 2) loop
    periodic := true;
    for i in (p + 1)..n loop
      if substr(p_code, i, 1) <> substr(p_code, i - p, 1) then
        periodic := false;
        exit;
      end if;
    end loop;
    if periodic then
      return true;
    end if;
  end loop;

  return false;
end;
$$;

-- SECURITY DEFINER so the answer is the same for every caller, whatever the
-- RLS policies on reserved_codes say.
create function public.is_reserved_code(p_code text)
returns boolean
language sql
stable
strict
security definer
set search_path = ''
as $$
  select public.is_pattern_code(p_code)
      or exists (select 1 from public.reserved_codes r where r.code = p_code);
$$;

-- One-off numbers the patterns don't catch. Moderators can add more later.
insert into public.reserved_codes (code, note) values
  ('69420',   'meme'),
  ('42069',   'meme'),
  ('80085',   'calculator word'),
  ('58008',   'calculator word'),
  ('5318008', 'calculator word'),
  ('13579',   'odd digits'),
  ('97531',   'odd digits'),
  ('24680',   'even digits'),
  ('08642',   'even digits'),
  ('90210',   'famous number'),
  ('8675309', 'famous number'),
  ('31337',   'leet'),
  ('112233',  'pattern'),
  ('998877',  'pattern');

-- Belt and braces: no reserved code can ever enter the registry, whichever
-- path inserts it.
create function public.short_codes_not_reserved()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if public.is_reserved_code(new.code) then
    raise exception using errcode = 'P0001', message = 'code_reserved',
      detail = format('Short code %s is reserved.', new.code);
  end if;
  return new;
end;
$$;

create trigger short_codes_not_reserved
  before insert on public.short_codes
  for each row execute function public.short_codes_not_reserved();

-- ---------------------------------------------------------------------------
-- Scrambling
-- ---------------------------------------------------------------------------
-- A Feistel network is a standard way to build a reversible shuffle: it maps
-- every number in [0, 2^bits) to a different number in the same range, and
-- looks random without a key. To shuffle [0, 10^L) we use the smallest even
-- bit width that covers it and "cycle-walk": re-apply the shuffle until the
-- result lands inside the range. That keeps it a one-to-one mapping, so
-- counter 0, 1, 2, ... yields distinct codes with no collisions to retry.

-- Secret round keys, generated once. NEVER change them after codes are issued
-- (the allocator would still skip taken codes, but the guarantee of no
-- collisions with its own past output would be gone).
create table private.code_scramble_key (
  id   boolean primary key default true check (id),   -- single row
  keys bigint[] not null check (cardinality(keys) = 4)
);
insert into private.code_scramble_key (keys)
select array_agg(floor(random() * 9007199254740991)::bigint)
from generate_series(1, 4);

create function private.feistel(p_x bigint, p_half_bits int, p_keys bigint[])
returns bigint
language plpgsql
immutable
strict
set search_path = ''
as $$
declare
  mask bigint := (1::bigint << p_half_bits) - 1;
  l    bigint := p_x >> p_half_bits;
  r    bigint := p_x & mask;
  t    bigint;
  k    bigint;
begin
  foreach k in array p_keys loop
    t := r;
    r := l # (hashint8extended(r, k) & mask);   -- # is XOR in Postgres
    l := t;
  end loop;
  return (l << p_half_bits) | r;
end;
$$;

-- Counter n in [0, 10^len) -> scrambled number in the same range (one-to-one).
create function private.scramble(p_n bigint, p_len int)
returns bigint
language plpgsql
stable
strict
set search_path = ''
as $$
declare
  space bigint := (10::bigint ^ p_len)::bigint;
  half  int := case p_len when 5 then 9 when 6 then 10 when 7 then 12 end;  -- 2^18 / 2^20 / 2^24
  keys  bigint[];
  x     bigint := p_n;
begin
  if half is null or p_n < 0 or p_n >= space then
    raise exception 'scramble: % out of range for length %', p_n, p_len;
  end if;
  select k.keys into keys from private.code_scramble_key k;
  loop
    x := private.feistel(x, half, keys);
    exit when x < space;
  end loop;
  return x;
end;
$$;

-- ---------------------------------------------------------------------------
-- Allocation
-- ---------------------------------------------------------------------------

-- One counter per code length. The allocator moves to the next length once
-- 70% of a length's counters are consumed (issued or skipped). 7 digits is
-- used up to 100%.
create table private.code_allocator (
  length       smallint primary key check (length between 5 and 7),
  next_counter bigint not null default 0 check (next_counter >= 0)
);
insert into private.code_allocator (length) values (5), (6), (7);

-- Writes the registry row and points the app/stack at it.
create function private.attach_code(p_kind public.code_kind, p_ref_id uuid, p_code text, p_is_custom boolean)
returns void
language plpgsql
set search_path = ''
as $$
declare
  current_code text;
begin
  if p_kind = 'app' then
    select a.short_code into current_code from public.apps a where a.id = p_ref_id for update;
  else
    select s.short_code into current_code from public.stacks s where s.id = p_ref_id for update;
  end if;
  if not found then
    raise exception using errcode = 'P0001', message = 'ref_not_found',
      detail = format('No %s with id %s.', p_kind, p_ref_id);
  end if;
  if current_code is not null then
    raise exception using errcode = 'P0001', message = 'already_has_code',
      detail = format('This %s already has code %s.', p_kind, current_code);
  end if;

  insert into public.short_codes (code, kind, ref_id, is_custom)
  values (p_code, p_kind, p_ref_id, p_is_custom);

  if p_kind = 'app' then
    update public.apps set short_code = p_code where id = p_ref_id;
  else
    update public.stacks set short_code = p_code where id = p_ref_id;
  end if;
end;
$$;

create function public.allocate_short_code(p_kind public.code_kind, p_ref_id uuid)
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare
  len       int;
  counter   bigint;
  stop_at   bigint;
  candidate text;
begin
  for len in 5..7 loop
    -- Row lock: concurrent allocations queue here instead of racing.
    select a.next_counter into counter
    from private.code_allocator a where a.length = len for update;

    stop_at := case when len < 7 then floor((10::bigint ^ len) * 0.7)::bigint
                    else (10::bigint ^ len)::bigint end;

    while counter < stop_at loop
      candidate := lpad(private.scramble(counter, len)::text, len, '0');
      counter := counter + 1;
      -- Skip reserved codes and ones already taken by a custom claim.
      if not public.is_reserved_code(candidate)
         and not exists (select 1 from public.short_codes c where c.code = candidate) then
        update private.code_allocator set next_counter = counter where length = len;
        perform private.attach_code(p_kind, p_ref_id, candidate, false);
        return candidate;
      end if;
    end loop;

    update private.code_allocator set next_counter = counter where length = len;
  end loop;

  raise exception using errcode = 'P0001', message = 'code_space_exhausted';
end;
$$;

create function public.claim_custom_code(
  p_code    text,
  p_kind    public.code_kind,
  p_ref_id  uuid,
  p_user_id uuid
)
returns text
language plpgsql
security definer
set search_path = ''
as $$
declare
  approved int;
begin
  if p_code is null or p_code !~ '^[0-9]{5,7}$' then
    raise exception using errcode = 'P0001', message = 'code_invalid',
      detail = 'Codes are 5 to 7 digits.';
  end if;

  select u.approved_post_count into approved from public.users u where u.id = p_user_id;
  if coalesce(approved, 0) < 1 then
    raise exception using errcode = 'P0001', message = 'custom_code_not_allowed',
      detail = 'Custom codes unlock after your first approved post.';
  end if;

  if public.is_reserved_code(p_code) then
    raise exception using errcode = 'P0001', message = 'code_reserved',
      detail = format('%s is reserved.', p_code);
  end if;

  -- Includes retired codes: they are never handed out again.
  if exists (select 1 from public.short_codes c where c.code = p_code) then
    raise exception using errcode = 'P0001', message = 'code_taken',
      detail = format('%s is already taken.', p_code);
  end if;

  begin
    perform private.attach_code(p_kind, p_ref_id, p_code, true);
  exception when unique_violation then
    -- Someone claimed it between our check and the insert.
    raise exception using errcode = 'P0001', message = 'code_taken',
      detail = format('%s is already taken.', p_code);
  end;
  return p_code;
end;
$$;

-- ---------------------------------------------------------------------------
-- Retire codes when a listing is removed
-- ---------------------------------------------------------------------------

create function public.retire_code_on_removal()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if new.status = 'removed' and old.status <> 'removed' and new.short_code is not null then
    update public.short_codes
    set retired_at = now()
    where code = new.short_code and retired_at is null;
  end if;
  return new;
end;
$$;

create trigger apps_retire_code
  after update of status on public.apps
  for each row execute function public.retire_code_on_removal();

create trigger stacks_retire_code
  after update of status on public.stacks
  for each row execute function public.retire_code_on_removal();

-- ---------------------------------------------------------------------------
-- Privileges
-- ---------------------------------------------------------------------------
-- New functions are executable by everyone by default, and Supabase also
-- grants anon/authenticated on the public schema. Lock the writers down to
-- the backend (service_role); the read-only pattern checks stay public.

revoke execute on function public.allocate_short_code(public.code_kind, uuid)
  from public, anon, authenticated;
revoke execute on function public.claim_custom_code(text, public.code_kind, uuid, uuid)
  from public, anon, authenticated;
revoke execute on function public.retire_code_on_removal() from public, anon, authenticated;
revoke execute on function public.short_codes_not_reserved() from public, anon, authenticated;

grant execute on function public.allocate_short_code(public.code_kind, uuid) to service_role;
grant execute on function public.claim_custom_code(text, public.code_kind, uuid, uuid) to service_role;
