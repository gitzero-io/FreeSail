-- The app page's reviews: an optional name on a review, and how the ratings split over the stars.
-- The name belongs to one review, not to the account, and is filtered like the text.
alter table public.reviews
  add column author text check (author = btrim(author) and char_length(author) between 1 and 30);

-- How many reviews gave each number of stars; numbers nobody gave are left out.
create function public.review_breakdown(p_app_id uuid)
returns table (stars int, ratings int)
language sql
stable
security definer
set search_path = ''
as $$
  select r.stars::int, count(*)::int
  from public.reviews r
  where r.app_id = p_app_id and public.is_public_app(p_app_id)
  group by r.stars
  order by r.stars desc;
$$;

-- As before, with the name.
drop function public.app_reviews(uuid, int, timestamptz, uuid);
create function public.app_reviews(
  p_app_id    uuid,
  p_limit     int default 20,
  p_before    timestamptz default null,
  p_before_id uuid default null
)
returns table (id uuid, stars int, body text, created_at timestamptz, updated_at timestamptz, author text)
language sql
stable
security definer
set search_path = ''
as $$
  select r.id, r.stars::int, r.body, r.created_at, r.updated_at, r.author
  from public.reviews r
  where r.app_id = p_app_id
    and r.body is not null
    and public.is_public_app(p_app_id)
    and not exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)
    and (p_before is null or p_before_id is null or (r.updated_at, r.id) < (p_before, p_before_id))
  order by r.updated_at desc, r.id desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$$;

drop function public.review_target(uuid, uuid);
create function public.review_target(p_user_id uuid, p_app_id uuid)
returns table (app_name text, stars int, note text, author text)
language sql
stable
security definer
set search_path = ''
as $$
  select a.name, r.stars::int, r.body, r.author
  from public.apps a
  left join public.reviews r on r.app_id = a.id and r.user_id = p_user_id
  where a.id = p_app_id;
$$;

-- save_review as it is, plus the name. The Edge Function that's live, and rate_app,
-- don't send one: null keeps the name there is, and empty removes it.
alter function public.save_review(uuid, uuid, int, text) rename to save_review_text;
alter function public.save_review_text(uuid, uuid, int, text) set schema private;
create function public.save_review(p_user_id uuid, p_app_id uuid, p_stars int, p_body text, p_author text default null)
returns table (stars int, note text)
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  if char_length(btrim(p_author)) > 30 then
    raise exception using errcode = 'P0001', message = 'review_name_too_long';
  end if;
  return query select * from private.save_review_text(p_user_id, p_app_id, p_stars, p_body);
  if p_author is not null then
    update public.reviews r set author = nullif(btrim(p_author), '')
     where r.user_id = p_user_id and r.app_id = p_app_id
       and r.author is distinct from nullif(btrim(p_author), '');
  end if;
end;
$$;

-- Moderators see the name too: it can be the reason for a report.
drop function public.reported_reviews();
create function public.reported_reviews()
returns table (review_id uuid, app_name text, short_code text, stars int, body text, reported_body text, reports bigint,
               reasons text[], last_reported timestamptz, author uuid, author_name text)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  return query
    select r.id, a.name, a.short_code::text, r.stars::int, r.body,
           (array_agg(x.body order by x.created_at desc))[1], count(*),
           array_agg(distinct x.reason::text), max(x.created_at), r.user_id, r.author
    from private.review_reports x
    join public.reviews r on r.id = x.review_id
    join public.apps a on a.id = r.app_id
    where x.resolved_at is null
    group by r.id, a.name, a.short_code
    order by count(*) desc, max(x.created_at) desc;
end;
$$;

revoke execute on function public.review_breakdown(uuid) from public;
revoke execute on function public.app_reviews(uuid, int, timestamptz, uuid) from public;
revoke execute on function public.reported_reviews() from public, anon;
revoke execute on function public.review_target(uuid, uuid) from public, anon, authenticated;
revoke execute on function private.save_review_text(uuid, uuid, int, text) from public, anon, authenticated, service_role;
revoke execute on function public.save_review(uuid, uuid, int, text, text) from public, anon, authenticated;
grant execute on function public.review_breakdown(uuid) to anon, authenticated;
grant execute on function public.app_reviews(uuid, int, timestamptz, uuid) to anon, authenticated;
grant execute on function public.reported_reviews() to authenticated, service_role;
grant execute on function public.review_target(uuid, uuid) to service_role;
grant execute on function public.save_review(uuid, uuid, int, text, text) to service_role;
