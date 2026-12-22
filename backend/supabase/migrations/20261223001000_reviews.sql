-- Star ratings and community reviews (FreeSail 1.0, priority 1; decision 0014).
--
-- One row per account and app: 1 to 5 stars, and optionally a written review.
--   Stars   the TV writes them itself (rate_app, under row level security).
--   Text    only through set_review_body, which the Edge Function calls after
--           the content filter: the same phone hand-off as notes. Clients have
--           no right to the body column, so nothing skips the filter.
--   apps    rating_count, rating_sum and rating_avg are kept by a trigger, the
--           same way as like_count, and repaired nightly.
--   Abuse   anyone signed in can report a review; a moderator hides or keeps it.
--           Hiding hides the text, not the stars, and outlives the row: deleting
--           a hidden review and writing it again doesn't bring it back.

-- ---------------------------------------------------------------------------
-- Table
-- ---------------------------------------------------------------------------
create table public.reviews (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid not null references public.users (id) on delete cascade,
  app_id     uuid not null references public.apps (id) on delete cascade,
  stars      smallint not null check (stars between 1 and 5),
  body       text check (char_length(body) between 1 and 500),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (user_id, app_id)
);
create index reviews_app_shown_idx on public.reviews (app_id, updated_at desc, id desc) where body is not null;

alter table public.reviews enable row level security;

-- Columns: no client may write body or the timestamps.
revoke all on public.reviews from public, anon, authenticated;
grant select, insert (user_id, app_id, stars), update (stars), delete on public.reviews to authenticated;

-- Other people's reviews are read through app_reviews, which leaves out user_id.
create policy reviews_read_own on public.reviews
  for select to authenticated
  using (user_id = (select auth.uid()) or (select public.is_moderator()));
create policy reviews_insert_own on public.reviews
  for insert to authenticated
  with check (user_id = (select auth.uid()) and public.is_public_app(app_id));
create policy reviews_update_own on public.reviews
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));
create policy reviews_delete_own on public.reviews
  for delete to authenticated
  using (user_id = (select auth.uid()));

-- A review whose text a moderator hid. Kept apart from the row, so it survives a delete.
create table private.review_locks (
  user_id    uuid not null references public.users (id) on delete cascade,
  app_id     uuid not null references public.apps (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, app_id)
);
revoke all on private.review_locks from public, anon, authenticated;

create function private.reviews_touch()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if (new.stars, new.body) is distinct from (old.stars, old.body) then
    new.updated_at := now();
  end if;
  return new;
end;
$$;
create trigger reviews_touch
  before update on public.reviews
  for each row execute function private.reviews_touch();

-- ---------------------------------------------------------------------------
-- Limits, as for likes (20261217005000_like_limits.sql)
-- ---------------------------------------------------------------------------
-- For a signed-in account (seeds and the service role are not limited):
--   rating_rate_limited       10 ratings a minute, or 50 a day
--   rating_new_account_limit  an account less than a day old has rated 10 different apps
-- Logged apart, because deleting a rating would otherwise free its place.
create table private.rating_events (
  user_id uuid not null,
  app_id  uuid not null,
  at      timestamptz not null default now()
);
create index rating_events_user_time_idx on private.rating_events (user_id, at);
revoke all on private.rating_events from public, anon, authenticated;

create function private.ratings_guard()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  me uuid := auth.uid();
  per_minute constant integer := 10;
  per_day    constant integer := 50;
  new_apps   constant integer := 10;
  new_age    constant interval := interval '24 hours';
  joined timestamptz;
begin
  if me is null then
    return new;
  end if;
  perform pg_advisory_xact_lock(hashtext('freesail-ratings'), hashtext(me::text));

  if (select count(*) from private.rating_events e where e.user_id = me and e.at > now() - interval '1 minute') >= per_minute
     or (select count(*) from private.rating_events e where e.user_id = me and e.at > now() - interval '1 day') >= per_day then
    raise exception using errcode = 'P0001', message = 'rating_rate_limited';
  end if;
  select u.created_at into joined from public.users u where u.id = me;
  if joined is not null and joined > now() - new_age
     and not exists (select 1 from private.rating_events e where e.user_id = me and e.app_id = new.app_id)
     and (select count(distinct e.app_id) from private.rating_events e where e.user_id = me) >= new_apps then
    raise exception using errcode = 'P0001', message = 'rating_new_account_limit';
  end if;
  return new;
end;
$$;

create function private.ratings_log()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if auth.uid() is not null then
    insert into private.rating_events (user_id, app_id) values (new.user_id, new.app_id);
  end if;
  return null;
end;
$$;

create trigger ratings_guard
  before insert or update of stars on public.reviews
  for each row execute function private.ratings_guard();
create trigger ratings_log
  after insert or update of stars on public.reviews
  for each row execute function private.ratings_log();

select cron.schedule('freesail-rating-events-purge', '27 4 * * *',
  $$ delete from private.rating_events where at < now() - interval '2 days' $$);

-- ---------------------------------------------------------------------------
-- Averages and counts on apps
-- ---------------------------------------------------------------------------
-- The average is computed from the exact sum, so it never drifts by rounding.
alter table public.apps
  add column rating_count int not null default 0 check (rating_count >= 0),
  add column rating_sum   int not null default 0 check (rating_sum >= 0),
  add column rating_avg   numeric(3, 2)
    generated always as (case when rating_count > 0 then round(rating_sum::numeric / rating_count, 2) end) stored;

-- As in 20261217007000_search.sql, plus the rating columns: a rating isn't a listing edit.
create or replace function public.touch_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if (to_jsonb(new) - 'like_count' - 'working_pct' - 'updated_at' - 'search_doc' - 'search_name'
        - 'rating_count' - 'rating_sum' - 'rating_avg')
     is distinct from
     (to_jsonb(old) - 'like_count' - 'working_pct' - 'updated_at' - 'search_doc' - 'search_name'
        - 'rating_count' - 'rating_sum' - 'rating_avg') then
    new.updated_at := now();
  end if;
  return new;
end;
$$;

-- One statement each, so simultaneous ratings can't lose updates.
create function private.reviews_count()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if tg_op = 'INSERT' then
    update public.apps set rating_count = rating_count + 1, rating_sum = rating_sum + new.stars where id = new.app_id;
  elsif tg_op = 'DELETE' then
    update public.apps set rating_count = rating_count - 1, rating_sum = rating_sum - old.stars where id = old.app_id;
  elsif new.stars <> old.stars then
    update public.apps set rating_sum = rating_sum + new.stars - old.stars where id = new.app_id;
  end if;
  return null;
end;
$$;
create trigger reviews_count
  after insert or delete or update of stars on public.reviews
  for each row execute function private.reviews_count();

-- As in 20261209000300_counters.sql, plus ratings.
create or replace function private.nightly_counters()
returns void
language sql
security definer
set search_path = ''
as $$
  -- Age out reports older than 30 days.
  select private.recompute_working_pct(null);

  -- Repair like_count if it ever drifted (e.g. a manual data fix).
  update public.apps a
  set like_count = coalesce(l.n, 0)
  from public.apps a2
  left join (select app_id, count(*)::int as n from public.likes group by app_id) l
    on l.app_id = a2.id
  where a.id = a2.id and a.like_count <> coalesce(l.n, 0);

  -- The same for ratings.
  update public.apps a
  set rating_count = coalesce(r.n, 0), rating_sum = coalesce(r.total, 0)
  from public.apps a2
  left join (select app_id, count(*)::int as n, sum(stars)::int as total from public.reviews group by app_id) r
    on r.app_id = a2.id
  where a.id = a2.id and (a.rating_count, a.rating_sum) is distinct from (coalesce(r.n, 0), coalesce(r.total, 0));
$$;

-- ---------------------------------------------------------------------------
-- TV: rate, and read
-- ---------------------------------------------------------------------------
-- This account's own review of an app, or no rows. hidden: a moderator hid its text.
create function public.my_review(p_app_id uuid)
returns table (id uuid, stars int, body text, updated_at timestamptz, hidden boolean)
language sql
stable
security definer
set search_path = ''
as $$
  select r.id, r.stars::int, r.body, r.updated_at,
         exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)
  from public.reviews r
  where r.app_id = p_app_id and r.user_id = auth.uid();
$$;

-- Rates an app, or changes the rating; the text stays. Runs as the caller, so
-- the policies and column rights above decide. Errors (P0001): invalid_stars,
-- rating_rate_limited, rating_new_account_limit.
create function public.rate_app(p_app_id uuid, p_stars int)
returns table (id uuid, stars int, body text, updated_at timestamptz, hidden boolean)
language plpgsql
volatile
security invoker
set search_path = ''
as $$
#variable_conflict use_column
begin
  if p_stars is null or p_stars not between 1 and 5 then
    raise exception using errcode = 'P0001', message = 'invalid_stars';
  end if;
  insert into public.reviews (user_id, app_id, stars) values (auth.uid(), p_app_id, p_stars)
  on conflict (user_id, app_id) do update set stars = excluded.stars;
  return query select * from public.my_review(p_app_id);
end;
$$;

-- Written reviews of a public app, newest first, without saying who wrote them.
-- For the next page pass the last row's updated_at and id.
create function public.app_reviews(
  p_app_id    uuid,
  p_limit     int default 20,
  p_before    timestamptz default null,
  p_before_id uuid default null
)
returns table (id uuid, stars int, body text, created_at timestamptz, updated_at timestamptz)
language sql
stable
security definer
set search_path = ''
as $$
  select r.id, r.stars::int, r.body, r.created_at, r.updated_at
  from public.reviews r
  where r.app_id = p_app_id
    and r.body is not null
    and public.is_public_app(p_app_id)
    and not exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)
    and (p_before is null or p_before_id is null or (r.updated_at, r.id) < (p_before, p_before_id))
  order by r.updated_at desc, r.id desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$$;

-- ---------------------------------------------------------------------------
-- Writing the text from a phone: a pairing, like notes
-- ---------------------------------------------------------------------------
alter table private.post_pairings
  add column review_id uuid references public.reviews (id) on delete cascade,
  add constraint post_pairings_one_target check (report_id is null or review_id is null);

-- As in 20261209003000_report_notes.sql, plus the review a pairing is for.
drop function private.start_pairing(uuid);
create function private.start_pairing(p_report_id uuid, p_review_id uuid)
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
     and (p.review_id is null) = (p_review_id is null);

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

  insert into private.post_pairings (user_id, code, token_hash, report_id, review_id)
  values (v_user, v_code, sha256(convert_to(v_token, 'UTF8')), p_report_id, p_review_id)
  returning post_pairings.expires_at into v_exp;

  return query select v_token, v_code, v_exp;
end;
$$;

create or replace function public.start_post_pairing()
returns table (token text, code text, expires_at timestamptz)
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  return query select * from private.start_pairing(null, null);
end;
$$;

create or replace function public.start_note_pairing(p_report_id uuid)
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
  return query select * from private.start_pairing(p_report_id, null);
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
  where p.user_id = auth.uid() and p.report_id is null and p.review_id is null
  order by p.created_at desc
  limit 1;
$$;

drop function public.resolve_post_pairing(text, text, text);
create function public.resolve_post_pairing(p_token text, p_code text, p_ip text)
returns table (pairing_id uuid, user_id uuid, new_token text, report_id uuid, review_id uuid)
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
  return query select p.id, p.user_id, v_new, p.report_id, p.review_id;
end;
$$;

-- For one of this account's own reviews. Errors (P0001): not_signed_in,
-- review_not_found, review_locked (a moderator hid it), pairing_rate_limited
create function public.start_review_pairing(p_review_id uuid)
returns table (token text, code text, expires_at timestamptz)
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  r record;
begin
  if auth.uid() is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  select x.user_id, x.app_id into r from public.reviews x where x.id = p_review_id and x.user_id = auth.uid();
  if not found then
    raise exception using errcode = 'P0001', message = 'review_not_found';
  end if;
  if exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id) then
    raise exception using errcode = 'P0001', message = 'review_locked';
  end if;
  return query select * from private.start_pairing(null, p_review_id);
end;
$$;

-- What the phone page shows.
create function public.review_target(p_review_id uuid)
returns table (app_name text, stars int, note text)
language sql
stable
security definer
set search_path = ''
as $$
  select a.name, r.stars::int, r.body
  from public.reviews r join public.apps a on a.id = r.app_id
  where r.id = p_review_id;
$$;

-- p_body is already filtered by the Edge Function; empty removes the text and
-- keeps the stars. Errors (P0001): review_not_found, review_too_long, review_locked
create function public.set_review_body(p_review_id uuid, p_body text)
returns text
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_body text := nullif(btrim(p_body), '');
  r record;
begin
  if char_length(v_body) > 500 then
    raise exception using errcode = 'P0001', message = 'review_too_long';
  end if;
  select x.user_id, x.app_id into r from public.reviews x where x.id = p_review_id for update;
  if not found then
    raise exception using errcode = 'P0001', message = 'review_not_found';
  end if;
  if exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id) then
    raise exception using errcode = 'P0001', message = 'review_locked';
  end if;
  update public.reviews x set body = v_body where x.id = p_review_id;
  return v_body;
end;
$$;

-- ---------------------------------------------------------------------------
-- Reports and moderation
-- ---------------------------------------------------------------------------
create type public.review_report_reason as enum ('spam', 'abusive', 'off_topic');

-- body: the text as it was when reported, in case it's edited afterwards.
create table private.review_reports (
  review_id   uuid not null references public.reviews (id) on delete cascade,
  user_id     uuid not null references public.users (id) on delete cascade,
  reason      public.review_report_reason not null,
  body        text not null,
  created_at  timestamptz not null default now(),
  resolved_at timestamptz,
  primary key (review_id, user_id)
);
create index review_reports_user_time_idx on private.review_reports (user_id, created_at);
revoke all on private.review_reports from public, anon, authenticated;

-- Tells the owner's phone about a review's first open report. Best effort, like
-- the review alert (20261215001000_review_alerts.sql).
create function private.alert_review_report()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  topic text;
  app   text;
begin
  if (select count(*) from private.review_reports x where x.review_id = new.review_id and x.resolved_at is null) > 1 then
    return null;
  end if;
  select decrypted_secret into topic from vault.decrypted_secrets where name = 'freesail_ntfy_topic';
  if topic is null then
    return null;
  end if;
  select a.name into app from public.reviews r join public.apps a on a.id = r.app_id where r.id = new.review_id;
  perform net.http_post(
    url := 'https://ntfy.sh',
    headers := jsonb_build_object('content-type', 'application/json'),
    body := jsonb_build_object(
      'topic', topic,
      'title', 'FreeSail: review reported',
      'message', format('%s: %s', coalesce(app, '?'), new.reason),
      'tags', jsonb_build_array('triangular_flag_on_post')
    ),
    timeout_milliseconds := 10000
  );
  return null;
exception when others then
  raise warning 'review report alert not sent: %', sqlerrm;
  return null;
end;
$$;
create trigger review_reports_alert
  after insert on private.review_reports
  for each row execute function private.alert_review_report();

-- Reporting the same review again changes nothing. Errors (P0001):
-- not_signed_in, review_not_found (gone, hidden or without text), own_review,
-- report_rate_limited (20 a day)
create function public.report_review(p_review_id uuid, p_reason public.review_report_reason)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  me uuid := auth.uid();
  r record;
begin
  if me is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  select x.user_id, x.app_id, x.body into r from public.reviews x where x.id = p_review_id;
  if not found or r.body is null or not public.is_public_app(r.app_id)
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
$$;

-- Moderators: reviews with open reports, most reported first (docs/runbooks/reviews.md).
create function public.reported_reviews()
returns table (review_id uuid, app_name text, short_code text, stars int, body text,
               reported_body text, reports bigint, reasons text[], last_reported timestamptz, author uuid)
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
           array_agg(distinct x.reason::text), max(x.created_at), r.user_id
    from private.review_reports x
    join public.reviews r on r.id = x.review_id
    join public.apps a on a.id = r.app_id
    where x.resolved_at is null
    group by r.id, a.name, a.short_code
    order by count(*) desc, max(x.created_at) desc;
end;
$$;

-- Moderators: hide a review's text, or keep it (also brings a hidden one back).
-- Either way its open reports are settled. Errors (P0001): not_allowed, review_not_found
create function public.moderate_review(p_review_id uuid, p_hide boolean)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  r record;
begin
  perform private.require_staff();
  select x.user_id, x.app_id into r from public.reviews x where x.id = p_review_id;
  if not found then
    raise exception using errcode = 'P0001', message = 'review_not_found';
  end if;
  if p_hide then
    insert into private.review_locks (user_id, app_id) values (r.user_id, r.app_id) on conflict do nothing;
  else
    delete from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id;
  end if;
  update private.review_reports x set resolved_at = now() where x.review_id = p_review_id and x.resolved_at is null;
end;
$$;

-- ---------------------------------------------------------------------------
-- Ratings on the charts, in Search and in Browse
-- ---------------------------------------------------------------------------
-- As in 20261209000500_read_api.sql and 20261217007000_search.sql, with
-- rating_avg and rating_count added at the end. Older TVs ignore them.
drop function public.leaderboard(text, int, int);
create function public.leaderboard(
  p_period text,
  p_limit  int default 50,
  p_offset int default 0
)
returns table (
  rank           bigint,
  app_id         uuid,
  short_code     text,
  name           text,
  developer_name text,
  icon_url       text,
  cover_url      text,
  like_count     int,
  period_likes   bigint,
  score          numeric,
  working_pct    numeric,
  listed_at      timestamptz,
  rating_avg     numeric,
  rating_count   int
)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  if p_period not in ('week', 'month', 'all', 'rising') then
    raise exception using errcode = 'P0001', message = 'invalid_period',
      detail = 'period must be week, month, all or rising';
  end if;

  return query
  with windowed as (
    select
      a.id,
      count(l.app_id) filter (where l.created_at > now() - interval '7 days')  as likes_7d,
      count(l.app_id) filter (where l.created_at > now() - interval '30 days') as likes_30d,
      count(l.app_id) filter (where l.created_at <= now() - interval '7 days'
                                and l.created_at >  now() - interval '35 days') as likes_prev_28d
    from public.apps a
    left join public.likes l
      on l.app_id = a.id and l.created_at > now() - interval '35 days'
    where a.status = 'live' and not a.is_adult
    group by a.id
  ),
  scored as (
    select
      a.*,
      case p_period
        when 'week'   then w.likes_7d
        when 'month'  then w.likes_30d
        when 'rising' then w.likes_7d
        else a.like_count::bigint
      end as p_likes,
      case p_period
        when 'week'   then w.likes_7d::numeric
        when 'month'  then w.likes_30d::numeric
        when 'rising' then round(w.likes_7d / (w.likes_prev_28d / 4.0 + 1), 3)
        else a.like_count::numeric
      end as p_score
    from public.apps a
    join windowed w on w.id = a.id
    where p_period <> 'rising' or a.listed_at > now() - interval '60 days'
  )
  select
    row_number() over (order by s.p_score desc, s.like_count desc, s.listed_at asc, s.id),
    s.id, s.short_code::text, s.name, s.developer_name, s.icon_url, s.cover_url,
    s.like_count, s.p_likes, s.p_score, s.working_pct, s.listed_at,
    s.rating_avg, s.rating_count
  from scored s
  where p_period = 'all' or s.p_likes > 0
  order by 1
  limit least(greatest(coalesce(p_limit, 50), 1), 100)
  offset greatest(coalesce(p_offset, 0), 0);
end;
$$;

drop function public.search_apps(text, text, text, int, text);
create function public.search_apps(
  p_query    text default null,
  p_category text default null,
  p_sort     text default 'relevance',
  p_limit    int  default 30,
  p_cursor   text default null
)
returns table (
  id                  uuid,
  short_code          text,
  name                text,
  description         text,
  developer_name      text,
  icon_url            text,
  cover_url           text,
  like_count          int,
  working_pct         numeric,
  package_name        text,
  cert_sha256         text,
  tags                text[],
  latest_version_code bigint,
  cursor              text,
  rating_avg          numeric,
  rating_count        int
)
language plpgsql
stable
security invoker
set search_path = ''
as $$
#variable_conflict use_column
declare
  q     text := left(btrim(regexp_replace(coalesce(p_query, ''), '\s+', ' ', 'g')), 100);
  qn    text;
  tsq   tsquery;
  cats  text[];
  sort  text := coalesce(p_sort, 'relevance');
  c     jsonb;
  c1 numeric; c2 numeric; c3 numeric; c4 text; c5 uuid;
begin
  if sort not in ('relevance', 'popular', 'new', 'updated', 'name') then
    raise exception using errcode = 'P0001', message = 'invalid_sort',
      detail = 'sort must be relevance, popular, new, updated or name';
  end if;
  if p_category is not null then
    -- The TV's categories (tv-app util/Categories.kt), as tag keys: lowercase
    -- letters and digits only, like tagKey() there ("Live TV" -> "livetv").
    cats := case p_category
      when 'video'     then array['media', 'video', 'player', 'players', 'movies', 'mediacenter']
      when 'music'     then array['music', 'audio', 'radio', 'podcasts']
      when 'games'     then array['games', 'game', 'emulator', 'emulators', 'remoteplay', 'retro']
      when 'live_tv'   then array['livetv', 'sports', 'news']
      when 'browsers'  then array['browser', 'browsers', 'web']
      when 'network'   then array['vpn', 'network', 'networking', 'remoteaccess']
      when 'launchers' then array['launcher', 'launchers', 'keyboard', 'homescreen']
      when 'tools'     then array['tools', 'tool', 'utilities', 'utility', 'files']
      when 'kids'      then array['kids', 'children', 'family']
    end;
    if cats is null then
      raise exception using errcode = 'P0001', message = 'invalid_category';
    end if;
  end if;
  if p_cursor is not null then
    begin
      c := p_cursor::jsonb;
      c1 := (c ->> 0)::numeric; c2 := (c ->> 1)::numeric; c3 := (c ->> 2)::numeric;
      c4 := c ->> 3; c5 := (c ->> 4)::uuid;
    exception when others then
      raise exception using errcode = 'P0001', message = 'invalid_cursor';
    end;
    if jsonb_typeof(c) <> 'array' or jsonb_array_length(c) <> 5 or c5 is null then
      raise exception using errcode = 'P0001', message = 'invalid_cursor';
    end if;
  end if;

  if q <> '' then
    qn := public.search_key(q);
    -- Every word as a prefix, all required: "smart tu" -> 'smart':* & 'tu':*
    select to_tsquery('simple'::regconfig, string_agg(quote_literal(w) || ':*', ' & '))
      into tsq
      from regexp_split_to_table(public.search_fold(q), '[^[:alnum:]]+') w
     where w <> '';
  else
    sort := case sort when 'relevance' then 'popular' else sort end;
  end if;

  return query
  with matched as (
    select
      a.*,
      a.search_name as nname,
      case
        when q = '' then 5
        when q ~ '^[0-9]{5,7}$' and a.short_code = q then 0
        when qn <> '' and a.search_name = qn then 1
        when qn <> '' and a.search_name like qn || '%' then 2
        when tsq is not null and a.search_doc @@ tsq then 3
        when qn <> '' and (
               (char_length(qn) >= 3 and a.search_name like '%' || qn || '%')
            or a.search_name operator(extensions.%) qn
            -- A typo in one word of a longer name ("jellyfn"); too loose for very short queries.
            or (char_length(qn) >= 4 and qn operator(extensions.<%) a.search_name)
        ) then 4
      end as tier
    from public.apps a
    where a.status = 'live' and not a.is_adult
      -- The same tests as the tiers, written so the GIN indexes can find the
      -- candidates first instead of scoring every app.
      and (q = ''
        or a.short_code = q
        or a.search_doc @@ tsq
        or (qn <> '' and a.search_name like qn || '%')
        or (char_length(qn) >= 3 and a.search_name like '%' || qn || '%')
        or (qn <> '' and a.search_name operator(extensions.%) qn)
        or (char_length(qn) >= 4 and qn operator(extensions.<%) a.search_name))
      and (cats is null or exists (
        select 1 from unnest(a.tags) t where regexp_replace(lower(t), '[^[:alnum:]]', '', 'g') = any (cats)))
  ),
  keyed as (
    select
      m.*,
      v.version_code as v_code,
      -- Ascending sort keys: k1, k2, k3, k4 (text, "C" collation), id.
      case
        when sort = 'relevance' then m.tier::numeric
        when sort = 'popular'   then -m.like_count::numeric
        when sort = 'new'       then -round(extract(epoch from coalesce(m.listed_at, m.created_at))::numeric, 3)
        when sort = 'updated'   then -round(extract(epoch from coalesce(v.created_at, m.listed_at, m.created_at))::numeric, 3)
        else 0
      end as k1,
      case
        when sort = 'relevance' and m.tier = 3 then -round(ts_rank(m.search_doc, tsq)::numeric, 6)
        when sort = 'relevance' and m.tier = 4 then -round(greatest(extensions.similarity(m.nname, qn), extensions.word_similarity(qn, m.nname))::numeric, 6)
        else 0
      end as k2,
      case when sort = 'relevance' then -m.like_count::numeric else 0 end as k3,
      lower(m.name) collate "C" as k4
    from matched m
    left join public.versions v on v.id = m.latest_version_id
    where m.tier is not null
  )
  select
    k.id, k.short_code::text, k.name, k.description, k.developer_name, k.icon_url, k.cover_url,
    k.like_count, k.working_pct, k.package_name, k.cert_sha256::text, k.tags, k.v_code,
    jsonb_build_array(k.k1, k.k2, k.k3, k.k4, k.id)::text,
    k.rating_avg, k.rating_count
  from keyed k
  where p_cursor is null
     or (k.k1, k.k2, k.k3, k.k4, k.id) > (c1, c2, c3, c4 collate "C", c5)
  order by k.k1, k.k2, k.k3, k.k4, k.id
  limit least(greatest(coalesce(p_limit, 30), 1), 60);
end;
$$;

-- ---------------------------------------------------------------------------
-- Privileges
-- ---------------------------------------------------------------------------
revoke execute on function private.reviews_touch() from public, anon, authenticated;
revoke execute on function private.ratings_guard() from public, anon, authenticated;
revoke execute on function private.ratings_log() from public, anon, authenticated;
revoke execute on function private.reviews_count() from public, anon, authenticated;
revoke execute on function private.alert_review_report() from public, anon, authenticated;
revoke execute on function private.start_pairing(uuid, uuid) from public, anon, authenticated;

revoke execute on function public.my_review(uuid) from public, anon;
revoke execute on function public.rate_app(uuid, int) from public, anon;
revoke execute on function public.start_review_pairing(uuid) from public, anon;
revoke execute on function public.report_review(uuid, public.review_report_reason) from public, anon;
revoke execute on function public.reported_reviews() from public, anon;
revoke execute on function public.moderate_review(uuid, boolean) from public, anon;
grant execute on function public.my_review(uuid) to authenticated;
grant execute on function public.rate_app(uuid, int) to authenticated;
grant execute on function public.start_review_pairing(uuid) to authenticated;
grant execute on function public.report_review(uuid, public.review_report_reason) to authenticated;
grant execute on function public.reported_reviews() to authenticated, service_role;
grant execute on function public.moderate_review(uuid, boolean) to authenticated, service_role;

revoke execute on function public.app_reviews(uuid, int, timestamptz, uuid) from public;
revoke execute on function public.leaderboard(text, int, int) from public;
revoke execute on function public.search_apps(text, text, text, int, text) from public;
grant execute on function public.app_reviews(uuid, int, timestamptz, uuid) to anon, authenticated;
grant execute on function public.leaderboard(text, int, int) to anon, authenticated;
grant execute on function public.search_apps(text, text, text, int, text) to anon, authenticated;

revoke execute on function public.resolve_post_pairing(text, text, text) from public, anon, authenticated;
revoke execute on function public.review_target(uuid) from public, anon, authenticated;
revoke execute on function public.set_review_body(uuid, text) from public, anon, authenticated;
grant execute on function public.resolve_post_pairing(text, text, text) to service_role;
grant execute on function public.review_target(uuid) to service_role;
grant execute on function public.set_review_body(uuid, text) to service_role;
