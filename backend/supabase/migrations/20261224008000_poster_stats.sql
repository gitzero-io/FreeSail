-- Statistics for people who post apps (decision 0016): each poster sees how
-- their own live apps are doing. No account is needed to be counted, and what
-- is stored can't be joined into a history of one person or device.
--
-- 1. Page views and opens: record_app_event(), one row per app, day and device.
--    The device is a code that is different for every app and every day:
--    - TV app: a hash of a random secret that never leaves the TV, the app and
--      the UTC day (FreeSailApi.eventVisitor)
--    - website: a hash made here of the address and browser with a random salt;
--      the salt is deleted after its day, and nothing is kept in the browser
-- 2. Flood guard: from one network at most 50 new devices and 50 install
--    records per app and day are counted. It holds salted hashes, never an
--    address, and is emptied every night.
-- 3. my_app_stats(): the numbers, for the signed-in account's own apps only.

-- ---------------------------------------------------------------------------
-- Tables (private: nobody reads or writes them through the API)
-- ---------------------------------------------------------------------------
create table private.event_salts (
  day  date primary key,
  salt text not null
);

create table private.event_guard (
  day date not null,
  key text not null,
  n   int  not null default 1,
  primary key (day, key)
);

create table private.app_events (
  app_id  uuid not null references public.apps (id) on delete cascade,
  day     date not null,
  kind    text not null check (kind in ('view', 'open')),
  visitor uuid not null,
  surface text not null check (surface in ('tv', 'web')),
  n       int  not null default 1,
  primary key (app_id, day, kind, visitor)
);
create index app_events_day_idx on private.app_events (day);

-- Finished days, as plain numbers; these stay when the rows above are deleted.
create table private.app_event_totals (
  app_id  uuid not null references public.apps (id) on delete cascade,
  day     date not null,
  kind    text not null,
  devices int  not null,
  n       int  not null,
  primary key (app_id, day, kind)
);

alter table private.event_salts      enable row level security;
alter table private.event_guard      enable row level security;
alter table private.app_events       enable row level security;
alter table private.app_event_totals enable row level security;

-- ---------------------------------------------------------------------------
-- Helpers
-- ---------------------------------------------------------------------------
-- A code for [p_what] that can't be made again once today's salt is gone.
create function private.daily_code(p_what text)
returns text
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  today date := (now() at time zone 'utc')::date;
  s     text;
begin
  select e.salt into s from private.event_salts e where e.day = today;
  if s is null then
    insert into private.event_salts (day, salt)
    values (today, gen_random_uuid()::text || gen_random_uuid()::text)
    on conflict (day) do nothing;
    select e.salt into s from private.event_salts e where e.day = today;
  end if;
  return encode(sha256(convert_to(s || '|' || p_what, 'utf8')), 'hex');
end;
$$;

-- One header of the current API request; null outside one.
create function private.request_header(p_name text)
returns text
language sql
stable
set search_path = ''
as $$
  select nullif(nullif(current_setting('request.headers', true), '')::json ->> p_name, '');
$$;

create function private.request_ip()
returns text
language sql
stable
set search_path = ''
as $$
  select coalesce(private.request_header('cf-connecting-ip'),
                  nullif(trim(split_part(private.request_header('x-forwarded-for'), ',', 1)), ''));
$$;

-- Counts one more [p_what] for this network today; false once there are too many.
create function private.within_guard(p_what text, p_max int)
returns boolean
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  ip    text := private.request_ip();
  total int;
begin
  if ip is null then return true; end if;
  insert into private.event_guard as g (day, key)
  values ((now() at time zone 'utc')::date, private.daily_code(p_what || '|' || ip))
  on conflict (day, key) do update set n = g.n + 1
  returning g.n into total;
  return total <= p_max;
end;
$$;

revoke execute on function private.daily_code(text), private.request_header(text), private.request_ip(),
  private.within_guard(text, int) from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- Recording
-- ---------------------------------------------------------------------------
-- A page view counts once per device and day. Opens (the app started with
-- FreeSail's Open button) are added up, at most 20 per device and day.
-- Anything that doesn't count is ignored without an error.
create function public.record_app_event(p_app_id uuid, p_kind text, p_visitor uuid default null)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  today date := (now() at time zone 'utc')::date;
  who   uuid := p_visitor;
begin
  if p_kind is null or p_kind not in ('view', 'open') or not public.is_public_app(p_app_id) then return; end if;
  if who is null then
    if private.request_ip() is null then return; end if;
    who := substr(private.daily_code('visitor|' || p_app_id || '|' || private.request_ip() || '|'
                  || coalesce(private.request_header('user-agent'), '')), 1, 32)::uuid;
  end if;

  update private.app_events e
  set n = case when p_kind = 'open' then least(e.n + 1, 20) else 1 end
  where e.app_id = p_app_id and e.day = today and e.kind = p_kind and e.visitor = who;
  if found then return; end if;

  if not private.within_guard(p_kind || '|' || p_app_id, 50) then return; end if;
  insert into private.app_events (app_id, day, kind, visitor, surface)
  values (p_app_id, today, p_kind, who, case when p_visitor is null then 'web' else 'tv' end)
  on conflict do nothing;
end;
$$;

revoke execute on function public.record_app_event(uuid, text, uuid) from public;
grant execute on function public.record_app_event(uuid, text, uuid) to anon, authenticated;

-- Install records past the guard are dropped quietly. A problem in the guard
-- itself must never stop an install record.
create function private.installs_guard()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if not private.within_guard('install|' || new.app_id, 50) then return null; end if;
  return new;
exception when others then
  return new;
end;
$$;
revoke execute on function private.installs_guard() from public, anon, authenticated;

create trigger installs_guard before insert on public.installs
  for each row execute function private.installs_guard();

-- Every night: finished days become totals; rows go after 90 days, salts and
-- guard after their own day.
create function private.roll_up_app_events()
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  today date := (now() at time zone 'utc')::date;
begin
  insert into private.app_event_totals as t (app_id, day, kind, devices, n)
  select e.app_id, e.day, e.kind, count(*), sum(e.n)
  from private.app_events e
  where e.day < today and e.day >= today - 90
  group by e.app_id, e.day, e.kind
  on conflict (app_id, day, kind) do update set devices = excluded.devices, n = excluded.n;
  delete from private.app_events  where day < today - 90;
  delete from private.event_salts where day < today;
  delete from private.event_guard where day < today;
end;
$$;
revoke execute on function private.roll_up_app_events() from public, anon, authenticated;

select cron.schedule('freesail-app-events-rollup', '7 0 * * *', $$ select private.roll_up_app_events() $$);

-- ---------------------------------------------------------------------------
-- Reading
-- ---------------------------------------------------------------------------
-- Only totals: never a device, an account or a time of day.
--   devices        devices that ever installed the app through FreeSail
--   new_devices    those whose FIRST install was in the last p_days UTC days
--   installs       installs and updates since listing: each version once per
--                  device, so repeating an install doesn't add up
--   new_installs   the same, in the period
--   prev_*         the p_days before that; null while the app wasn't yet listed
--                  for all of them (nothing fair to compare with)
--   views, opens   in the period (see record_app_event)
--   daily          [{"day","devices","installs","views","opens"}], zeros included
-- None of it needs an account, so it can be faked; nothing public or ranked
-- uses these numbers.
create function public.my_app_stats(p_days int default 30)
returns table (
  app_id        uuid,
  short_code    text,
  name          text,
  icon_url      text,
  listed_at     timestamptz,
  devices       bigint,
  new_devices   bigint,
  prev_devices  bigint,
  installs      bigint,
  new_installs  bigint,
  prev_installs bigint,
  views         bigint,
  opens         bigint,
  favorites     int,
  rating_avg    numeric,
  rating_count  int,
  shares        bigint,
  daily         jsonb
)
language sql
stable
security definer
set search_path = ''
as $$
  with span as (
    select d.today - d.n + 1 as start, d.today, d.n
    from (select (now() at time zone 'utc')::date as today,
                 least(greatest(coalesce(p_days, 30), 7), 90) as n) d
  ),
  mine as (
    select a.* from public.apps a
    where a.owner_id = (select auth.uid()) and a.status = 'live'
  ),
  firsts as (   -- each version's first install on each device
    select i.app_id, i.device_id, (min(i.created_at) at time zone 'utc')::date as day
    from public.installs i
    where i.app_id in (select m.id from mine m)
    group by i.app_id, i.device_id, i.version_id
  ),
  per_day as (
    select x.app_id, x.day, sum(x.devices) as devices, sum(x.installs) as installs, sum(x.views) as views, sum(x.opens) as opens
    from (
      select f.app_id, f.day, 0 as devices, count(*) as installs, 0 as views, 0 as opens from firsts f group by 1, 2
      union all
      select d.app_id, d.day, count(*), 0, 0, 0
      from (select f.app_id, f.device_id, min(f.day) as day from firsts f group by 1, 2) d group by 1, 2
      union all
      select e.app_id, e.day, 0, 0, sum(e.n) filter (where e.kind = 'view'), sum(e.n) filter (where e.kind = 'open')
      from private.app_events e
      where e.app_id in (select m.id from mine m) and e.day >= (select s.start from span s)
      group by 1, 2
    ) x
    group by x.app_id, x.day
  ),
  sums as (
    select m.id,
      coalesce(sum(p.devices), 0)::bigint as devices,
      coalesce(sum(p.devices)  filter (where p.day >= s.start), 0)::bigint as new_devices,
      coalesce(sum(p.devices)  filter (where p.day >= s.start - s.n and p.day < s.start), 0)::bigint as prev_devices,
      coalesce(sum(p.installs), 0)::bigint as installs,
      coalesce(sum(p.installs) filter (where p.day >= s.start), 0)::bigint as new_installs,
      coalesce(sum(p.installs) filter (where p.day >= s.start - s.n and p.day < s.start), 0)::bigint as prev_installs,
      coalesce(sum(p.views)    filter (where p.day >= s.start), 0)::bigint as views,
      coalesce(sum(p.opens)    filter (where p.day >= s.start), 0)::bigint as opens,
      (m.listed_at at time zone 'utc')::date <= s.start - s.n as comparable
    from mine m cross join span s left join per_day p on p.app_id = m.id
    group by m.id, m.listed_at, s.start, s.n
  )
  select m.id, m.short_code::text, m.name, m.icon_url, m.listed_at,
    c.devices, c.new_devices, case when c.comparable then c.prev_devices end,
    c.installs, c.new_installs, case when c.comparable then c.prev_installs end,
    c.views, c.opens,
    m.like_count, m.rating_avg, m.rating_count,
    (select count(*) from public.shares sh where sh.app_id = m.id),
    (select jsonb_agg(jsonb_build_object('day', g.d::date,
        'devices', coalesce(p.devices, 0), 'installs', coalesce(p.installs, 0),
        'views', coalesce(p.views, 0), 'opens', coalesce(p.opens, 0)) order by g.d)
      from generate_series(s.start::timestamp, s.today::timestamp, interval '1 day') g(d)
      left join per_day p on p.app_id = m.id and p.day = g.d::date)
  from mine m
  cross join span s
  join sums c on c.id = m.id
  order by c.new_devices desc, m.name;
$$;

revoke execute on function public.my_app_stats(int) from public, anon;
grant execute on function public.my_app_stats(int) to authenticated;
