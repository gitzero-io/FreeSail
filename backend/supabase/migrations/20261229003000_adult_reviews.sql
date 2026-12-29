-- Ratings and reviews for 18+ apps, on the website (decision 0014).
--
-- is_public_app keeps leaving 18+ apps out: likes, installs, sharing and the charts still do.
-- Only the review functions ask takes_reviews instead. Apart from that one call, their text is
-- what it was, and "create or replace" keeps who may run them.

create function private.takes_reviews(p_app_id uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.apps a where a.id = p_app_id and a.status = 'live');
$$;
revoke all on function private.takes_reviews(uuid) from public, anon, authenticated;

create or replace function public.app_reviews(p_app_id uuid, p_limit integer DEFAULT 20, p_before timestamp with time zone DEFAULT NULL::timestamp with time zone, p_before_id uuid DEFAULT NULL::uuid)
 RETURNS TABLE(id uuid, stars integer, body text, created_at timestamp with time zone, updated_at timestamp with time zone, author text, verified boolean)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select r.id, r.stars::int, r.body, r.created_at, r.updated_at, r.author, private.github_login(r.user_id) is not null
  from public.reviews r
  where r.app_id = p_app_id
    and r.body is not null
    and private.takes_reviews(p_app_id)
    and not exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)
    and (p_before is null or p_before_id is null or (r.updated_at, r.id) < (p_before, p_before_id))
  order by r.updated_at desc, r.id desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$function$
;

create or replace function public.report_review(p_review_id uuid, p_reason public.review_report_reason)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  me uuid := auth.uid();
  r record;
begin
  if me is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  select x.user_id, x.app_id, x.body into r from public.reviews x where x.id = p_review_id;
  if not found or r.body is null or not private.takes_reviews(r.app_id)
     or exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id) then
    raise exception using errcode = 'P0001', message = 'review_not_found';
  end if;
  if r.user_id = me then
    raise exception using errcode = 'P0001', message = 'own_review';
  end if;
  perform pg_advisory_xact_lock(hashtext('freesail-review-reports'), hashtext(me::text));
  if (select count(*) from private.review_reports x
      where x.user_id = me and x.created_at > now() - interval '1 day') >= 20 then
    raise exception using errcode = 'P0001', message = 'report_rate_limited';
  end if;
  insert into private.review_reports (review_id, user_id, reason, body)
  values (p_review_id, me, p_reason, r.body)
  on conflict (review_id, user_id) do nothing;
end;
$function$
;

create or replace function public.review_breakdown(p_app_id uuid)
 RETURNS TABLE(stars integer, ratings integer)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select r.stars::int, count(*)::int
  from public.reviews r
  where r.app_id = p_app_id and private.takes_reviews(p_app_id)
  group by r.stars
  order by r.stars desc;
$function$
;

create or replace function private.save_review_text(p_user_id uuid, p_app_id uuid, p_stars integer, p_body text)
 RETURNS TABLE(stars integer, note text)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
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
  if private.takes_reviews(p_app_id) is not true then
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
$function$
;

create or replace function public.start_review_pairing(p_app_id uuid)
 RETURNS TABLE(token text, code text, expires_at timestamp with time zone)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if auth.uid() is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  if private.takes_reviews(p_app_id) is not true then
    raise exception using errcode = 'P0001', message = 'review_app_gone';
  end if;
  if exists (select 1 from private.review_locks l where l.user_id = auth.uid() and l.app_id = p_app_id) then
    raise exception using errcode = 'P0001', message = 'review_locked';
  end if;
  return query select * from private.start_pairing(null, p_app_id);
end;
$function$
;

