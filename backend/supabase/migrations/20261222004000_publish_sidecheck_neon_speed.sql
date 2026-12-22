-- Publish the two drafts from 20261222003000_sidecheck_neon_speed_drafts.sql.
-- Both files came back clean (0 detections) from VirusTotal through the
-- production scan job on 2026-12-22. Each goes from draft to live, keeping the
-- time of that check. Same method as 20261222001000_publish_scanned_toolbox_rest.sql.
--
-- Only our own seeded drafts are touched, so a package that someone else
-- listed in the meantime is left alone.

create temporary table publish (package_name text primary key, checked_at timestamptz) on commit drop;
insert into publish values
  ('com.bastionsecurity.sidecheck', '2026-12-22 08:00:03.640331+00'),
  ('com.neonspeed.tv', '2026-12-22 08:05:03.207838+00');

update public.versions v
set status = 'live', scan_status = 'clean', scan_checked_at = p.checked_at
from public.apps a, publish p
where v.app_id = a.id and a.package_name = p.package_name
  and a.id::text like '5eed0001-%' and a.status = 'draft' and v.status = 'draft';

update public.apps a
set status = 'live'
from publish p
where a.package_name = p.package_name and a.id::text like '5eed0001-%' and a.status = 'draft';
