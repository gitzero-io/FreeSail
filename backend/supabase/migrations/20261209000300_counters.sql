-- FreeSail M1 / migration 03: counters and server-side timestamps.
-- Spec: docs/SPEC.md §4.2 (likes), §4.3 ("Is it working?").
--
-- Keeps on apps:
--   like_count        = number of likes                      (trigger on likes)
--   latest_version_id = highest version_code live version    (trigger on versions)
--   working_pct       = % "working" of working+broken reports on the latest
--                       live version in the last 30 days, NULL under 5 reports
--                       (trigger on reports + apps.latest_version_id)
-- A trigger can only react to a row changing, so reports ageing past 30 days
-- would never drop out on their own. A nightly pg_cron job recomputes
-- everything (and repairs like_count if it ever drifts).
--
-- Trigger functions that touch apps are SECURITY DEFINER: the like/report is
-- written by an ordinary signed-in user who has no right to update apps.

-- ---------------------------------------------------------------------------
-- updated_at: listing edits only, not counter changes
-- ---------------------------------------------------------------------------
-- Otherwise every like would bump updated_at and "recently updated" would be
-- meaningless.
create or replace function public.touch_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if (to_jsonb(new) - 'like_count' - 'working_pct' - 'updated_at')
     is distinct from
     (to_jsonb(old) - 'like_count' - 'working_pct' - 'updated_at') then
    new.updated_at := now();
  end if;
  return new;
end;
$$;

-- ---------------------------------------------------------------------------
-- Server-side timestamps
-- ---------------------------------------------------------------------------
-- Leaderboard windows and the 30-day report window depend on created_at, so
-- clients must not be able to backdate them.

create function private.likes_set_created_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.created_at := now();
  return new;
end;
$$;

create trigger likes_set_created_at
  before insert on public.likes
  for each row execute function private.likes_set_created_at();

create function private.reports_before_write()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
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

create trigger reports_before_write
  before insert or update on public.reports
  for each row execute function private.reports_before_write();

-- ---------------------------------------------------------------------------
-- like_count
-- ---------------------------------------------------------------------------
-- A single "set like_count = like_count + 1" is atomic, so simultaneous likes
-- can't lose updates.

create function private.likes_count()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if tg_op = 'INSERT' then
    update public.apps set like_count = like_count + 1 where id = new.app_id;
  elsif tg_op = 'DELETE' then
    update public.apps set like_count = greatest(like_count - 1, 0) where id = old.app_id;
  end if;
  return null;
end;
$$;

create trigger likes_count
  after insert or delete on public.likes
  for each row execute function private.likes_count();

-- ---------------------------------------------------------------------------
-- latest_version_id
-- ---------------------------------------------------------------------------

create function private.refresh_latest_version(p_app_id uuid)
returns void
language sql
security definer
set search_path = ''
as $$
  update public.apps a
  set latest_version_id = (
    select v.id from public.versions v
    where v.app_id = a.id and v.status = 'live'
    order by v.version_code desc
    limit 1
  )
  where a.id = p_app_id
    and a.latest_version_id is distinct from (
      select v.id from public.versions v
      where v.app_id = a.id and v.status = 'live'
      order by v.version_code desc
      limit 1
    );
$$;

create function private.versions_refresh_latest()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if tg_op in ('UPDATE', 'DELETE') then
    perform private.refresh_latest_version(old.app_id);
  end if;
  if tg_op in ('INSERT', 'UPDATE') and (tg_op = 'INSERT' or new.app_id <> old.app_id) then
    perform private.refresh_latest_version(new.app_id);
  end if;
  return null;
end;
$$;

create trigger versions_refresh_latest
  after insert or delete or update of status, version_code, app_id on public.versions
  for each row execute function private.versions_refresh_latest();

-- ---------------------------------------------------------------------------
-- working_pct
-- ---------------------------------------------------------------------------

create function private.recompute_working_pct(p_app_id uuid default null)
returns void
language sql
security definer
set search_path = ''
as $$
  with stats as (
    select
      a.id,
      case when count(r.id) >= 5 then
        round(100.0 * count(r.id) filter (where r.kind = 'working') / count(r.id), 2)
      end as pct
    from public.apps a
    left join public.versions v
      on v.id = a.latest_version_id and v.status = 'live'
    left join public.reports r
      on r.version_id = v.id
     and r.app_id = a.id
     and r.kind in ('working', 'broken')
     and r.created_at > now() - interval '30 days'
    where p_app_id is null or a.id = p_app_id
    group by a.id
  )
  update public.apps a
  set working_pct = s.pct
  from stats s
  where a.id = s.id and a.working_pct is distinct from s.pct;
$$;

create function private.reports_recompute()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  -- Abuse reports never affect working_pct.
  if tg_op in ('INSERT', 'UPDATE') and new.kind <> 'abuse' then
    perform private.recompute_working_pct(new.app_id);
  end if;
  if tg_op in ('UPDATE', 'DELETE') and old.kind <> 'abuse'
     and (tg_op = 'DELETE' or new.kind = 'abuse') then
    perform private.recompute_working_pct(old.app_id);
  end if;
  return null;
end;
$$;

create trigger reports_recompute
  after insert or update or delete on public.reports
  for each row execute function private.reports_recompute();

-- A new version going live starts working_pct over from that version's reports.
create function private.apps_latest_changed()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform private.recompute_working_pct(new.id);
  return null;
end;
$$;

create trigger apps_latest_changed
  after update of latest_version_id on public.apps
  for each row
  when (new.latest_version_id is distinct from old.latest_version_id)
  execute function private.apps_latest_changed();

-- ---------------------------------------------------------------------------
-- Nightly recompute
-- ---------------------------------------------------------------------------

create function private.nightly_counters()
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
$$;

create extension if not exists pg_cron;

select cron.schedule(
  'freesail-nightly-counters',
  '17 3 * * *',   -- 03:17 UTC daily
  $$ select private.nightly_counters() $$
);
