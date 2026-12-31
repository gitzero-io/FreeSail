-- The apps on a TV as a code (decision 0040, issue #126).
--
-- Somebody who sets up another TV enters the code there and gets the same list, ready to install. Off until
-- turned on. The code stays the same, and the TV that shares keeps the list up to date.
-- The table is private: the functions below never say whose list it is, and leave out 18+ and withdrawn apps.
-- Reverse script: backend/supabase/reverse/20261231013000_app_lists.down.sql

create table private.app_lists (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid not null unique references public.users (id) on delete cascade,
  code       public.short_code not null unique references public.short_codes (code),
  shared     boolean not null default true,
  app_ids    uuid[] not null default '{}' check (cardinality(app_ids) <= 300),
  updated_at timestamptz not null default now()
);
alter table private.app_lists enable row level security;
revoke all on private.app_lists from public, anon, authenticated;

-- An account that is deleted takes its list along; its code is never handed out again.
create function private.retire_app_list_code()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  update public.short_codes set retired_at = now() where code = old.code and retired_at is null;
  return old;
end $$;
create trigger app_lists_retire_code after delete on private.app_lists
  for each row execute function private.retire_app_list_code();

-- Saves this account's list and shares it. Returns its code, the same one every time.
-- Codes are random and 7 digits long: the shorter ones, handed out in order, are for apps.
create function public.save_app_list(p_app_ids uuid[])
returns text
language plpgsql security definer set search_path = '' as $$
declare
  me     uuid := (select auth.uid());
  v_ids  uuid[];
  v_id   uuid;
  v_code text;
begin
  if me is null then
    raise exception using errcode = '42501', message = 'not_signed_in';
  end if;
  if cardinality(p_app_ids) > 1000 then
    raise exception using errcode = '22023', message = 'too_many_apps';
  end if;
  perform 1 from public.users where id = me for update;  -- one at a time per account
  select coalesce(array_agg(x.id), '{}') into v_ids
  from (select a.id from public.apps a where a.id = any (p_app_ids) and not a.is_adult and a.package_name is not null order by a.id limit 300) x;

  update private.app_lists l set app_ids = v_ids, shared = true, updated_at = now() where l.user_id = me returning l.code into v_code;
  if found then return v_code; end if;

  v_id := gen_random_uuid();
  for i in 1..50 loop
    v_code := lpad((('x' || encode(extensions.gen_random_bytes(4), 'hex'))::bit(32)::bigint % 10000000)::text, 7, '0');
    continue when public.is_reserved_code(v_code) or exists (select 1 from private.downloader_codes d where d.code = v_code);
    insert into public.short_codes (code, kind, ref_id) values (v_code, 'stack', v_id) on conflict (code) do nothing;
    if found then
      insert into private.app_lists (id, user_id, code, app_ids) values (v_id, me, v_code, v_ids);
      return v_code;
    end if;
  end loop;
  raise exception using errcode = 'P0001', message = 'code_space_exhausted';
end $$;

-- Stops sharing and forgets the apps. The account keeps its code, for when it shares again.
create function public.stop_app_list()
returns void
language sql security definer set search_path = '' as $$
  update private.app_lists set shared = false, app_ids = '{}', updated_at = now() where user_id = (select auth.uid());
$$;

-- The apps of a list found with lookup_codes. Nothing when it is empty or no longer shared.
create function public.app_list(p_id uuid)
returns setof uuid
language sql stable security definer set search_path = '' as $$
  select a.id from private.app_lists l join public.apps a on a.id = any (l.app_ids)
  where l.id = p_id and l.shared and a.status = 'live' and not a.is_adult
  order by lower(a.name), a.id;
$$;

-- lookup_codes also finds lists, as a stack: TVs up to 0.17.0 say that stacks are still to come.
create or replace function public.lookup_codes(p_code text)
returns table (source text, kind public.code_kind, id uuid, name text, icon_url text, short_code text)
language sql
stable
security definer
set search_path = ''
as $$
  with hits as (
    select 1 as place, 'freesail' as source, c.kind, c.ref_id
    from public.short_codes c where c.code = p_code and c.retired_at is null
    union all
    select 2, 'downloader', 'app'::public.code_kind, d.app_id
    from private.downloader_codes d where d.code = p_code
  ), shown as (
    select h.place, h.source, h.kind, a.id, a.name, a.icon_url, a.short_code::text as short_code
    from hits h join public.apps a on h.kind = 'app' and a.id = h.ref_id
    where a.status = 'live' and not a.is_adult and a.package_name is not null
    union all
    select h.place, h.source, h.kind, s.id, s.title, null, s.short_code::text
    from hits h join public.stacks s on h.kind = 'stack' and s.id = h.ref_id
    where s.status = 'live'
    union all
    select h.place, h.source, h.kind, l.id, 'Apps on a TV', null, l.code::text
    from hits h join private.app_lists l on h.kind = 'stack' and l.id = h.ref_id
    where l.shared
  )
  select x.source, x.kind, x.id, x.name, x.icon_url, x.short_code
  from (select distinct on (s.id) s.* from shown s order by s.id, s.place) x
  order by x.place;
$$;

revoke execute on function private.retire_app_list_code() from public, anon, authenticated;
revoke execute on function public.save_app_list(uuid[]), public.stop_app_list(), public.app_list(uuid) from public, anon, authenticated;
grant execute on function public.save_app_list(uuid[]), public.stop_app_list() to authenticated;
grant execute on function public.app_list(uuid) to anon, authenticated;
