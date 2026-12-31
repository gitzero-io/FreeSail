-- Publish the waiting versions of Surfshark, TiviMate and RetroGuide Player (20261230004000).
--
-- Their download links always serve the newest file. Since that changed, TVs refuse to install the listed version: the
-- fingerprint doesn't match. VirusTotal had nothing against the new files (production scan job, 2026-12-30), and on
-- 2026-12-31 the links still served exactly these files.
-- FCTV33 is left out: its new version was flagged and the listing is hidden.
--
-- Named by fingerprint, and only what the scan policy would publish, so a fresh database, where nothing is scanned yet,
-- stays as it was. The trigger on versions makes the newest live version the listed one; the old one stays as history.

update public.versions v
set status = 'live'
from public.apps a
where a.id = v.app_id and a.status = 'live' and v.status = 'review'
  and v.cert_sha256 = a.cert_sha256
  and (a.package_name, v.file_sha256) in (
    ('com.surfshark.vpnclient.android', '5b5f43c35cd397795de4b5195bdc015d48ba1325bd1c4591b1fa0b582c79ae27'),
    ('ar.tvplayer.tv', 'c6d3ee9ae28e47a2abe1575fe5696aa1ab9f055ecd815bb2927574b7ff7e572c'),
    ('stream.retroguide.player', 'cf19e4831e261152702ff21a55626dba4f9afe38f5c8b11c8325bb590d2611c4'))
  and v.version_code > (select max(x.version_code) from public.versions x where x.app_id = a.id and x.status = 'live')
  and public.scan_policy(v.id) = 'publish';
