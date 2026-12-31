-- Crew picks, Message in a Bottle and the Lighthouse (decision 0033). Needs 20261231002000_miles.sql.

-- ---------------------------------------------------------------- Crew picks
-- What was Community picks: the favorites of Navigators and Captains (250 miles and up) come first, then the others as
-- before. The same rules decide what may be in it at all. The name stays, for the TV apps out there.
CREATE OR REPLACE FUNCTION public.community_picks(p_limit integer DEFAULT 20, p_every boolean DEFAULT false)
 RETURNS TABLE(rank bigint, app_id uuid, short_code text, name text, developer_name text, icon_url text, cover_url text, like_count integer, working_pct numeric, rating_avg numeric, rating_count integer)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  with crew as (
    select m.user_id from private.miles m group by m.user_id having sum(m.miles) >= 250
  ),
  candidates as (
    select a.*, (a.rating_sum + 5 * 3.5) / (a.rating_count + 5) as stars
    from public.apps a
    where a.status = 'live' and not a.is_adult and a.package_name is not null
      and (p_every or a.tv_ready is distinct from false)
      and (a.like_count >= 2 or a.rating_count >= 2)
  ),
  signals as (
    select c.*,
      (select count(*) from public.likes l join crew on crew.user_id = l.user_id
        where l.app_id = c.id and l.user_id is distinct from c.owner_id) as crew,
      (select count(*) from public.reviews r
        where r.app_id = c.id and r.body is not null
          and not exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)) as written,
      (select count(*) from public.reports r
        where r.app_id = c.id and r.kind = 'working' and r.created_at > now() - interval '30 days') as works,
      (select count(*) from public.reports r
        where r.app_id = c.id and r.kind = 'broken' and r.created_at > now() - interval '30 days') as broken,
      (select count(distinct i.device_id) from public.installs i
        where i.app_id = c.id and i.created_at > now() - interval '30 days') as tvs
    from candidates c
    where c.stars >= 3
  ),
  scored as (
    select s.*,
      3 * ln(1 + s.like_count) + 4 * (s.stars - 3.5) + 2 * ln(1 + s.written)
        + ln(1 + s.works) - 2 * ln(1 + s.broken) + ln(1 + least(s.tvs, 200)) as score
    from signals s
    where s.broken < 2 or s.broken <= s.works
  )
  select row_number() over (order by s.crew desc, s.score desc, s.listed_at, s.id),
         s.id, s.short_code::text, s.name, s.developer_name, s.icon_url, s.cover_url,
         s.like_count, s.working_pct, s.rating_avg, s.rating_count
  from scored s
  where s.score > 0
  order by 1
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$function$;

-- ---------------------------------------------------------------- Message in a Bottle
-- A short note from an app's Verified Developer to the people who have the app. Everyone gets all of them and the TV
-- shows those for its own apps: which apps a TV has stays on that TV.
create table private.bottles (
  id         bigint generated always as identity primary key,
  app_id     uuid not null references public.apps (id) on delete cascade,
  user_id    uuid not null references public.users (id) on delete cascade,
  body       text not null check (char_length(body) between 10 and 200),
  sent_at    timestamptz not null default now(),
  removed_at timestamptz
);
create index bottles_app_idx on private.bottles (app_id, sent_at desc);
alter table private.bottles enable row level security; -- no policies: definer functions only
revoke all on private.bottles from public, anon, authenticated;

-- Errors (P0001): not_developer, bottle_length, bottle_link, bottle_too_soon
create function public.send_bottle(p_app_id uuid, p_text text)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  v_text text := btrim(regexp_replace(coalesce(p_text, ''), '[[:space:][:cntrl:]]+', ' ', 'g'));
begin
  if auth.uid() is null
     or not exists (select 1 from public.apps a where a.id = p_app_id and a.owner_id = auth.uid() and not a.is_adult)
     or public.app_badge(p_app_id) is distinct from 'developer' then
    raise exception using errcode = 'P0001', message = 'not_developer';
  end if;
  if char_length(v_text) not between 10 and 200 then
    raise exception using errcode = 'P0001', message = 'bottle_length';
  end if;
  -- No addresses: the note comes up on people's TVs, and must not send them elsewhere.
  if v_text ~* '(://|www\.|[a-z0-9-]\.(com|net|org|io|app|dev|gg|tv|me|co|xyz|link|ly|info|site|online|shop|to|ru|cc)\M|@[a-z0-9])' then
    raise exception using errcode = 'P0001', message = 'bottle_link';
  end if;
  perform pg_advisory_xact_lock(hashtext('freesail-bottles'), hashtext(p_app_id::text));
  -- A removed one counts too.
  if exists (select 1 from private.bottles b where b.app_id = p_app_id and b.sent_at > now() - interval '30 days') then
    raise exception using errcode = 'P0001', message = 'bottle_too_soon';
  end if;
  insert into private.bottles (app_id, user_id, body) values (p_app_id, auth.uid(), v_text);
end;
$$;

-- The notes of the last 30 days, while the app is live and still has its badge.
create function public.bottles()
returns table (id bigint, app_id uuid, package_name text, app text, body text, sent_at timestamptz)
language sql
stable
security definer
set search_path = ''
as $$
  select b.id, b.app_id, a.package_name, a.name, b.body, b.sent_at
  from private.bottles b join public.apps a on a.id = b.app_id
  where b.removed_at is null and b.sent_at > now() - interval '30 days'
    and a.status = 'live' and not a.is_adult and a.owner_id = b.user_id and public.app_badge(a.id) = 'developer'
  order by b.id desc
  limit 200;
$$;

-- For My posts: your apps with the Verified Developer badge, the last note, and when the next one can go.
create function public.my_bottles()
returns table (app_id uuid, name text, icon_url text, bottle_id bigint, body text, sent_at timestamptz, removed boolean, next_at timestamptz)
language sql
stable
security definer
set search_path = ''
as $$
  select a.id, a.name, a.icon_url, b.id, b.body, b.sent_at, b.removed_at is not null,
         case when b.sent_at > now() - interval '30 days' then b.sent_at + interval '30 days' end
  from public.apps a
  left join lateral (select * from private.bottles x where x.app_id = a.id and x.user_id = auth.uid() order by x.id desc limit 1) b on true
  where a.owner_id = auth.uid() and a.status = 'live' and not a.is_adult and public.app_badge(a.id) = 'developer'
  order by a.created_at desc;
$$;

-- Takes a note back: its writer, or a moderator.
create function public.remove_bottle(p_id bigint)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  if not exists (select 1 from private.bottles b where b.id = p_id and b.user_id = auth.uid()) then
    perform private.require_staff();
  end if;
  update private.bottles set removed_at = now() where id = p_id and removed_at is null;
end;
$$;

-- ---------------------------------------------------------------- the Lighthouse
-- What the page about safety counts: the newest file of every live app, and when a scan last finished.
create function public.lighthouse()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  with files as (
    select 'android' as kind, v.scan_status, v.scan_checked_at
    from public.apps a join public.versions v on v.id = a.latest_version_id and v.status = 'live'
    where a.status = 'live'
    union all
    select 'computer', d.scan_status, d.scan_checked_at
    from public.apps a join public.downloads d on d.app_id = a.id and d.status = 'live' and d.kind = 'file'
    where a.status = 'live'
  )
  select jsonb_build_object(
    'android_clean', count(*) filter (where kind = 'android' and scan_status = 'clean'),
    'android_objected', count(*) filter (where kind = 'android' and scan_status = 'unknown'),
    'computer_clean', count(*) filter (where kind = 'computer' and scan_status = 'clean'),
    'computer_objected', count(*) filter (where kind = 'computer' and scan_status = 'unknown'),
    'last_checked', max(scan_checked_at))
  from files;
$$;

revoke execute on function public.send_bottle(uuid, text), public.my_bottles(), public.remove_bottle(bigint) from public, anon;
grant execute on function public.send_bottle(uuid, text), public.my_bottles(), public.remove_bottle(bigint) to authenticated;
revoke execute on function public.bottles(), public.lighthouse() from public;
grant execute on function public.bottles(), public.lighthouse() to anon, authenticated;
