-- Sharing data and referral links (SPEC §4.9). The share UI is phase 2;
-- this sets up the data so links made from day one keep working.
--
-- Links (built by clients from what record_share returns):
--   app    https://freesail.app/a/<code>?ref=<ref_code>
--   stack  https://freesail.app/s/<code>?ref=<ref_code>
-- ref_code is a random per-user code, not a username: users have no unique
-- username (display_name can repeat and change), and a random code doesn't
-- expose anyone's name. See docs/decisions/0002-share-links.md.

-- ---------------------------------------------------------------------------
-- Users: referral code + who referred them
-- ---------------------------------------------------------------------------
-- Volatile default: Postgres fills existing rows one by one, so each gets its own code.
alter table public.users
  add column ref_code text not null unique
    default substr(replace(gen_random_uuid()::text, '-', ''), 1, 10)
    check (ref_code ~ '^[0-9a-f]{10}$'),
  add column referred_by uuid references public.users (id) on delete set null,
  add constraint users_not_self_referred check (referred_by is distinct from id);

-- ---------------------------------------------------------------------------
-- Shares
-- ---------------------------------------------------------------------------
create table public.shares (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid not null references public.users (id) on delete cascade,
  app_id     uuid references public.apps (id) on delete cascade,
  stack_id   uuid references public.stacks (id) on delete cascade,
  channel    text not null check (channel in
               ('tv_qr', 'link', 'messages', 'instagram', 'tiktok', 'reddit', 'discord', 'other')),
  created_at timestamptz not null default now(),
  constraint shares_one_target check ((app_id is null) <> (stack_id is null))
);
create index shares_user_time_idx on public.shares (user_id, created_at);

alter table public.shares enable row level security;
-- Writes only through record_share; people can read their own shares.
grant select on public.shares to authenticated;
create policy shares_read_own on public.shares
  for select to authenticated using (user_id = (select auth.uid()));

-- ---------------------------------------------------------------------------
-- record_share: check the target may be shared, log it, return the link parts
-- ---------------------------------------------------------------------------
-- Same visibility as lookup_code, plus: a stack containing any 18+ or
-- non-live app can't be shared publicly. Errors (P0001):
--   not_signed_in, invalid_channel, share_not_found, share_not_allowed, share_rate_limited
create function public.record_share(p_code text, p_channel text)
returns table (path text, ref_code text)
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_user  uuid := auth.uid();
  v_kind  public.code_kind;
  v_ref   uuid;
  v_ok    boolean;
begin
  if v_user is null then
    raise exception 'not_signed_in';
  end if;
  if p_channel is null or p_channel not in
     ('tv_qr', 'link', 'messages', 'instagram', 'tiktok', 'reddit', 'discord', 'other') then
    raise exception 'invalid_channel';
  end if;

  select c.kind, c.ref_id into v_kind, v_ref
  from public.short_codes c
  where c.code = p_code and c.retired_at is null;
  if v_ref is null then
    raise exception 'share_not_found';
  end if;

  if v_kind = 'app' then
    v_ok := public.is_public_app(v_ref);
  else
    select s.status = 'live'
           and not exists (
             select 1 from public.stack_apps sa join public.apps a on a.id = sa.app_id
             where sa.stack_id = s.id and (a.is_adult or a.status <> 'live'))
      into v_ok
    from public.stacks s where s.id = v_ref;
  end if;
  if not coalesce(v_ok, false) then
    raise exception 'share_not_allowed';
  end if;

  -- Generous; only stops scripts.
  if (select count(*) from public.shares s
      where s.user_id = v_user and s.created_at > now() - interval '24 hours') >= 200 then
    raise exception 'share_rate_limited';
  end if;

  insert into public.shares (user_id, app_id, stack_id, channel)
  values (v_user,
          case when v_kind = 'app' then v_ref end,
          case when v_kind = 'stack' then v_ref end,
          p_channel);

  return query
    select (case when v_kind = 'app' then '/a/' else '/s/' end) || p_code,
           u.ref_code
    from public.users u where u.id = v_user;
end;
$$;

-- ---------------------------------------------------------------------------
-- claim_referral: a new account records who sent it
-- ---------------------------------------------------------------------------
-- Only once, only within 7 days of the account's creation, never yourself.
-- Returns false (no error) for unknown codes, so codes can't be probed.
create function public.claim_referral(p_ref_code text)
returns boolean
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_user     uuid := auth.uid();
  v_referrer uuid;
begin
  if v_user is null then
    raise exception 'not_signed_in';
  end if;
  select u.id into v_referrer from public.users u where u.ref_code = lower(p_ref_code);
  if v_referrer is null or v_referrer = v_user then
    return false;
  end if;
  update public.users u
     set referred_by = v_referrer
   where u.id = v_user
     and u.referred_by is null
     and u.created_at > now() - interval '7 days';
  return found;
end;
$$;

-- ---------------------------------------------------------------------------
-- top_sharers: who brought in the most new people
-- ---------------------------------------------------------------------------
-- Counts only real accounts. Anonymous TV device accounts are free to
-- create, so counting them would let anyone farm referrals; they start
-- counting once the person signs in properly (phase 2 QR sign-in).
create function public.top_sharers(p_limit int default 20)
returns table (rank bigint, display_name text, referrals bigint)
language sql
stable
security definer
set search_path = ''
as $$
  select row_number() over (order by count(*) desc, min(r.created_at)),
         ref.display_name,
         count(*)
  from public.users r
  join auth.users au on au.id = r.id and not au.is_anonymous
  join public.users ref on ref.id = r.referred_by
  group by ref.id, ref.display_name
  order by 1
  limit least(greatest(coalesce(p_limit, 20), 1), 100);
$$;

revoke execute on function public.record_share(text, text) from public;
revoke execute on function public.claim_referral(text) from public;
revoke execute on function public.top_sharers(int) from public;
grant execute on function public.record_share(text, text) to authenticated;
grant execute on function public.claim_referral(text) to authenticated;
grant execute on function public.top_sharers(int) to anon, authenticated;
