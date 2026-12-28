-- Three apps the owner asked for on 2026-12-27, as UNCLAIMED listings (owner_id NULL),
-- added the same way as 20261224006000_mobile_apps_drafts.sql.
-- Smut and Lust Mobile are 18+ (is_adult): once published they show only in the
-- 18+ section (decision 0017). JioTVz is a normal listing.
--
-- Every value was read on 2026-12-27 with the FreeSail worker's inspect code
-- (aapt2 + apksigner) from the exact APK at apk_url. All have one signer.
-- Smut's address names a commit, because updates/Smut.apk changes with each build.
-- Its Android label is "System Info": that is the app's discreet mode.
--
-- They start as hidden DRAFTS with scan_status 'pending' for the VirusTotal
-- scan job. A later migration publishes the ones that come back clean.
--
-- Apps whose package is already listed are skipped.

create temporary table new_apps (like public.apps including defaults) on commit drop;
insert into new_apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url, cover_url, is_adult)
values
  ('5eed0001-0000-4000-8000-000000000138', 'com.sysinfo.tv', '2fba161220a0d74a9fb5d922ba788b5ae8d585aa3d6be5fb39916805fee411cd', 'Smut',
   'Adult video browser for Android TV that searches several adult sites in one place, with an optional PIN. Installs under the name "System Info" with a plain icon until you choose otherwise in its setup. Open source.',
   '{video}', 'ProfoundBandit86', 'draft', 'apk_url', 'https://gitlab.com/ProfoundBandit86/smut-tv',
   '/storage/v1/object/public/app-images/seed/com.sysinfo.tv.png', '/storage/v1/object/public/app-images/seed/banners/com.sysinfo.tv.png', true),

  ('5eed0001-0000-4000-8000-000000000139', 'com.lust.mobile', '9ee4fbfab7d072905b0434237add9f5b0c7b0801343073d88317371c26c897f9', 'Lust Mobile',
   'Adult video browser for phones and tablets that searches several adult sites in one place, with downloads, casting and a discreet mode. Open source.',
   '{mobile,video}', 'ProfoundBandit86', 'draft', 'apk_url', 'https://gitlab.com/ProfoundBandit86/lust-mobile',
   '/storage/v1/object/public/app-images/seed/com.lust.mobile.png', null, true),

  ('5eed0001-0000-4000-8000-000000000140', 'com.jiotvz.exo', '41b803ac003a0bbeb9160dcd7311b74d30dd84f7c3e381a988f617a73e8eb2d5', 'JioTVz',
   'Unofficial TV app for watching JioTV live channels with your own Jio account and plan. Signs in with your Jio number and a one-time code. Not made by Jio.',
   '{video}', 'developernextdoor', 'draft', 'github', 'https://github.com/developernextdoor/jiotvz_exo',
   '/storage/v1/object/public/app-images/seed/com.jiotvz.exo.png', '/storage/v1/object/public/app-images/seed/banners/com.jiotvz.exo.png', false);

insert into public.apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url, cover_url, is_adult)
select id, package_name, cert_sha256, name, description, tags, developer_name,
       status, source_type, source_url, icon_url, cover_url, is_adult
from new_apps n
where not exists (select 1 from public.apps a where a.package_name = n.package_name);

insert into public.versions
  (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
   cert_sha256, apk_label, permissions, scan_status, status)
select v.app_id::uuid, v.version_code, v.version_name, v.min_sdk, v.apk_url, v.file_sha256,
       v.file_size, v.cert_sha256, v.apk_label, v.permissions::text[],
       v.scan_status::public.scan_status, v.status::public.listing_status
from (values
  ('5eed0001-0000-4000-8000-000000000138', 519447, '0.1.0', 23,
   'https://gitlab.com/ProfoundBandit86/smut-tv/-/raw/fa5614f0/updates/Smut-0.1.0.apk',
   '3df14b423ddd4eca1bdc37caceb6e0e49f33d0f986cea2f3a1d2e6ae4d899877', 24890582,
   '2fba161220a0d74a9fb5d922ba788b5ae8d585aa3d6be5fb39916805fee411cd', 'System Info',
   '{android.permission.INTERNET,android.permission.RECORD_AUDIO,android.permission.ACCESS_NETWORK_STATE,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.POST_NOTIFICATIONS,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,com.sysinfo.tv.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000139', 22, '0.10.0', 26,
   'https://gitlab.com/api/v4/projects/ProfoundBandit86%2Flust-mobile/packages/generic/lust-mobile-apk/0.10.0/LustMobile-0.10.0.apk',
   'ae596692794e0df07d1f699b34dd8880c861cb6b9b92f2618a99cb4f856d003d', 33975126,
   '9ee4fbfab7d072905b0434237add9f5b0c7b0801343073d88317371c26c897f9', 'Lust',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.FOREGROUND_SERVICE,com.lust.mobile.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000140', 58, '55.3-exo', 21,
   'https://github.com/developernextdoor/jiotvz_exo/releases/download/v55.2/JioTVz-v55.2-exo.apk',
   'dd51be09615aca6f5c309cda1e03b964961ff4915c22183bf01d33c7a0c448e8', 26894356,
   '41b803ac003a0bbeb9160dcd7311b74d30dd84f7c3e381a988f617a73e8eb2d5', 'JioTVz Exo',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,com.jiotvz.exo.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft')
) as v (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
        cert_sha256, apk_label, permissions, scan_status, status)
where exists (select 1 from public.apps a where a.id = v.app_id::uuid);

-- Short codes from the same allocator the ingest pipeline uses.
select public.allocate_short_code('app', id)
from public.apps
where id in ('5eed0001-0000-4000-8000-000000000138', '5eed0001-0000-4000-8000-000000000139',
             '5eed0001-0000-4000-8000-000000000140') and short_code is null
order by id;
