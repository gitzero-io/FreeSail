-- Posting from a phone, started on the TV (SPEC §4.1, designs 4-6).
--
-- The TV asks for a pairing and shows it as a QR code (a long random token in
-- the URL) plus a 6-digit code for typing in by hand. The phone page sends
-- either one to the ingest Edge Function, which posts as the TV's account.
-- No password or sign-in on the phone: whoever holds the TV can post from it.
--
-- Pairings last 15 minutes from creation and keep working for up to 2 hours
-- once a phone has used them (filling in the form takes a while).
-- Only a hash of the token is stored. Wrong 6-digit codes are limited per
-- client IP and globally, so codes can't be guessed in the 15-minute window.

create table private.post_pairings (
  id          uuid primary key default gen_random_uuid(),
  user_id     uuid not null references public.users (id) on delete cascade,
  code        text not null check (code ~ '^[0-9]{6}$'),
  token_hash  bytea not null unique,
  created_at  timestamptz not null default now(),
  expires_at  timestamptz not null default now() + interval '15 minutes',
  claimed_at  timestamptz,
  post_id     uuid references public.posts (id) on delete set null
);
create index post_pairings_user_idx on private.post_pairings (user_id, created_at desc);
create index post_pairings_code_idx on private.post_pairings (code) where claimed_at is null;

-- Failed 6-digit code attempts, for the guessing limits.
create table private.pairing_failures (
  ip  text not null,
  at  timestamptz not null default now()
);
create index pairing_failures_ip_idx on private.pairing_failures (ip, at);
create index pairing_failures_at_idx on private.pairing_failures (at);

-- ---------------------------------------------------------------------------
-- TV: start a pairing
-- ---------------------------------------------------------------------------
-- Returns the token (only time it exists in clear), the 6-digit code and the
-- expiry. Starting a new one ends the account's older unused pairings.
-- Errors (P0001): not_signed_in, pairing_rate_limited
create function public.start_post_pairing()
returns table (token text, code text, expires_at timestamptz)
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_user  uuid := auth.uid();
  v_token text := replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '');
  v_code  text;
  v_exp   timestamptz;
  i       int := 0;
begin
  if v_user is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  if (select count(*) from private.post_pairings p
      where p.user_id = v_user and p.created_at > now() - interval '24 hours') >= 30 then
    raise exception using errcode = 'P0001', message = 'pairing_rate_limited';
  end if;

  delete from private.post_pairings p
   where p.user_id = v_user and p.claimed_at is null;

  -- A code must not clash with another unexpired, unused pairing.
  loop
    v_code := lpad((('x' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 8))::bit(32)::bigint % 1000000)::text, 6, '0');
    exit when not exists (
      select 1 from private.post_pairings p
      where p.code = v_code and p.claimed_at is null and p.expires_at > now());
    i := i + 1;
    if i > 20 then
      raise exception using errcode = 'P0001', message = 'pairing_rate_limited';
    end if;
  end loop;

  insert into private.post_pairings (user_id, code, token_hash)
  values (v_user, v_code, sha256(convert_to(v_token, 'UTF8')))
  returning post_pairings.expires_at into v_exp;

  return query select v_token, v_code, v_exp;
end;
$$;

-- ---------------------------------------------------------------------------
-- TV: what happened to my latest pairing?
-- ---------------------------------------------------------------------------
-- For the handoff screen: "phone connected", then the posted app.
create function public.post_pairing_status()
returns table (claimed boolean, expired boolean, post_status public.listing_status,
               app_name text, short_code text)
language sql
stable
security definer
set search_path = ''
as $$
  select p.claimed_at is not null,
         (p.claimed_at is null and p.expires_at <= now())
           or (p.claimed_at is not null and p.claimed_at + interval '2 hours' <= now()),
         po.status,
         a.name,
         (select c.code from public.short_codes c
           where c.kind = 'app' and c.ref_id = a.id and c.retired_at is null limit 1)
  from private.post_pairings p
  left join public.posts po on po.id = p.post_id
  left join public.apps a on a.id = po.app_id
  where p.user_id = auth.uid()
  order by p.created_at desc
  limit 1;
$$;

-- ---------------------------------------------------------------------------
-- Edge Function (service role): who is this phone posting as?
-- ---------------------------------------------------------------------------
-- Pass the token from the QR link, or the 6-digit code. Marks the pairing as
-- used and returns its id and the TV account. A code works once, so code
-- entry also returns a fresh token (replacing the QR one) for that phone to
-- keep using; token entry returns no new token.
-- Unknown, expired, or already used by another phone: returns no row. (Not an
-- error: an error would roll back the recorded failure, and wrong guesses
-- would never count.) Errors (P0001):
--   pairing_rate_limited too many wrong codes from this IP (10 per 10 minutes)
--                        or overall (300 per 10 minutes)
-- A pairing can be used by one phone only: the code works until first use,
-- the token keeps working (same phone, same link) until the 2-hour limit.
create function public.resolve_post_pairing(p_token text, p_code text, p_ip text)
returns table (pairing_id uuid, user_id uuid, new_token text)
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  p     record;
  v_new text;
begin
  if p_token is not null and p_token <> '' then
    select * into p from private.post_pairings x
     where x.token_hash = sha256(convert_to(p_token, 'UTF8'))
       and ((x.claimed_at is null and x.expires_at > now())
            or x.claimed_at > now() - interval '2 hours')
     for update;
  elsif p_code ~ '^[0-9]{6}$' then
    if (select count(*) from private.pairing_failures f
        where f.ip = coalesce(p_ip, '') and f.at > now() - interval '10 minutes') >= 10
       or (select count(*) from private.pairing_failures f
           where f.at > now() - interval '10 minutes') >= 300 then
      raise exception using errcode = 'P0001', message = 'pairing_rate_limited';
    end if;
    select * into p from private.post_pairings x
     where x.code = p_code and x.claimed_at is null and x.expires_at > now()
     for update;
  end if;

  if p.id is null then
    if p_token is null or p_token = '' then
      insert into private.pairing_failures (ip) values (coalesce(p_ip, ''));
      delete from private.pairing_failures f where f.at < now() - interval '1 hour';
    end if;
    return;
  end if;

  if p_token is null or p_token = '' then
    v_new := replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '');
  end if;
  update private.post_pairings x
     set claimed_at = coalesce(x.claimed_at, now()),
         token_hash = coalesce(sha256(convert_to(v_new, 'UTF8')), x.token_hash)
   where x.id = p.id;
  return query select p.id, p.user_id, v_new;
end;
$$;

-- After a publish through a pairing, so the TV can show the result.
create function public.record_pairing_post(p_pairing_id uuid, p_post_id uuid)
returns void
language sql
volatile
security definer
set search_path = ''
as $$
  update private.post_pairings set post_id = p_post_id where id = p_pairing_id;
$$;

-- "Edit" on the phone's preview: throw the draft away so the same APK can be
-- submitted again straight away (drafts hold the file hash).
create function public.discard_own_draft(p_post_id uuid, p_user_id uuid)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  if not exists (select 1 from public.posts po
                 where po.id = p_post_id and po.user_id = p_user_id and po.status = 'draft') then
    raise exception using errcode = 'P0001', message = 'post_not_found';
  end if;
  perform private.discard_draft(p_post_id, 'draft_discarded');
end;
$$;

-- Old pairings are useless after a day.
create function private.expire_pairings()
returns int
language sql
volatile
security definer
set search_path = ''
as $$
  with d as (delete from private.post_pairings where created_at < now() - interval '1 day' returning 1)
  select count(*)::int from d;
$$;
select cron.schedule('freesail-expire-pairings', '17 * * * *', $$ select private.expire_pairings() $$);

-- ---------------------------------------------------------------------------
-- Privileges
-- ---------------------------------------------------------------------------
-- resolve_post_pairing, record_pairing_post and discard_own_draft are for the
-- Edge Function only (service role; it reaches them through the API, which
-- only exposes the public schema). Clients can start and watch pairings.
revoke execute on function public.start_post_pairing() from public;
revoke execute on function public.post_pairing_status() from public;
revoke execute on function public.resolve_post_pairing(text, text, text) from public, anon, authenticated;
revoke execute on function public.record_pairing_post(uuid, uuid) from public, anon, authenticated;
revoke execute on function public.discard_own_draft(uuid, uuid) from public, anon, authenticated;
grant execute on function public.start_post_pairing() to authenticated;
grant execute on function public.post_pairing_status() to authenticated;
