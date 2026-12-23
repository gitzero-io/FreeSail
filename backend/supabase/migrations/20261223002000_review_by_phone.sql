-- Stars and text are one review, written on the phone in one go (decision 0014).
-- The TV shows a QR code for an app; the phone sends both; the Edge Function
-- filters the text and saves them with save_review. Nothing else writes reviews.
--
-- No released TV app rates apps yet, so the two-step functions are removed.

-- ---------------------------------------------------------------------------
-- Clients read and delete their own review, and no longer write one
-- ---------------------------------------------------------------------------
drop function public.rate_app(uuid, int);
drop function public.set_review_body(uuid, text);
drop function public.review_target(uuid);
drop function public.start_review_pairing(uuid);

drop policy reviews_insert_own on public.reviews;
drop policy reviews_update_own on public.reviews;
revoke insert, update on public.reviews from authenticated;
revoke insert (user_id, app_id, stars), update (stars) on public.reviews from authenticated;

-- The limits move into save_review.
drop trigger ratings_guard on public.reviews;
drop trigger ratings_log on public.reviews;
drop function private.ratings_guard();
drop function private.ratings_log();

-- ---------------------------------------------------------------------------
-- A pairing is for an app's review, which may not exist yet
-- ---------------------------------------------------------------------------
delete from private.post_pairings where review_id is not null;
alter table private.post_pairings
  drop constraint post_pairings_one_target,
  drop column review_id,
  add column review_app_id uuid references public.apps (id) on delete cascade,
  add constraint post_pairings_one_target check (report_id is null or review_app_id is null);

-- As in 20261223001000_reviews.sql, with the app in place of the review.
drop function private.start_pairing(uuid, uuid);
create function private.start_pairing(p_report_id uuid, p_review_app_id uuid)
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
     and (p.report_id is null) = (p_report_id is null)
     and (p.review_app_id is null) = (p_review_app_id is null);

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

  insert into private.post_pairings (user_id, code, token_hash, report_id, review_app_id)
  values (v_user, v_code, sha256(convert_to(v_token, 'UTF8')), p_report_id, p_review_app_id)
  returning post_pairings.expires_at into v_exp;

  return query select v_token, v_code, v_exp;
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
  where p.user_id = auth.uid() and p.report_id is null and p.review_app_id is null
  order by p.created_at desc
  limit 1;
$$;

drop function public.resolve_post_pairing(text, text, text);
create function public.resolve_post_pairing(p_token text, p_code text, p_ip text)
returns table (pairing_id uuid, user_id uuid, new_token text, report_id uuid, review_app_id uuid)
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
  return query select p.id, p.user_id, v_new, p.report_id, p.review_app_id;
end;
$$;

-- For this account's review of a public app. Errors (P0001): not_signed_in,
-- review_app_gone, review_locked (a moderator hid it), pairing_rate_limited
create function public.start_review_pairing(p_app_id uuid)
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
  if public.is_public_app(p_app_id) is not true then
    raise exception using errcode = 'P0001', message = 'review_app_gone';
  end if;
  if exists (select 1 from private.review_locks l where l.user_id = auth.uid() and l.app_id = p_app_id) then
    raise exception using errcode = 'P0001', message = 'review_locked';
  end if;
  return query select * from private.start_pairing(null, p_app_id);
end;
$$;

-- What the phone page shows. stars and note are null before the first review.
create function public.review_target(p_user_id uuid, p_app_id uuid)
returns table (app_name text, stars int, note text)
language sql
stable
security definer
set search_path = ''
as $$
  select a.name, r.stars::int, r.body
  from public.apps a
  left join public.reviews r on r.app_id = a.id and r.user_id = p_user_id
  where a.id = p_app_id;
$$;

-- Writes or changes an account's review. p_body is already filtered by the Edge
-- Function; empty means stars only. Limits, for a rating that is new or changed:
--   rating_rate_limited       10 a minute, or 50 a day
--   rating_new_account_limit  an account less than a day old has rated 10 different apps
-- They're counted apart from reviews, because deleting one would free its place.
-- Other errors (P0001): invalid_stars, review_too_long, review_app_gone, review_locked
create function public.save_review(p_user_id uuid, p_app_id uuid, p_stars int, p_body text)
returns table (stars int, note text)
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_body text := nullif(btrim(p_body), '');
  per_minute constant integer := 10;
  per_day    constant integer := 50;
  new_apps   constant integer := 10;
  new_age    constant interval := interval '24 hours';
begin
  if p_stars is null or p_stars not between 1 and 5 then
    raise exception using errcode = 'P0001', message = 'invalid_stars';
  end if;
  if char_length(v_body) > 500 then
    raise exception using errcode = 'P0001', message = 'review_too_long';
  end if;
  if public.is_public_app(p_app_id) is not true then
    raise exception using errcode = 'P0001', message = 'review_app_gone';
  end if;
  perform pg_advisory_xact_lock(hashtext('freesail-ratings'), hashtext(p_user_id::text));
  if exists (select 1 from private.review_locks l where l.user_id = p_user_id and l.app_id = p_app_id) then
    raise exception using errcode = 'P0001', message = 'review_locked';
  end if;

  if not exists (select 1 from public.reviews r
                 where r.user_id = p_user_id and r.app_id = p_app_id and r.stars = p_stars) then
    if (select count(*) from private.rating_events e where e.user_id = p_user_id and e.at > now() - interval '1 minute') >= per_minute
       or (select count(*) from private.rating_events e where e.user_id = p_user_id and e.at > now() - interval '1 day') >= per_day then
      raise exception using errcode = 'P0001', message = 'rating_rate_limited';
    end if;
    if exists (select 1 from public.users u where u.id = p_user_id and u.created_at > now() - new_age)
       and not exists (select 1 from private.rating_events e where e.user_id = p_user_id and e.app_id = p_app_id)
       and (select count(distinct e.app_id) from private.rating_events e where e.user_id = p_user_id) >= new_apps then
      raise exception using errcode = 'P0001', message = 'rating_new_account_limit';
    end if;
    insert into private.rating_events (user_id, app_id) values (p_user_id, p_app_id);
  end if;

  insert into public.reviews as r (user_id, app_id, stars, body) values (p_user_id, p_app_id, p_stars, v_body)
  on conflict (user_id, app_id) do update set stars = excluded.stars, body = excluded.body;
  return query select p_stars, v_body;
end;
$$;

-- ---------------------------------------------------------------------------
-- Grants
-- ---------------------------------------------------------------------------
revoke execute on function private.start_pairing(uuid, uuid) from public, anon, authenticated;
revoke execute on function public.start_review_pairing(uuid) from public, anon;
grant execute on function public.start_review_pairing(uuid) to authenticated;

revoke execute on function public.resolve_post_pairing(text, text, text) from public, anon, authenticated;
revoke execute on function public.review_target(uuid, uuid) from public, anon, authenticated;
revoke execute on function public.save_review(uuid, uuid, int, text) from public, anon, authenticated;
grant execute on function public.resolve_post_pairing(text, text, text) to service_role;
grant execute on function public.review_target(uuid, uuid) to service_role;
grant execute on function public.save_review(uuid, uuid, int, text) to service_role;
