-- Publish Smut and Lust Mobile from 20261227003000_smut_lust_jiotvz_drafts.sql.
-- Both came back clean from VirusTotal through the production scan job on
-- 2026-12-28. Each goes from draft to live, keeping the time of that check.
-- Same method as 20261224007000_publish_mobile_apps.sql.
--
-- They are 18+ (is_adult), so they show only in the TV app's 18+ section (decision 0017).
-- JioTVz stays a draft: one scanner objected, so a person decides (decision 0003).

create temporary table publish (package_name text primary key, checked_at timestamptz) on commit drop;
insert into publish values
  ('com.sysinfo.tv', '2026-12-28 06:40:02.21166+00'),
  ('com.lust.mobile', '2026-12-28 06:45:03.345787+00');

update public.versions v
set status = 'live', scan_status = 'clean', scan_checked_at = p.checked_at
from public.apps a, publish p
where v.app_id = a.id and a.package_name = p.package_name and a.is_adult
  and a.id::text like '5eed0001-%' and a.status = 'draft' and v.status = 'draft';

update public.apps a
set status = 'live'
from publish p
where a.package_name = p.package_name and a.is_adult and a.id::text like '5eed0001-%' and a.status = 'draft';
