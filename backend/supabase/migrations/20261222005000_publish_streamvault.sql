-- Publish StreamVault, a draft from 20261215002000_iptv_players_drafts.sql.
-- It was held on 'unknown' (one or two engines objected). The production scan
-- job has since found it clean twice: 2026-12-22 07:30 and 20:50 UTC, 0
-- detections. The owner asked to publish it if the second one was clean.
-- Same method as 20261222004000_publish_sidecheck_neon_speed.sql.
--
-- Only our own seeded draft is touched, and only the exact file that was scanned.

update public.versions v
set status = 'live', scan_status = 'clean', scan_checked_at = '2026-12-22 20:50:01.721865+00'
from public.apps a
where v.app_id = a.id and a.package_name = 'com.streamvault.app'
  and a.id::text like '5eed0001-%' and a.status = 'draft' and v.status = 'draft'
  and v.file_sha256 = '4de34f143549c8013c403659dc059fe8ce7849d299f3571436b9da4eaae9fb08';

update public.apps a
set status = 'live'
where a.package_name = 'com.streamvault.app' and a.id::text like '5eed0001-%' and a.status = 'draft'
  and exists (select 1 from public.versions v where v.app_id = a.id and v.status = 'live');
