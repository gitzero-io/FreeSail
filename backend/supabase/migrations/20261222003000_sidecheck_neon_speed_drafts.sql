-- Two more TV apps as UNCLAIMED listings: SideCheck and Neon Speed.
--
-- Every value was read on 2026-12-21 (aapt2 + apksigner) from the exact APK at
-- apk_url, the developer's own GitHub release. Both have one signer and a
-- leanback (TV) launcher entry. Icons and banners are rendered from the
-- vector files in each app's source. Previews are captures of the real apps on
-- a clean TV emulator, plus one promo picture for SideCheck made from such a
-- capture. The bottom line of Neon Speed's previews (it shows the tester's IP
-- address) is covered.
--
-- They start as hidden DRAFTS with scan_status 'pending' for the VirusTotal
-- scan job. A later migration publishes the ones that come back clean.

create temporary table new_apps (like public.apps including defaults) on commit drop;
insert into new_apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url, cover_url, preview_urls)
values
  ('5eed0001-0000-4000-8000-000000000111', 'com.bastionsecurity.sidecheck', '59d9d14f0894305ea0e25503b95040b983dc82c8748852966a1a922db2b04e9f', 'SideCheck',
   'Checks the apps on your TV, and APK files before you install them. Explains in plain language what each one can do and gives it a grade; you decide what stays. Open source, no ads, no internet permission.',
   '{tools}', 'Bastion Security', 'draft', 'github', 'https://github.com/gitzero-io/SideCheck',
   '/storage/v1/object/public/app-images/seed/com.bastionsecurity.sidecheck.png', '/storage/v1/object/public/app-images/seed/banners/com.bastionsecurity.sidecheck.png',
   '{/storage/v1/object/public/app-images/seed/previews/com.bastionsecurity.sidecheck-1.jpg,/storage/v1/object/public/app-images/seed/previews/com.bastionsecurity.sidecheck-2.jpg,/storage/v1/object/public/app-images/seed/previews/com.bastionsecurity.sidecheck-3.jpg}'),

  ('5eed0001-0000-4000-8000-000000000112', 'com.neonspeed.tv', '93a7c8da4ceefaeeb1cd7e1728a591c100aec54023b1801ba6d59afb97894dad', 'Neon Speed',
   'Internet speed test for TV with a dark look and a large dial. Measures ping, jitter, download and upload using LibreSpeed servers. Open source.',
   '{tools,network}', 'Aliaz-Aliaz', 'draft', 'github', 'https://github.com/Aliaz-Aliaz/Speed-Test-For-Android-TV',
   '/storage/v1/object/public/app-images/seed/com.neonspeed.tv.png', '/storage/v1/object/public/app-images/seed/banners/com.neonspeed.tv.png',
   '{/storage/v1/object/public/app-images/seed/previews/com.neonspeed.tv-1.jpg,/storage/v1/object/public/app-images/seed/previews/com.neonspeed.tv-2.jpg}');

insert into public.apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url, cover_url, preview_urls)
select id, package_name, cert_sha256, name, description, tags, developer_name,
       status, source_type, source_url, icon_url, cover_url, preview_urls
from new_apps n
where not exists (select 1 from public.apps a where a.package_name = n.package_name);

insert into public.versions
  (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
   cert_sha256, apk_label, permissions, scan_status, status)
select v.app_id::uuid, v.version_code, v.version_name, v.min_sdk, v.apk_url, v.file_sha256,
       v.file_size, v.cert_sha256, v.apk_label, v.permissions::text[],
       v.scan_status::public.scan_status, v.status::public.listing_status
from (values
  ('5eed0001-0000-4000-8000-000000000111', 1, '1.0', 26,
   'https://github.com/gitzero-io/SideCheck/releases/download/v1.0.0/SideCheck.apk',
   '1cb1dcc2f484d2fc6eca10828b3b0f2f3eed92a95392e22a518df62f0fc728c6', 8601101,
   '59d9d14f0894305ea0e25503b95040b983dc82c8748852966a1a922db2b04e9f', 'SideCheck',
   '{android.permission.QUERY_ALL_PACKAGES,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.REQUEST_DELETE_PACKAGES,android.permission.POST_NOTIFICATIONS,android.permission.WAKE_LOCK,android.permission.ACCESS_NETWORK_STATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.FOREGROUND_SERVICE,com.bastionsecurity.sidecheck.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,moe.shizuku.manager.permission.API_V23}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000112', 3, '1.2', 24,
   'https://github.com/Aliaz-Aliaz/Speed-Test-For-Android-TV/releases/download/v1.2/app-release.apk',
   'aebd3a611a44261447d0eabba8f12c5709f177b07a8072a5dcdfb15f8bbc2915', 1131054,
   '93a7c8da4ceefaeeb1cd7e1728a591c100aec54023b1801ba6d59afb97894dad', 'Neon Speed',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,com.neonspeed.tv.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft')
) as v (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
        cert_sha256, apk_label, permissions, scan_status, status)
where exists (select 1 from public.apps a where a.id = v.app_id::uuid);

-- Short codes from the same allocator the ingest pipeline uses.
select public.allocate_short_code('app', id)
from public.apps
where id::text like '5eed0001-%' and short_code is null
order by id;
