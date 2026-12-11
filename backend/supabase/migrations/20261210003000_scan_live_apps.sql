-- Scan apps that are already live too. New submissions always go first.

create or replace function private.scan_due(v public.versions)
returns boolean
language sql
stable
set search_path = ''
as $$
  select v.scan_status = 'pending' and v.status in ('draft', 'review', 'live') and v.scan_attempts < 8
    and (v.scan_checked_at is null
      or v.scan_checked_at < now() - interval '10 minutes' * power(2, greatest(v.scan_attempts - 1, 0)));
$$;

create or replace function public.claim_scan()
returns table (version_id uuid, file_sha256 text, apk_url text)
language plpgsql
security definer
set search_path = ''
as $$
declare
  next_id uuid;
begin
  -- Tell the reviewer about files that never finished.
  update public.posts p
  set review_reasons = p.review_reasons || 'scan_stuck'::text
  from public.versions v
  where v.id = p.version_id and v.scan_status = 'pending' and v.scan_attempts >= 8
    and p.status = 'review' and not 'scan_stuck' = any(p.review_reasons);

  select v.id into next_id
  from public.versions v
  where private.scan_due(v)
  order by (v.status = 'live'), v.scan_checked_at nulls first, v.created_at
  limit 1
  for update skip locked;
  if next_id is null or not public.take_scan_quota(1) then
    return;
  end if;

  return query
    update public.versions v
    set scan_checked_at = now(), scan_attempts = v.scan_attempts + 1
    where v.id = next_id
    returning v.id, v.file_sha256::text, v.apk_url;
end;
$$;

-- Listings added before scanning existed.
update public.versions set scan_status = 'pending', scan_checked_at = null, scan_attempts = 0
where status = 'live' and scan_status = 'unknown';
