-- Stars from the TV's remote again (decision 0014, changed by the owner on 2026-12-22).
-- Writing text still happens on the phone. This goes through save_review, so the
-- limits and the lock on hidden reviews are the same; text already written stays.
-- Errors (P0001): not_signed_in, and those of save_review.
create function public.rate_app(p_app_id uuid, p_stars int)
returns table (id uuid, stars int, body text, updated_at timestamptz, hidden boolean)
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_user uuid := auth.uid();
  v_body text;
begin
  if v_user is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  -- The lock save_review takes, before reading: text the phone is saving right now isn't lost.
  perform pg_advisory_xact_lock(hashtext('freesail-ratings'), hashtext(v_user::text));
  select r.body into v_body from public.reviews r where r.user_id = v_user and r.app_id = p_app_id;
  perform public.save_review(v_user, p_app_id, p_stars, v_body);
  return query select m.id, m.stars::int, m.body, m.updated_at, m.hidden from public.my_review(p_app_id) m;
end;
$$;

revoke execute on function public.rate_app(uuid, int) from public, anon;
grant execute on function public.rate_app(uuid, int) to authenticated;
