-- 15 more open-source / free Android TV apps as UNCLAIMED listings (owner_id
-- NULL), like the 5 in seed.sql. A migration rather than seed.sql so it reaches
-- the hosted project with `db push`.
--
-- Every value was read on 2026-12-09 by the FreeSail worker (/inspect: aapt2 +
-- apksigner) from the exact official APK at apk_url. All 15 have one signer and
-- a leanback (TV) launcher entry. Icons and banners come from those APKs and
-- live in supabase/seed-images/seed/ (uploaded with `supabase seed buckets`).
-- scan_status is 'unknown': no malware scan has been run on these files yet.
--
-- Apps whose package is already listed (e.g. posted by someone first) are
-- skipped, so this never collides with a community listing.

create temporary table new_apps (like public.apps including defaults) on commit drop;
insert into new_apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url, cover_url)
values
  ('5eed0001-0000-4000-8000-000000000006', 'org.smarttube.stable', '109735aa24fe85e2e1623ebb3b1ecc4bf4263f4c6374e4411d646bfa2eda482a', 'SmartTube',
   'Watch YouTube on your TV without ads, with SponsorBlock, playback speed and quality controls built for remotes. Open source; not affiliated with Google or YouTube.',
   '{video,ad-free}', 'Yuriy Liskov', 'live', 'github', 'https://github.com/yuliskov/SmartTube',
   '/storage/v1/object/public/app-images/seed/org.smarttube.stable.png', '/storage/v1/object/public/app-images/seed/banners/org.smarttube.stable.png'),

  ('5eed0001-0000-4000-8000-000000000007', 'org.xbmc.kodi', 'f517b44b5db5e62a6c1ec55ba47526db7de0d61f6ba26a7987520e293499b8d5', 'Kodi',
   'Open-source media center for the movies, shows, music and photos on your own drives and home network. Official build from kodi.tv.',
   '{media,video,music}', 'Kodi Foundation', 'live', 'apk_url', 'https://kodi.tv/download/android/',
   '/storage/v1/object/public/app-images/seed/org.xbmc.kodi.png', '/storage/v1/object/public/app-images/seed/banners/org.xbmc.kodi.png'),

  ('5eed0001-0000-4000-8000-000000000008', 'org.videolan.vlc', 'c8768d2cea0c4b622e419b4b4715981946821e4ebc035fb41776cad395a7f68e', 'VLC',
   'The free, open-source player that plays almost any video or audio file, network stream or disc image, with subtitles and audio track choice.',
   '{video,music,player}', 'VideoLAN', 'live', 'apk_url', 'https://www.videolan.org/vlc/download-android.html',
   '/storage/v1/object/public/app-images/seed/org.videolan.vlc.png', '/storage/v1/object/public/app-images/seed/banners/org.videolan.vlc.png'),

  ('5eed0001-0000-4000-8000-000000000009', 'com.brouken.player', '3cb97dba57d3d0bc190bae5f1f3a841643bcd9399bc31028ce25775d93d0109d', 'Just Player',
   'Simple, fast video player built on ExoPlayer, with wide format support, subtitles and audio passthrough. Open source with no ads.',
   '{video,player}', 'Marcel Dopita', 'live', 'github', 'https://github.com/moneytoo/Player',
   '/storage/v1/object/public/app-images/seed/com.brouken.player.png', '/storage/v1/object/public/app-images/seed/banners/com.brouken.player.png'),

  ('5eed0001-0000-4000-8000-000000000010', 'is.xyz.mpv', 'fae7f9d02385cc24d96e88436603e23ea6aec7649ad1250abbb4837daab82fff', 'mpv',
   'Video player based on mpv, with hardware decoding, advanced subtitle rendering and support for nearly every format.',
   '{video,player}', 'mpv-android', 'live', 'github', 'https://github.com/mpv-android/mpv-android',
   '/storage/v1/object/public/app-images/seed/is.xyz.mpv.png', '/storage/v1/object/public/app-images/seed/banners/is.xyz.mpv.png'),

  ('5eed0001-0000-4000-8000-000000000011', 'com.github.damontecres.wholphin', 'e54fda99b452214b3522deb5de14e2dddc06da8de5db1fa7591dce2d80af96a8', 'Wholphin',
   'An alternative Jellyfin client designed for Android TV, with a fresh interface for browsing and playing your own Jellyfin server.',
   '{media,video}', 'damontecres', 'live', 'github', 'https://github.com/damontecres/Wholphin',
   '/storage/v1/object/public/app-images/seed/com.github.damontecres.wholphin.webp', '/storage/v1/object/public/app-images/seed/banners/com.github.damontecres.wholphin.png'),

  ('5eed0001-0000-4000-8000-000000000012', 'com.retroarch.ra32', 'd7a5eab30902c9b2775af6fb4eac2d294a64634fb47dd1382bc3ac5bf669982e', 'RetroArch',
   'Front end for dozens of emulators and game engines in one app, with controller support and shaders. Bring your own legally obtained games; none are included.',
   '{games,emulator,retro}', 'Libretro', 'live', 'apk_url', 'https://www.retroarch.com/?page=platforms',
   '/storage/v1/object/public/app-images/seed/com.retroarch.ra32.png', '/storage/v1/object/public/app-images/seed/banners/com.retroarch.ra32.png'),

  ('5eed0001-0000-4000-8000-000000000013', 'org.ppsspp.ppsspp', 'c5342629df16762391907b3297aad122b4c1a8a9e608dfb94217a08e3bbf13a2', 'PPSSPP',
   'Open-source PSP emulator with HD upscaling and controller support. Bring your own legally obtained games; none are included.',
   '{games,emulator}', 'Henrik Rydgård', 'live', 'apk_url', 'https://www.ppsspp.org/download/',
   '/storage/v1/object/public/app-images/seed/org.ppsspp.ppsspp.png', '/storage/v1/object/public/app-images/seed/banners/org.ppsspp.ppsspp.png'),

  ('5eed0001-0000-4000-8000-000000000014', 'org.dolphinemu.dolphinemu', '8e7556d64ce8f7f15e36c4b3380aab0e326431146f9b26d2adee35326951fcab', 'Dolphin Emulator',
   'Open-source GameCube and Wii emulator with HD rendering and controller support. Best on powerful TV boxes. Bring your own legally obtained games.',
   '{games,emulator}', 'Dolphin Emulator Project', 'live', 'apk_url', 'https://dolphin-emu.org/download/',
   '/storage/v1/object/public/app-images/seed/org.dolphinemu.dolphinemu.png', '/storage/v1/object/public/app-images/seed/banners/org.dolphinemu.dolphinemu.png'),

  ('5eed0001-0000-4000-8000-000000000015', 'org.scummvm.scummvm', 'c59c0677e9835b720812c08ccec8d4c65c4b4718ffc9109a8d9d058d7223f995', 'ScummVM',
   'Play classic point-and-click adventure games on your TV. Several full games are free to download from scummvm.org; others need your own copy.',
   '{games,retro}', 'ScummVM Team', 'live', 'apk_url', 'https://www.scummvm.org/downloads/',
   '/storage/v1/object/public/app-images/seed/org.scummvm.scummvm.png', '/storage/v1/object/public/app-images/seed/banners/org.scummvm.scummvm.png'),

  ('5eed0001-0000-4000-8000-000000000016', 'ch.protonvpn.android', 'dcc9439ec1a6c6a8d0203f3423ee42bcc8b970628e53cb73a0393f398dd5b853', 'Proton VPN',
   'Open-source VPN from the makers of Proton Mail, with a TV interface and a free plan with no data limit.',
   '{vpn,network}', 'Proton AG', 'live', 'github', 'https://github.com/ProtonVPN/android-app',
   '/storage/v1/object/public/app-images/seed/ch.protonvpn.android.png', '/storage/v1/object/public/app-images/seed/banners/ch.protonvpn.android.webp'),

  ('5eed0001-0000-4000-8000-000000000017', 'org.liskovsoft.androidtv.rukeyboard', '955ef7b51f8fb9e4036678471a9edea0bbb3bb9b02753f796d9d6bf19dc2002d', 'LeanKeyboard',
   'On-screen keyboard made for TV remotes, with many languages. Useful on TVs whose built-in keyboard is missing or awkward.',
   '{keyboard,tools}', 'Yuriy Liskov', 'live', 'github', 'https://github.com/yuliskov/LeanKeyboard',
   '/storage/v1/object/public/app-images/seed/org.liskovsoft.androidtv.rukeyboard.png', '/storage/v1/object/public/app-images/seed/banners/org.liskovsoft.androidtv.rukeyboard.png'),

  ('5eed0001-0000-4000-8000-000000000018', 'com.neilturner.aerialviews', '383b3b2df6d2b17cec60542c576408b0deae502f37749eb5ac7fef2f206fa51b', 'Aerial Views',
   'Screensaver that plays 4K aerial and drone footage, with the time and other info on top. Can also show your own videos and photos.',
   '{screensaver,tools}', 'Neil Turner', 'live', 'github', 'https://github.com/theothernt/AerialViews',
   '/storage/v1/object/public/app-images/seed/com.neilturner.aerialviews.webp', '/storage/v1/object/public/app-images/seed/banners/com.neilturner.aerialviews.png'),

  ('5eed0001-0000-4000-8000-000000000019', 'net.programmierecke.radiodroid2', '05750e085d8324b7a466d007408b0ed36cb6528a3cbe627d9bbced02a995a1d1', 'RadioDroid',
   'Listen to thousands of internet radio stations from around the world, from the open Radio Browser directory.',
   '{music,radio}', 'segler-alex', 'live', 'github', 'https://github.com/segler-alex/RadioDroid',
   '/storage/v1/object/public/app-images/seed/net.programmierecke.radiodroid2.png', '/storage/v1/object/public/app-images/seed/banners/net.programmierecke.radiodroid2.png'),

  ('5eed0001-0000-4000-8000-000000000020', 'me.efesser.flauncher', 'e017f5b75829ded190219825ab7c1b27d21c1f4ec8d7dbd10f5c790348528046', 'FLauncher',
   'Open-source, ad-free home screen for Android TV. Arrange your apps in categories and set your own wallpaper.',
   '{launcher}', 'Étienne Fesser', 'live', 'apk_url', 'https://gitlab.com/flauncher/flauncher',
   '/storage/v1/object/public/app-images/seed/me.efesser.flauncher.png', '/storage/v1/object/public/app-images/seed/banners/me.efesser.flauncher.jpg');

insert into public.apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url, cover_url)
select id, package_name, cert_sha256, name, description, tags, developer_name,
       status, source_type, source_url, icon_url, cover_url
from new_apps n
where not exists (select 1 from public.apps a where a.package_name = n.package_name);

insert into public.versions
  (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
   cert_sha256, apk_label, permissions, scan_status, status)
select v.app_id::uuid, v.version_code, v.version_name, v.min_sdk, v.apk_url, v.file_sha256,
       v.file_size, v.cert_sha256, v.apk_label, v.permissions::text[],
       v.scan_status::public.scan_status, v.status::public.listing_status
from (values
  ('5eed0001-0000-4000-8000-000000000006', 2470, '32.80', 17,
   'https://github.com/yuliskov/SmartTube/releases/download/32.80s/SmartTube_stable_32.80_universal.apk',
   'a91a1412dc43a2ae4fd2a1ab836fcbb9a0196cf45df17d3ee5d69ef491a4f28a', 35445185,
   '109735aa24fe85e2e1623ebb3b1ecc4bf4263f4c6374e4411d646bfa2eda482a', 'SmartTube',
   '{org.smarttube.stable.ACCESS_VIDEO_DATA,android.permission.INTERNET,android.permission.CHANGE_WIFI_MULTICAST_STATE,android.permission.RECORD_AUDIO,android.permission.POST_NOTIFICATIONS,android.permission.FOREGROUND_SERVICE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.QUICKBOOT_POWERON,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.SYSTEM_ALERT_WINDOW,android.permission.ACTION_MANAGE_OVERLAY_PERMISSION,android.permission.REQUEST_DELETE_PACKAGES,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,com.android.providers.tv.permission.READ_EPG_DATA,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.ACCESS_NETWORK_STATE,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.BLUETOOTH,android.permission.WAKE_LOCK,org.smarttube.stable.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000007', 2103000, '21.3', 21,
   'https://mirrors.kodi.tv/releases/android/arm/kodi-21.3-Omega-armeabi-v7a.apk',
   '12d75e895649f68f217e42c2d881a94fd3177d7b9a7937825852aed545520cc8', 67832726,
   'f517b44b5db5e62a6c1ec55ba47526db7de0d61f6ba26a7987520e293499b8d5', 'Kodi',
   '{android.permission.WRITE_EXTERNAL_STORAGE,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.INTERNET,android.permission.BLUETOOTH,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.ACCESS_NETWORK_STATE,android.permission.RECORD_AUDIO,com.android.providers.tv.permission.WRITE_EPG_DATA,com.android.providers.tv.permission.READ_EPG_DATA,android.permission.READ_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000008', 13070105, '3.7.1', 17,
   'https://get.videolan.org/vlc-android/3.7.1/VLC-Android-3.7.1-armeabi-v7a.apk',
   'a6a7f940e4bd190c9a70f3f0dc97c1c402c10200af20edac7a1d452b24abd8a0', 47073346,
   'c8768d2cea0c4b622e419b4b4715981946821e4ebc035fb41776cad395a7f68e', 'VLC',
   '{org.videolan.vlc.permission.READ_EXTENSION_DATA,org.videolan.vlc.permission.BIND_DATA_CONSUMER,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.BLUETOOTH_CONNECT,android.permission.READ_LOGS,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.VIBRATE,android.permission.WRITE_SETTINGS,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.INTERNET,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.RECORD_AUDIO,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.CHANGE_NETWORK_STATE,android.permission.READ_MEDIA_AUDIO,android.permission.READ_MEDIA_VIDEO,android.permission.READ_MEDIA_IMAGES,android.permission.ACCESS_NETWORK_STATE,android.permission.WAKE_LOCK,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.BLUETOOTH,android.permission.SYSTEM_ALERT_WINDOW,com.android.providers.tv.permission.READ_EPG_DATA,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.POST_NOTIFICATIONS,org.videolan.vlc.MEDIA,org.videolan.vlc.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000009', 220, '0.220', 24,
   'https://github.com/moneytoo/Player/releases/download/v0.220/Just.Player.v0.220.apk',
   'fbcfa69f7e9887cb17f3e372f16f60be228003167901b2c2ad22c32ead416430', 45141534,
   '3cb97dba57d3d0bc190bae5f1f3a841643bcd9399bc31028ce25775d93d0109d', 'Just Player',
   '{android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_MEDIA_VIDEO,android.permission.WRITE_SETTINGS,android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.WAKE_LOCK,com.brouken.player.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000010', 8048, '2026-09-17-release', 23,
   'https://github.com/mpv-android/mpv-android/releases/download/2026-09-17/app-default-universal-release.apk',
   'c3b505e45b919b767b9867e7f0d16fd823d77bc7c9a6e6b181b80ea60c018a70', 135357179,
   'fae7f9d02385cc24d96e88436603e23ea6aec7649ad1250abbb4837daab82fff', 'mpv',
   '{android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_EXTERNAL_STORAGE,android.permission.READ_MEDIA_AUDIO,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_VIDEO,android.permission.INTERNET,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,is.xyz.mpv.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000011', 63, '1.1.2-0-gc530f5c5', 23,
   'https://github.com/damontecres/Wholphin/releases/download/v1.1.2/Wholphin.apk',
   'a7fb8dc413da13ea2feefabdfd50bb11d976338e498ecbb755cdd2687e304869', 126686800,
   'e54fda99b452214b3522deb5de14e2dddc06da8de5db1fa7591dce2d80af96a8', 'Wholphin',
   '{android.permission.INTERNET,android.permission.ACCESS_LOCAL_NETWORK,android.permission.RECORD_AUDIO,android.permission.POST_NOTIFICATIONS,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_EXTERNAL_STORAGE,com.android.providers.tv.permission.WRITE_EPG_DATA,com.amazon.permission.media.session.voicecommandcontrol,android.permission.ACCESS_NETWORK_STATE,android.permission.WAKE_LOCK,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.FOREGROUND_SERVICE,com.android.providers.tv.permission.READ_EPG_DATA,com.github.damontecres.wholphin.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000012', 1763607285, '1.22.2_GIT', 16,
   'https://buildbot.libretro.com/stable/1.22.2/android/RetroArch_ra32.apk',
   '9e964f53089a302401a6d5b1451d7ce5539f39b85eb0a305d8d77e6edcbf803f', 183797621,
   'd7a5eab30902c9b2775af6fb4eac2d294a64634fb47dd1382bc3ac5bf669982e', 'RetroArch (32-bit)',
   '{android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_EXTERNAL_STORAGE,android.permission.INTERNET,android.permission.VIBRATE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000013', 200000000, 'v2.0', 21,
   'https://www.ppsspp.org/files/2_0/ppsspp.apk',
   'a7595823673b1808c497876a27f814ac9344f564f6bd33dfe9edc2280aa0dba8', 47073352,
   'c5342629df16762391907b3297aad122b4c1a8a9e608dfb94217a08e3bbf13a2', 'PPSSPP',
   '{android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_EXTERNAL_STORAGE,android.permission.ACCESS_NETWORK_STATE,android.permission.INTERNET,archos.permission.FULLSCREEN.FULL,android.permission.ACCESS_LOCAL_NETWORK,org.ppsspp.ppsspp.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000014', 43134, '2609b', 24,
   'https://dl.dolphin-emu.org/releases/2609b/dolphin-2609b.apk',
   '9171e6d39a8d691e5a1fe1e518c56f909768fa837ee21437a06241f87f4b5130', 21998829,
   '8e7556d64ce8f7f15e36c4b3380aab0e326431146f9b26d2adee35326951fcab', 'Dolphin Emulator',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_EXTERNAL_STORAGE,android.permission.INTERNET,android.permission.ACCESS_LOCAL_NETWORK,com.android.providers.tv.permission.READ_EPG_DATA,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.VIBRATE,android.permission.RECORD_AUDIO,org.dolphinemu.dolphinemu.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000015', 26041001, '2026.4.1', 16,
   'https://downloads.scummvm.org/frs/scummvm/2026.4.0/scummvm-2026.4.1-android-armeabi-v7a.apk',
   '2499e94469422782f193c5c294159309e1e75bf4183c80cc4bdc177ccf4ec710', 128590213,
   'c59c0677e9835b720812c08ccec8d4c65c4b4718ffc9109a8d9d058d7223f995', 'ScummVM',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.INTERNET,android.permission.ACCESS_LOCAL_NETWORK,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000016', 605220300, '5.22.3.0', 26,
   'https://github.com/ProtonVPN/android-app/releases/download/5.22.3.0/ProtonVPN-5.22.3.0.605220300.-production-vanilla-direct-release.apk',
   '5b33cf9b0a68769980f65527d4bdbeb5edb2d6c74511ddf81411ef327dbcb46c', 59701792,
   'dcc9439ec1a6c6a8d0203f3423ee42bcc8b970628e53cb73a0393f398dd5b853', 'Proton VPN',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.FOREGROUND_SERVICE,android.permission.QUERY_ALL_PACKAGES,android.permission.WAKE_LOCK,android.permission.POST_NOTIFICATIONS,android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED,android.permission.USE_BIOMETRIC,android.permission.USE_FINGERPRINT,ch.protonvpn.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.CAMERA}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000017', 201, '6.1.31', 14,
   'https://github.com/yuliskov/LeanKeyboard/releases/download/6.1.31/LeanKeyboard_v6.1.31_playstore_r.apk',
   '5a90529fcae55c664128fb36e752f90e84d158266eced85084594c1d336a1468', 2753808,
   '955ef7b51f8fb9e4036678471a9edea0bbb3bb9b02753f796d9d6bf19dc2002d', 'LeanKeyboard',
   '{android.permission.RECEIVE_BOOT_COMPLETED,android.permission.KILL_BACKGROUND_PROCESSES,com.amazon.tv.ime.permission.KEYBOARD_STATE,android.permission.RECORD_AUDIO,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000018', 156, '1.9.0', 24,
   'https://github.com/theothernt/AerialViews/releases/download/1.9.0/aerial-views-1.9.0.apk',
   'c512ccef9d8ea32c7b03286e6b6d3bed393a0b02dadb3b5db23d79e4beee3d0d', 9929429,
   '383b3b2df6d2b17cec60542c576408b0deae502f37749eb5ac7fef2f206fa51b', 'Aerial Views',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.CHANGE_WIFI_MULTICAST_STATE,android.permission.READ_MEDIA_VIDEO,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_AUDIO,android.permission.READ_EXTERNAL_STORAGE,android.permission.ACCESS_MEDIA_LOCATION,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.ACCESS_LOCAL_NETWORK,android.permission.ACTION_MANAGE_OVERLAY_PERMISSION,android.permission.SYSTEM_ALERT_WINDOW,android.permission.WAKE_LOCK,com.google.android.gms.permission.AD_ID,android.permission.ACCESS_ADSERVICES_ATTRIBUTION,android.permission.ACCESS_ADSERVICES_AD_ID,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE,com.neilturner.aerialviews.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000019', 96, '0.86', 16,
   'https://github.com/segler-alex/RadioDroid/releases/download/0.86/RadioDroid-free-release-0.86-bafa5f3.apk',
   '7e1cbeaca09fcc1500a9aeaa29ee5f5fc09a9ef2af208abb384378e69903050e', 10399084,
   '05750e085d8324b7a466d007408b0ed36cb6528a3cbe627d9bbced02a995a1d1', 'RadioDroid',
   '{android.permission.INTERNET,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.WAKE_LOCK,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.SCHEDULE_EXACT_ALARM,android.permission.USE_EXACT_ALARM,android.permission.FOREGROUND_SERVICE,android.permission.BLUETOOTH,android.permission.POST_NOTIFICATIONS,com.android.providers.tv.permission.WRITE_EPG_DATA,com.android.providers.tv.permission.READ_EPG_DATA,android.permission.READ_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000020', 366, '0.18.0', 21,
   'https://gitlab.com/api/v4/projects/26632151/packages/generic/flauncher/0.18.0/flauncher-0.18.0.apk',
   '376fc528c880cdf7c7c04b2d3708c69f911144498218babb6300808b772af32e', 26729298,
   'e017f5b75829ded190219825ab7c1b27d21c1f4ec8d7dbd10f5c790348528046', 'FLauncher',
   '{android.permission.REQUEST_DELETE_PACKAGES,android.permission.ACCESS_NETWORK_STATE,android.permission.INTERNET,android.permission.WAKE_LOCK,com.google.android.gms.permission.AD_ID,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE}',
   'unknown', 'live')
) as v (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
        cert_sha256, apk_label, permissions, scan_status, status)
where exists (select 1 from public.apps a where a.id = v.app_id::uuid);

-- Short codes from the same allocator the ingest pipeline uses.
select public.allocate_short_code('app', id)
from public.apps
where id::text like '5eed0001-%' and short_code is null
order by id;
