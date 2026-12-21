-- Publish the rest of the drafts from 20261215003000_toolbox_apps_drafts.sql
-- whose files came back clean (0 detections) from VirusTotal through the
-- production scan job on 2026-12-16. Each listed package goes from draft to
-- live, keeping the time of that check. Same method as
-- 20261216001000_publish_scanned_iptv_toolbox.sql.
--
-- TizenTube being an unpublished draft is what blocked posting it
-- (issue #39, PR #40); publishing it turns a repeat post into an update.
--
-- Not published here (they stay hidden drafts): scan result 'unknown', held
-- for review: YAACC, AT4K Launcher, Chora, StreamVault, Leanback on Fire.
--
-- Only drafts from our seed batches are touched, so a package that someone
-- else listed in the meantime is left alone.

create temporary table publish (package_name text primary key, checked_at timestamptz) on commit drop;
insert into publish values
  ('app.lumoslabs.chillhub', '2026-12-16 06:55:02.744349+00'),
  ('io.gh.reisxd.tizentube.cobalt', '2026-12-16 07:05:03.005699+00'),
  ('com.aurora.store', '2026-12-16 07:10:03.555818+00'),
  ('news.androidtv.launchonboot', '2026-12-16 07:15:04.216661+00'),
  ('com.omnisoft.vpndot', '2026-12-16 07:20:02.634483+00'),
  ('dev.projectivy.blueprint.app', '2026-12-16 07:25:03.079241+00');

update public.versions v
set status = 'live', scan_status = 'clean', scan_checked_at = p.checked_at
from public.apps a, publish p
where v.app_id = a.id and a.package_name = p.package_name
  and a.id::text like '5eed0001-%' and a.status = 'draft' and v.status = 'draft';

update public.apps a
set status = 'live'
from publish p
where a.package_name = p.package_name and a.id::text like '5eed0001-%' and a.status = 'draft';
