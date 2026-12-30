-- FreeSail seed data: 5 open-source Android TV apps as UNCLAIMED listings
-- (owner_id NULL). Runs after migrations on `supabase db reset`.
--
-- Every value below was read on 2026-12-09 from the APK attached to each
-- project's latest GitHub release:
--   file_sha256  shasum -a 256
--   package, version, minSdk, label, permissions   aapt2 dump badging
--   cert_sha256  apksigner verify --print-certs (all five: 1 signer, verifies)
-- All five declare a leanback (Android TV) launcher activity.
--
-- When a project ships a new release, the apk_url below still points at this
-- exact file (GitHub release assets are immutable per tag), so the hash stays
-- valid. Newer versions come in through the M2 ingest pipeline.
--
-- Local data only. The scan results below are stand-ins, so the files can go live here (decision 0027);
-- production has its own.
-- Icons and banners were extracted from these exact APKs by the worker and
-- live in supabase/seed-images/seed/ (uploaded to the app-images bucket by
-- `supabase start` / `db reset`, see config.jsonc). The URLs are stored as
-- paths, so clients resolve them against their own Supabase URL.

insert into public.apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url)
values
  ('5eed0000-0000-4000-8000-000000000001',
   'org.jellyfin.androidtv',
   'd881796ed2a67ff6ef9f676828723c6b1fa18e09388962cba4abc4a594a69131',
   'Jellyfin for Android TV',
   'Official Android TV client for Jellyfin, the open-source media server. Browse and play the movies, shows and music on your own Jellyfin server.',
   '{media,video,music}', 'Jellyfin',
   'live', 'github', 'https://github.com/jellyfin/jellyfin-androidtv'),

  ('5eed0000-0000-4000-8000-000000000002',
   'com.limelight',
   'd6ce3a4df15060fe488fe52441a549dee4ba199b36e2cb1ed9085cca8bfa1aca',
   'Moonlight Game Streaming',
   'Stream games from your own gaming PC to your TV over your home network. Open-source client for NVIDIA GameStream and Sunshine hosts, with controller support.',
   '{games,remote-play}', 'Moonlight Game Streaming Project',
   'live', 'github', 'https://github.com/moonlight-stream/moonlight-android'),

  ('5eed0000-0000-4000-8000-000000000003',
   'com.phlox.tvwebbrowser',
   '1e5124be7e7fcb7a6462b47a42a8567863c6fccc6fe7708cd278be4f43047c75',
   'TV Bro',
   'A web browser designed for TV remotes: D-pad cursor, voice search, bookmarks, tabs and downloads. This build uses the system WebView.',
   '{browser,tools}', 'truefedex',
   'live', 'github', 'https://github.com/truefedex/tv-bro'),

  ('5eed0000-0000-4000-8000-000000000004',
   'org.courville.nova',
   '05af6804bcad9e7e6d22d2ffc39fca1857a4aeb4385097cad91b11e5bac1f615',
   'Nova Video Player',
   'Open-source video player for your own files: local storage, USB drives and network shares (SMB, UPnP, FTP). Fetches posters and descriptions, supports subtitles.',
   '{media,video,player}', 'NOVA',
   'live', 'github', 'https://github.com/nova-video-player/aos-AVP'),

  ('5eed0000-0000-4000-8000-000000000005',
   'com.swordfish.lemuroid',
   '4fa1cb59ea4d8ca8555315eba215205f667975ba8985bbe736904f21bfebbeaf',
   'Lemuroid',
   'Open-source retro game emulator built on Libretro, with a TV interface and gamepad support. Bring your own legally obtained game files; no games are included.',
   '{games,emulator}', 'Swordfish90',
   'live', 'github', 'https://github.com/Swordfish90/Lemuroid');

insert into public.versions
  (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
   cert_sha256, apk_label, permissions, scan_status, status)
values
  ('5eed0000-0000-4000-8000-000000000001', 200299, '0.20.2', 23,
   'https://github.com/jellyfin/jellyfin-androidtv/releases/download/v0.20.2/jellyfin-androidtv-v0.20.2-release.apk',
   'c7e2c84f916a43d8403b117d64cfd289d0fac16fa86233e9aa06acdf90ac9701', 29957352,
   'd881796ed2a67ff6ef9f676828723c6b1fa18e09388962cba4abc4a594a69131', 'Jellyfin',
   '{com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.FOREGROUND_SERVICE,android.permission.RECORD_AUDIO,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.WAKE_LOCK,android.permission.RECEIVE_BOOT_COMPLETED,com.android.providers.tv.permission.READ_EPG_DATA,org.jellyfin.androidtv.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'review'),

  ('5eed0000-0000-4000-8000-000000000002', 315, '12.2', 21,
   'https://github.com/moonlight-stream/moonlight-android/releases/download/v12.2/app-nonRoot-release.apk',
   'a871f6190365386ef3ac5722a016d4da015ee1555631ec257f6e5dc3f4a45fe0', 11137885,
   'd6ce3a4df15060fe488fe52441a549dee4ba199b36e2cb1ed9085cca8bfa1aca', 'Moonlight',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.VIBRATE,android.permission.WAKE_LOCK,android.permission.ACCESS_WIFI_STATE,android.permission.CAPTURE_KEYBOARD,com.android.providers.tv.permission.READ_EPG_DATA,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.CHANGE_WIFI_MULTICAST_STATE}',
   'unknown', 'review'),

  ('5eed0000-0000-4000-8000-000000000003', 87, '3.1.1', 24,
   'https://github.com/truefedex/tv-bro/releases/download/v3.1.1/tvbro-3.1.1-generic-geckoExcluded.apk',
   'da9e0b34d67251604b6430b51647601141905450396a0acb75a986550cf31f12', 4050821,
   '1e5124be7e7fcb7a6462b47a42a8567863c6fccc6fe7708cd278be4f43047c75', 'TV Bro: TV Web Browser',
   '{android.permission.POST_NOTIFICATIONS,android.permission.RECORD_AUDIO,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.WAKE_LOCK,android.permission.ACCESS_COARSE_LOCATION,android.permission.CAMERA,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.QUERY_ALL_PACKAGES,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_LOCAL_NETWORK,com.phlox.tvwebbrowser.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'review'),

  ('5eed0000-0000-4000-8000-000000000004', 2677366, '6.6.12-20261209.1911', 23,
   'https://github.com/nova-video-player/aos-AVP/releases/download/v6.6.12/org.courville.nova-2677366-6.6.12-20261209.1911-universal-release.apk',
   '75a6d3993e01a3364787719323c95a37a9dcdca00126c1d461c6b68f5f819a43', 94790439,
   '05af6804bcad9e7e6d22d2ffc39fca1857a4aeb4385097cad91b11e5bac1f615', 'Nova Video Player',
   '{android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.USB_PERMISSION,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.BLUETOOTH_CONNECT,android.permission.SYSTEM_ALERT_WINDOW,android.permission.WAKE_LOCK,android.permission.INTERNET,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_VIDEO,android.permission.READ_MEDIA_VISUAL_USER_SELECTED,android.permission.READ_EXTERNAL_STORAGE,android.permission.POST_NOTIFICATIONS,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.CHANGE_WIFI_STATE,android.permission.CHANGE_WIFI_MULTICAST_STATE,android.permission.BROADCAST_STICKY,android.permission.RECEIVE_BOOT_COMPLETED,com.android.providers.tv.permission.READ_EPG_DATA,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.RECORD_AUDIO,org.courville.nova.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'review'),

  ('5eed0000-0000-4000-8000-000000000005', 252, '1.17.0', 23,
   'https://github.com/Swordfish90/Lemuroid/releases/download/1.17.0/lemuroid-app-free-dynamic-release.apk',
   'd44cfa0cdc3e43fd91df97f625938366ccef9793b06a80b9e6fad97a6cd88e51', 11985230,
   '4fa1cb59ea4d8ca8555315eba215205f667975ba8985bbe736904f21bfebbeaf', 'Lemuroid',
   '{android.permission.INTERNET,android.permission.READ_EXTERNAL_STORAGE,android.permission.VIBRATE,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.POST_NOTIFICATIONS,android.permission.ACCESS_NETWORK_STATE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.RECORD_AUDIO,android.permission.WAKE_LOCK,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.FOREGROUND_SERVICE,com.android.providers.tv.permission.READ_EPG_DATA,com.swordfish.lemuroid.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'review');

update public.versions
set scan_status = 'clean', scan_hits = 0, scan_checked_at = now(),
    scan_report_url = 'https://www.virustotal.com/gui/file/' || file_sha256, status = 'live'
where app_id::text like '5eed0000-%';

-- Scrambled short codes, through the same allocator the ingest pipeline uses.
select public.allocate_short_code('app', id)
from public.apps
where id::text like '5eed0000-%'
order by id;

-- Icons (app-images/seed/<package>.*) and covers (the app's own TV banner).
update public.apps a
   set icon_url  = '/storage/v1/object/public/app-images/seed/' || v.icon,
       cover_url = '/storage/v1/object/public/app-images/seed/banners/' || v.banner
  from (values
    ('org.jellyfin.androidtv', 'org.jellyfin.androidtv.png',     'org.jellyfin.androidtv.png'),
    ('com.limelight',          'com.limelight.png',              'com.limelight.png'),
    ('com.phlox.tvwebbrowser', 'com.phlox.tvwebbrowser.webp',    'com.phlox.tvwebbrowser.webp'),
    ('org.courville.nova',     'org.courville.nova.webp',        'org.courville.nova.webp'),
    ('com.swordfish.lemuroid', 'com.swordfish.lemuroid.png',     'com.swordfish.lemuroid.png')
  ) as v (package_name, icon, banner)
 where a.package_name = v.package_name;
