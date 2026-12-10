-- Notes on "Is it working?" reports, typed on a phone (SPEC §4.6).
--
-- After pressing Works or Broken on the TV, "Add a note" shows a QR code and a
-- 6-digit code, the same hand-off as posting: a pairing that carries the
-- report it's for. The phone page sends the note to the ingest Edge Function,
-- which runs the content filter and saves it through set_report_note.
--
-- Notes on working/broken reports can't be written any other way: the TV app
-- (role authenticated) has no say over the note column on those reports, so
-- nothing skips the filter. Abuse reports keep their private note.
-- A report that flips between Works and Broken loses its note (it would
-- contradict the new report); pressing the same answer again keeps it.

alter table private.post_pairings
  add column report_id uuid references public.reports (id) on delete cascade;

-- ---------------------------------------------------------------------------
-- Reports: who may set the note
-- ---------------------------------------------------------------------------
create or replace function private.reports_before_write()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  -- Working/broken notes only arrive through set_report_note (a definer
  -- function, so it doesn't run as 'authenticated'). Whatever the app sends is
  -- replaced by what was there.
  if new.kind <> 'abuse' and current_user = 'authenticated' then
    if tg_op = 'INSERT' then
      new.note := null;
    else
      new.note := old.note;
    end if;
  end if;
  -- Works <-> Broken: the old note no longer fits.
  if tg_op = 'UPDATE' and new.kind <> 'abuse' and new.kind is distinct from old.kind then
    new.note := null;
  end if;

  if tg_op = 'UPDATE' then
    if new.user_id <> old.user_id or new.app_id <> old.app_id
       or new.version_id is distinct from old.version_id then
      raise exception 'a report cannot be moved to another user, app or version';
    end if;
    -- A changed report counts as a fresh one ("a new report replaces the old one").
    if (new.kind, new.reason, new.note, new.device_model, new.android_sdk)
       is distinct from
       (old.kind, old.reason, old.note, old.device_model, old.android_sdk) then
      new.created_at := now();
    end if;
  else
    new.created_at := now();
  end if;

  if new.version_id is not null and not exists (
    select 1 from public.versions v where v.id = new.version_id and v.app_id = new.app_id
  ) then
    raise exception 'version % does not belong to app %', new.version_id, new.app_id;
  end if;
  return new;
end;
$$;

-- ---------------------------------------------------------------------------
-- Posting pairings ignore note pairings, and the other way round
-- ---------------------------------------------------------------------------
create or replace function public.start_post_pairing()
returns table (token text, code text, expires_at timestamptz)
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  return query select * from private.start_pairing(null);
end;
$$;

create or replace function public.post_pairing_status()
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
  where p.user_id = auth.uid() and p.report_id is null
  order by p.created_at desc
  limit 1;
$$;

-- Shared by both kinds of pairing. Starting one ends the account's older
-- unused pairings of the same kind. Errors (P0001): not_signed_in,
-- pairing_rate_limited (30 a day, both kinds together).
create function private.start_pairing(p_report_id uuid)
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
   where p.user_id = v_user and p.claimed_at is null
     and (p.report_id is null) = (p_report_id is null);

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

  insert into private.post_pairings (user_id, code, token_hash, report_id)
  values (v_user, v_code, sha256(convert_to(v_token, 'UTF8')), p_report_id)
  returning post_pairings.expires_at into v_exp;

  return query select v_token, v_code, v_exp;
end;
$$;

-- ---------------------------------------------------------------------------
-- TV: start a note pairing for one of this account's own reports
-- ---------------------------------------------------------------------------
-- Errors (P0001): not_signed_in, report_not_found (not yours, or not a
-- working/broken report), pairing_rate_limited
create function public.start_note_pairing(p_report_id uuid)
returns table (token text, code text, expires_at timestamptz)
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  if auth.uid() is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  if not exists (select 1 from public.reports r
                 where r.id = p_report_id and r.user_id = auth.uid() and r.kind in ('working', 'broken')) then
    raise exception using errcode = 'P0001', message = 'report_not_found';
  end if;
  return query select * from private.start_pairing(p_report_id);
end;
$$;

-- ---------------------------------------------------------------------------
-- Edge Function: resolve a pairing (now also says which report it's for)
-- ---------------------------------------------------------------------------
-- Same rules as before (migration 20261209001000); report_id is null for a
-- posting pairing.
drop function public.resolve_post_pairing(text, text, text);
create function public.resolve_post_pairing(p_token text, p_code text, p_ip text)
returns table (pairing_id uuid, user_id uuid, new_token text, report_id uuid)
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
  return query select p.id, p.user_id, v_new, p.report_id;
end;
$$;

-- ---------------------------------------------------------------------------
-- Edge Function: what the phone page shows, and saving the note
-- ---------------------------------------------------------------------------
create function public.note_target(p_report_id uuid)
returns table (app_name text, kind public.report_kind, device_model text, note text)
language sql
stable
security definer
set search_path = ''
as $$
  select a.name, r.kind, r.device_model, r.note
  from public.reports r join public.apps a on a.id = r.app_id
  where r.id = p_report_id and r.kind in ('working', 'broken');
$$;

-- p_note is already filtered by the Edge Function; empty clears the note.
-- Errors (P0001): report_not_found, note_too_long
create function public.set_report_note(p_report_id uuid, p_note text)
returns text
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_note text := nullif(btrim(p_note), '');
begin
  if char_length(v_note) > 280 then
    raise exception using errcode = 'P0001', message = 'note_too_long';
  end if;
  update public.reports r set note = v_note
   where r.id = p_report_id and r.kind in ('working', 'broken');
  if not found then
    raise exception using errcode = 'P0001', message = 'report_not_found';
  end if;
  return v_note;
end;
$$;

-- ---------------------------------------------------------------------------
-- Moderators: hide a note (the report itself stays)
-- ---------------------------------------------------------------------------
-- Errors (P0001): not_allowed, report_not_found
create function public.hide_note(p_report_id uuid)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  if not public.is_moderator() then
    raise exception using errcode = 'P0001', message = 'not_allowed';
  end if;
  update public.reports r set note = null where r.id = p_report_id;
  if not found then
    raise exception using errcode = 'P0001', message = 'report_not_found';
  end if;
end;
$$;

-- ---------------------------------------------------------------------------
-- Privileges (hosted projects don't give service_role new functions by default)
-- ---------------------------------------------------------------------------
revoke execute on function private.start_pairing(uuid) from public, anon, authenticated;
revoke execute on function public.start_note_pairing(uuid) from public, anon;
revoke execute on function public.resolve_post_pairing(text, text, text) from public, anon, authenticated;
revoke execute on function public.note_target(uuid) from public, anon, authenticated;
revoke execute on function public.set_report_note(uuid, text) from public, anon, authenticated;
revoke execute on function public.hide_note(uuid) from public, anon;
grant execute on function public.start_note_pairing(uuid) to authenticated;
grant execute on function public.hide_note(uuid) to authenticated;
grant execute on function public.resolve_post_pairing(text, text, text) to service_role;
grant execute on function public.note_target(uuid) to service_role;
grant execute on function public.set_report_note(uuid, text) to service_role;
