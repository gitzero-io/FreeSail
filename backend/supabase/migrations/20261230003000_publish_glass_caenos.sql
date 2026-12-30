-- Publish Glass Launcher and CaenOS from 20261229010000_six_projects.sql.
-- Both came back clean from VirusTotal through the production scan job on
-- 2026-12-30. Each goes from draft to live, keeping the time of that check.
-- Same method as 20261224007000_publish_mobile_apps.sql.
-- Stream Goat and Deskland stay drafts until all their files are scanned.

create temporary table publish (package_name text primary key, checked_at timestamptz, repo text, asset text, tag text) on commit drop;
insert into publish values
  ('com.fares.glass', '2026-12-30 06:50:01.835629+00', 'lwrnccena-ctrl/GlassLauncher', 'app-release.apk', 'v2.53.0'),
  ('dev.caenos', '2026-12-30 06:40:07.570929+00', 'emircqn/CaenOS', 'CaenOS.apk', 'v0.1.1');

update public.versions v
set status = 'live', scan_status = 'clean', scan_checked_at = p.checked_at
from public.apps a, publish p
where v.app_id = a.id and a.package_name = p.package_name
  and a.id::text like '5eed0001-%' and a.status = 'draft' and v.status = 'draft';

update public.apps a
set status = 'live'
from publish p
where a.package_name = p.package_name and a.id::text like '5eed0001-%' and a.status = 'draft';

-- Follow their releases. The listed release counts as seen, so only newer ones are picked up.
insert into public.app_sources (app_id, kind, locator, asset_name, last_seen)
select a.id, 'github_release', p.repo, p.asset, p.tag
from public.apps a join publish p on p.package_name = a.package_name
where a.id::text like '5eed0001-%' and a.status = 'live'
  and not exists (select 1 from public.app_sources s where s.app_id = a.id);
