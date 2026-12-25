-- Publish the 20 phone and tablet apps from 20261224006000_mobile_apps_drafts.sql.
-- All came back clean from VirusTotal through the production scan job on
-- 2026-12-23. Each goes from draft to live, keeping the time of that check.
-- Same method as 20261222004000_publish_sidecheck_neon_speed.sql.
--
-- Only our own seeded drafts are touched, so a package that someone else
-- listed in the meantime is left alone.

create temporary table publish (package_name text primary key, checked_at timestamptz) on commit drop;
insert into publish values
  ('app.alextran.immich', '2026-12-23 17:15:02.182465+00'),
  ('app.organicmaps.web', '2026-12-23 18:05:01.95888+00'),
  ('ch.protonmail.android', '2026-12-23 18:35:02.20791+00'),
  ('com.brave.browser', '2026-12-23 18:25:01.741704+00'),
  ('com.ichi2.anki', '2026-12-23 17:10:01.795423+00'),
  ('com.junkfood.seal', '2026-12-23 17:40:01.238325+00'),
  ('com.kunzisoft.keepass.libre', '2026-12-23 18:10:02.002334+00'),
  ('com.nextcloud.client', '2026-12-23 17:30:01.776273+00'),
  ('com.termux', '2026-12-23 17:50:01.311292+00'),
  ('com.x8bit.bitwarden', '2026-12-23 18:30:03.017898+00'),
  ('de.danoeh.antennapod', '2026-12-23 18:15:02.847153+00'),
  ('helium314.keyboard', '2026-12-23 17:05:01.727625+00'),
  ('io.ente.auth.independent', '2026-12-23 17:45:02.474349+00'),
  ('md.obsidian', '2026-12-23 17:55:01.696448+00'),
  ('net.cozic.joplin', '2026-12-23 17:35:02.338089+00'),
  ('net.thunderbird.android', '2026-12-23 18:00:02.784716+00'),
  ('org.breezyweather', '2026-12-23 17:00:02.330769+00'),
  ('org.fossify.gallery', '2026-12-23 17:20:02.157968+00'),
  ('org.joinmastodon.android', '2026-12-23 17:25:01.256655+00'),
  ('org.mozilla.firefox', '2026-12-23 18:20:01.96956+00');

update public.versions v
set status = 'live', scan_status = 'clean', scan_checked_at = p.checked_at
from public.apps a, publish p
where v.app_id = a.id and a.package_name = p.package_name
  and a.id::text like '5eed0001-%' and a.status = 'draft' and v.status = 'draft';

update public.apps a
set status = 'live'
from publish p
where a.package_name = p.package_name and a.id::text like '5eed0001-%' and a.status = 'draft';
