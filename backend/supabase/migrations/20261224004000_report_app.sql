-- Reporting an app from its page on the TV. Uses the private 'abuse' reports the
-- schema has had from the start (never shown, never counted in working_pct).
-- A report changes nothing by itself: the owner gets an alert and decides.
alter type public.abuse_reason add value if not exists 'not_working' before 'other';

-- One open report per account and app; reporting again changes the reason.
-- Errors (P0001): not_signed_in, app_not_found, report_rate_limited (20 apps a day)
create function public.report_app(p_app_id uuid, p_reason public.abuse_reason)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  me    uuid := auth.uid();
  v_app text;
  v_new boolean;
begin
  if me is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  if p_reason is null or public.is_public_app(p_app_id) is not true then
    raise exception using errcode = 'P0001', message = 'app_not_found';
  end if;
  perform pg_advisory_xact_lock(hashtext('freesail-app-reports'), hashtext(me::text));
  -- The first with this reason in a week alerts the owner; more of the same don't.
  v_new := not exists (select 1 from public.reports r
                       where r.app_id = p_app_id and r.kind = 'abuse' and r.reason = p_reason
                         and r.created_at > now() - interval '7 days');
  delete from public.reports r where r.user_id = me and r.app_id = p_app_id and r.kind = 'abuse';
  if (select count(*) from public.reports r
      where r.user_id = me and r.kind = 'abuse' and r.created_at > now() - interval '1 day') >= 20 then
    raise exception using errcode = 'P0001', message = 'report_rate_limited';
  end if;
  insert into public.reports (user_id, app_id, version_id, kind, reason)
  select me, a.id, a.latest_version_id, 'abuse', p_reason from public.apps a where a.id = p_app_id;

  if v_new then
    select a.name into v_app from public.apps a where a.id = p_app_id;
    perform private.alert_tracker('FreeSail: app reported', v_app || ': ' || replace(p_reason::text, '_', ' '));
  end if;
end;
$$;

-- For moderators: apps with reports, most reported first (docs/runbooks/app-reports.md).
create function public.reported_apps()
returns table (app_id uuid, app_name text, short_code text, status text, reports bigint, reasons jsonb, last_reported timestamptz)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  return query
    select a.id, a.name, a.short_code::text, a.status::text, sum(x.n)::bigint, jsonb_object_agg(x.reason, x.n), max(x.last)
    from (select r.app_id as app, r.reason::text as reason, count(*) as n, max(r.created_at) as last
          from public.reports r where r.kind = 'abuse' group by 1, 2) x
    join public.apps a on a.id = x.app
    group by a.id
    order by sum(x.n) desc, max(x.last) desc;
end;
$$;

revoke execute on function public.report_app(uuid, public.abuse_reason) from public, anon;
revoke execute on function public.reported_apps() from public, anon;
grant execute on function public.report_app(uuid, public.abuse_reason) to authenticated;
grant execute on function public.reported_apps() to authenticated, service_role;
