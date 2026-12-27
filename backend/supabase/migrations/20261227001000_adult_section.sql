-- The 18+ section (decision 0017). 18+ apps stay out of every existing read path:
-- is_public_app, the policies on apps and versions, lookup_code, leaderboard,
-- search_apps, sharing, likes and reviews are unchanged. These two functions are the
-- only way to read them, and FreeSail calls them only after its own 18+ question and PIN.
--
-- That lock is on the TV. Anyone with the app's public key could call these, so they
-- give nothing beyond what any listing shows. They are not an age check by themselves.

create function public.adult_apps()
returns table (
  id             uuid,
  short_code     text,
  name           text,
  description    text,
  developer_name text,
  icon_url       text,
  cover_url      text,
  like_count     int,
  package_name   text,
  cert_sha256    text,
  tags           text[],
  latest         jsonb
)
language sql
stable
security definer
set search_path = ''
as $$
  select a.id, a.short_code::text, a.name, a.description, a.developer_name, a.icon_url, a.cover_url,
         a.like_count, a.package_name, a.cert_sha256, a.tags,
         jsonb_build_object('version_code', v.version_code)
  from public.apps a
  join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  where a.status = 'live' and a.is_adult
  order by lower(a.name), a.id
  limit 200;
$$;

-- One 18+ app, in the shape the TV reads a normal app's page in. Null for any other app.
create function public.adult_app(p_app_id uuid)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'id', a.id, 'short_code', a.short_code, 'name', a.name, 'description', a.description, 'tags', a.tags,
    'developer_name', a.developer_name, 'icon_url', a.icon_url, 'cover_url', a.cover_url,
    'preview_urls', a.preview_urls, 'like_count', a.like_count,
    'package_name', a.package_name, 'cert_sha256', a.cert_sha256,
    'source_type', a.source_type, 'is_adult', true,
    'latest', jsonb_build_object(
      'id', v.id, 'version_code', v.version_code, 'version_name', v.version_name, 'min_sdk', v.min_sdk,
      'apk_url', v.apk_url, 'file_sha256', v.file_sha256, 'file_size', v.file_size, 'cert_sha256', v.cert_sha256,
      'permissions', v.permissions, 'scan_status', v.scan_status, 'scan_checked_at', v.scan_checked_at,
      'created_at', v.created_at),
    'modified_of', (select jsonb_build_object('name', o.name, 'short_code', o.short_code)
                    from public.apps o where o.id = a.modified_of_app_id and o.status = 'live'))
  from public.apps a
  join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  where a.id = p_app_id and a.status = 'live' and a.is_adult;
$$;

revoke execute on function public.adult_apps() from public;
revoke execute on function public.adult_app(uuid) from public;
grant execute on function public.adult_apps() to anon, authenticated;
grant execute on function public.adult_app(uuid) to anon, authenticated;

-- Reporting works for 18+ apps too: it matters most there (illegal content).
-- Same as 20261224004000 except the first check: any live app, not only a public one.
create or replace function public.report_app(p_app_id uuid, p_reason public.abuse_reason)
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
  if p_reason is null or not exists (select 1 from public.apps a where a.id = p_app_id and a.status = 'live') then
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
