-- "Is it working?" shows from the first report. It used to wait for 5.
-- Otherwise as in 20261209000300_counters.sql: reports on the latest live
-- version, from the last 30 days; NULL while there are none.
create or replace function private.recompute_working_pct(p_app_id uuid default null)
returns void
language sql
security definer
set search_path = ''
as $$
  with stats as (
    select
      a.id,
      round(100.0 * count(r.id) filter (where r.kind = 'working') / nullif(count(r.id), 0), 2) as pct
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

-- Apps that already have 1 to 4 reports.
select private.recompute_working_pct(null);
