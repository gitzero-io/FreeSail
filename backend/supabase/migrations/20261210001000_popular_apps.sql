-- 16 more popular Android TV apps as UNCLAIMED listings (owner_id NULL), added
-- the same way as 20261209004000_more_catalog_apps.sql.
--
-- Every value was read on 2026-12-10 by the FreeSail worker (/inspect: aapt2 +
-- apksigner) from the exact official APK at apk_url. All 16 have one signer and
-- a leanback (TV) launcher entry. Icons and banners come from those APKs
-- (Projectivy's vector icon is rendered to PNG) and live in
-- supabase/seed-images/seed/ (uploaded with `supabase seed buckets`).
-- scan_status is 'unknown': no malware scan has been run on these files yet.
--
-- Apps whose package is already listed are skipped.

create temporary table new_apps (like public.apps including defaults) on commit drop;
insert into new_apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url, cover_url)
values
  ('5eed0001-0000-4000-8000-000000000021', 'com.spocky.projengmenu', 'f6697bf4082ee97511e4de07863193884a015b7ab5860430321bda1042b0aadd', 'Projectivy Launcher',
   'Customizable, ad-free home screen for Android TV and projectors, with wallpapers, app categories, input shortcuts and parental controls.',
   '{launcher}', 'Spocky', 'live', 'github', 'https://github.com/spocky/miproja1',
   '/storage/v1/object/public/app-images/seed/com.spocky.projengmenu.png', '/storage/v1/object/public/app-images/seed/banners/com.spocky.projengmenu.webp'),

  ('5eed0001-0000-4000-8000-000000000022', 'com.leanbitlab.ltvL', 'df819e5940a514f3d2d5d19d852c18e4cbe2d1d636cb92011b8c101dac72aa9a', 'LTvLauncher',
   'Minimal open-source home screen for Android TV, based on FLauncher, with a Wi-Fi data usage widget and an OLED-friendly screensaver.',
   '{launcher}', 'LeanBitLab', 'live', 'github', 'https://github.com/leanbitlab-org/LtvLauncher',
   '/storage/v1/object/public/app-images/seed/com.leanbitlab.ltvL.png', '/storage/v1/object/public/app-images/seed/banners/com.leanbitlab.ltvL.png'),

  ('5eed0001-0000-4000-8000-000000000023', 'org.schabi.newpipe', 'cb84069bd68116bafae5ee4ee5b08a567aa6d898404e7cb12f9e756df5cf5cab', 'NewPipe',
   'Lightweight open-source player for YouTube, PeerTube, SoundCloud and Bandcamp that needs no account. Not affiliated with Google or YouTube.',
   '{video,music}', 'Team NewPipe', 'live', 'github', 'https://github.com/TeamNewPipe/NewPipe',
   '/storage/v1/object/public/app-images/seed/org.schabi.newpipe.png', '/storage/v1/object/public/app-images/seed/banners/org.schabi.newpipe.png'),

  ('5eed0001-0000-4000-8000-000000000024', 'com.fgl27.twitch', '838d9d90b5bcaa89c7376948b0d8da141c2d0cbba3b983b02a0c443dd63744d9', 'SmartTV Client for Twitch',
   'Watch Twitch streams, videos and clips with a remote-friendly interface, chat and picture-in-picture. Open source; not affiliated with Twitch.',
   '{video}', 'fgl27', 'live', 'github', 'https://github.com/fgl27/SmartTwitchTV',
   '/storage/v1/object/public/app-images/seed/com.fgl27.twitch.png', '/storage/v1/object/public/app-images/seed/banners/com.fgl27.twitch.png'),

  ('5eed0001-0000-4000-8000-000000000025', 'nl.jknaapen.fladder', '31a66181923631b8fec1103bc66c5d0718182623e3a18696ad5ce117d055c301', 'Fladder',
   'Alternative Jellyfin client with a modern interface for playing the movies, shows and music on your own Jellyfin server.',
   '{media,video}', 'DonutWare', 'live', 'github', 'https://github.com/DonutWare/Fladder',
   '/storage/v1/object/public/app-images/seed/nl.jknaapen.fladder.png', '/storage/v1/object/public/app-images/seed/banners/nl.jknaapen.fladder.png'),

  ('5eed0001-0000-4000-8000-000000000026', 'nl.giejay.android.tv.immich', '7a93fe91a13acf08b6a03ac30dba58eebf0b6d6641fabd945afb0e8554d39866', 'Immich TV',
   'See the photos and videos from your own Immich server on your TV, with slideshows and a screensaver. Made by the community.',
   '{media,screensaver}', 'giejay', 'live', 'github', 'https://github.com/giejay/Immich-Android-TV',
   '/storage/v1/object/public/app-images/seed/nl.giejay.android.tv.immich.png', '/storage/v1/object/public/app-images/seed/banners/nl.giejay.android.tv.immich.jpg'),

  ('5eed0001-0000-4000-8000-000000000027', 'com.limelight.noir', 'd06f9a5fadeddef3910b1506e7a24d1c628ce42e72ba3660340dbb9f5dea81d6', 'Artemis',
   'A Moonlight fork that streams games from your own PC, with extra display and controller options. Works with Sunshine and Apollo.',
   '{games,remote-play}', 'ClassicOldSong', 'live', 'github', 'https://github.com/ClassicOldSong/moonlight-android',
   '/storage/v1/object/public/app-images/seed/com.limelight.noir.png', '/storage/v1/object/public/app-images/seed/banners/com.limelight.noir.png'),

  ('5eed0001-0000-4000-8000-000000000028', 'org.supertuxkart.stk', '326b6dc20bfee3eda6bf25624e164a2a266e3f7a094d6fded99dda29da92f8bb', 'SuperTuxKart',
   'Free, open-source kart racing with Tux and friends. Play solo, split-screen with friends, or online. Works with game controllers.',
   '{games}', 'SuperTuxKart Team', 'live', 'github', 'https://github.com/supertuxkart/stk-code',
   '/storage/v1/object/public/app-images/seed/org.supertuxkart.stk.png', '/storage/v1/object/public/app-images/seed/banners/org.supertuxkart.stk.png'),

  ('5eed0001-0000-4000-8000-000000000029', 'com.unciv.app', '7d6e6bea768161c3d8da8b3fb00def5377effe65dc7268482f8f779bb4fc6e2e', 'Unciv',
   'Open-source remake of Civilization V: build an empire from the ancient era to the space age. No ads or in-app purchases.',
   '{games,strategy}', 'Yair Morgenstern', 'live', 'github', 'https://github.com/yairm210/Unciv',
   '/storage/v1/object/public/app-images/seed/com.unciv.app.png', '/storage/v1/object/public/app-images/seed/banners/com.unciv.app.png'),

  ('5eed0001-0000-4000-8000-000000000030', 'com.agateau.tinywheels.android', '8a8ff484fdd780b3fbdb14183a5373dbe11b026edd3e6fec297e5f10aa3f32f1', 'Pixel Wheels',
   'Retro top-down racing game. Pick up bonuses, dodge mines and race through several tracks, alone or against a friend.',
   '{games,retro}', 'Aurélien Gâteau', 'live', 'github', 'https://github.com/agateau/pixelwheels',
   '/storage/v1/object/public/app-images/seed/com.agateau.tinywheels.android.png', '/storage/v1/object/public/app-images/seed/banners/com.agateau.tinywheels.android.png'),

  ('5eed0001-0000-4000-8000-000000000031', 'com.wireguard.android', '84a13fa2c4e0064b0c11654b8a86574b7a9b9352a3834cee32455b061c3d4127', 'WireGuard',
   'Official app for the fast, modern WireGuard VPN protocol. Connect to your own server or a provider that supports it.',
   '{vpn,network}', 'WireGuard', 'live', 'apk_url', 'https://www.wireguard.com/install/',
   '/storage/v1/object/public/app-images/seed/com.wireguard.android.png', '/storage/v1/object/public/app-images/seed/banners/com.wireguard.android.png'),

  ('5eed0001-0000-4000-8000-000000000032', 'de.blinkt.openvpn', 'b26483ea68fb0ab6cd51420c7e5e84bb28b980d87036222f6927b361c7cba902', 'OpenVPN for Android',
   'Open-source OpenVPN client by Arne Schwabe. Import a profile to reach your own server or VPN provider.',
   '{vpn,network}', 'Arne Schwabe', 'live', 'github', 'https://github.com/schwabe/ics-openvpn',
   '/storage/v1/object/public/app-images/seed/de.blinkt.openvpn.png', '/storage/v1/object/public/app-images/seed/banners/de.blinkt.openvpn.png'),

  ('5eed0001-0000-4000-8000-000000000033', 'com.adguard.android', 'bdcc3c69c26d4627773ae6d7e7e5b2c89e94ed8dc02261525ff80ac4c9412db7', 'AdGuard for Android TV',
   'Blocks ads and trackers in apps across your TV, with DNS filtering. Some features need a paid licence.',
   '{tools,network,ad-free}', 'AdGuard', 'live', 'github', 'https://github.com/AdguardTeam/AdGuardForAndroid',
   '/storage/v1/object/public/app-images/seed/com.adguard.android.png', null),

  ('5eed0001-0000-4000-8000-000000000034', 'org.localsend.localsend_app', '3220c353a73cfbd0c2f3052471c445324cf452bcba26de1c473a52fe5c44e1d6', 'LocalSend',
   'Send files between your TV, phone and computer over your home network. No account or internet connection needed. Open source.',
   '{files,tools}', 'LocalSend', 'live', 'github', 'https://github.com/localsend/localsend',
   '/storage/v1/object/public/app-images/seed/org.localsend.localsend_app.png', '/storage/v1/object/public/app-images/seed/banners/org.localsend.localsend_app.png'),

  ('5eed0001-0000-4000-8000-000000000035', 'io.homeassistant.companion.android', '11194ba809b42ddf0e1a7dec6842a59c7ff1119c5482e95febffd5c6014daa5a', 'Home Assistant',
   'Official companion app for Home Assistant. Control your lights, climate, cameras and other smart home devices from your TV.',
   '{smart-home,tools}', 'Home Assistant', 'live', 'github', 'https://github.com/home-assistant/android',
   '/storage/v1/object/public/app-images/seed/io.homeassistant.companion.android.png', '/storage/v1/object/public/app-images/seed/banners/io.homeassistant.companion.android.png'),

  ('5eed0001-0000-4000-8000-000000000036', 'org.fdroid.fdroid', '43238d512c1e5eb2d6569f4a3afbf5523418b82e0a3ed1552770abb9a9c9ccab', 'F-Droid',
   'The long-running catalog of free and open-source Android apps. Browse, install and update apps without an account.',
   '{tools}', 'F-Droid', 'live', 'apk_url', 'https://f-droid.org/',
   '/storage/v1/object/public/app-images/seed/org.fdroid.fdroid.png', '/storage/v1/object/public/app-images/seed/banners/org.fdroid.fdroid.png');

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
  ('5eed0001-0000-4000-8000-000000000021', 101, '4.74', 23,
   'https://github.com/spocky/miproja1/releases/download/4.74/ProjectivyLauncher-4.74-c101-xda-release.apk',
   '754b13d8ed9cf12d1b42c99c0e79c41a61e4516ec36d0710ce3d8f6283e509fc', 11488308,
   'f6697bf4082ee97511e4de07863193884a015b7ab5860430321bda1042b0aadd', 'Projectivy Launcher',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.INTERNET,android.permission.READ_EXTERNAL_STORAGE,android.permission.READ_MEDIA_VISUAL_USER_SELECTED,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_VIDEO,com.android.launcher.permission.INSTALL_SHORTCUT,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.REQUEST_DELETE_PACKAGES,android.permission.READ_TV_LISTINGS,com.android.providers.tv.permission.WRITE_EPG_DATA,com.android.providers.tv.permission.READ_EPG_DATA,com.android.vending.BILLING,android.permission.WAKE_LOCK,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE,com.google.android.gms.permission.AD_ID,android.permission.ACCESS_ADSERVICES_ATTRIBUTION,android.permission.ACCESS_ADSERVICES_AD_ID,android.permission.FOREGROUND_SERVICE,com.spocky.projengmenu.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000022', 8119, '2026.12.06', 21,
   'https://github.com/leanbitlab-org/LtvLauncher/releases/download/v2026.12.06/LTvLauncher-universal-release.apk',
   'f2f3be4aa967f3889f8f85ee42d6abcb6ca23cf5b5d4abbc23c04d57b63c1dc1', 18646705,
   'df819e5940a514f3d2d5d19d852c18e4cbe2d1d636cb92011b8c101dac72aa9a', 'LTvLauncher',
   '{android.permission.PACKAGE_USAGE_STATS,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.READ_TV_LISTINGS,com.android.providers.tv.permission.READ_EPG_DATA,com.android.providers.tv.permission.READ_WRITE_WATCH_NEXT_PROGRAMS,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.CHANGE_WIFI_STATE,android.permission.REQUEST_DELETE_PACKAGES,android.permission.WRITE_SETTINGS,android.permission.SYSTEM_ALERT_WINDOW,org.breezyweather.READ_PROVIDER,com.leanbitlab.ltvL.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000023', 1017, '0.29.3', 23,
   'https://github.com/TeamNewPipe/NewPipe/releases/download/v0.29.3/NewPipe_v0.29.3.apk',
   '0ab2b9b5103bd3173cb4540f9a2fe660d93a44ac17254e7d13b26d1d8f012192', 16980865,
   'cb84069bd68116bafae5ee4ee5b08a567aa6d898404e7cb12f9e756df5cf5cab', 'NewPipe',
   '{android.permission.INTERNET,android.permission.WAKE_LOCK,android.permission.ACCESS_NETWORK_STATE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.SYSTEM_ALERT_WINDOW,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.POST_NOTIFICATIONS,android.permission.RECEIVE_BOOT_COMPLETED,org.schabi.newpipe.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000024', 379, '3.0.379', 21,
   'https://github.com/fgl27/SmartTwitchTV/releases/download/379/SmartTV_twitch_3_0_379.apk',
   '60c405bbec86501497360767f9e843e7e0fe788e030244d5ec4d63eebf973d99', 4164015,
   '838d9d90b5bcaa89c7376948b0d8da141c2d0cbba3b983b02a0c443dd63744d9', 'SmartTV Client for Twitch',
   '{android.permission.FOREGROUND_SERVICE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.INTERNET,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.ACCESS_NETWORK_STATE,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,android.permission.POST_NOTIFICATIONS,android.permission.REQUEST_INSTALL_PACKAGES,com.android.providers.tv.permission.READ_EPG_DATA,android.permission.WAKE_LOCK,com.google.android.gms.permission.AD_ID,android.permission.ACCESS_ADSERVICES_ATTRIBUTION,android.permission.ACCESS_ADSERVICES_AD_ID,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE,com.fgl27.twitch.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000025', 1884, '0.12.1', 24,
   'https://github.com/DonutWare/Fladder/releases/download/v0.12.1/Fladder-Android-0.12.1-armeabi-v7a.apk',
   '33868ce145e2305d69d3c8b4552a457f7f827a0803e8ef0033c0e42c6bd9dcd0', 79842071,
   '31a66181923631b8fec1103bc66c5d0718182623e3a18696ad5ce117d055c301', 'Fladder',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_LOCAL_NETWORK,android.permission.USE_BIOMETRIC,android.permission.WAKE_LOCK,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.POST_NOTIFICATIONS,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.USE_FINGERPRINT,android.permission.VIBRATE,android.permission.FOREGROUND_SERVICE_SHORT_SERVICE,android.permission.RECEIVE_BOOT_COMPLETED,nl.jknaapen.fladder.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000026', 154, '8.0.0', 24,
   'https://github.com/giejay/Immich-Android-TV/releases/download/8.0.0/ImmichTV-8.0.0.apk',
   'c0b7ce30942c23f0309e4777567e500a5b14558b5b4ba12bdec94b3c02f6f9d1', 52658524,
   '7a93fe91a13acf08b6a03ac30dba58eebf0b6d6641fabd945afb0e8554d39866', 'Immich TV',
   '{android.permission.INTERNET,com.android.vending.BILLING,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.ACCESS_NETWORK_STATE,android.permission.WAKE_LOCK,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE,android.permission.ACCESS_ADSERVICES_ATTRIBUTION,android.permission.ACCESS_ADSERVICES_AD_ID,com.android.providers.tv.permission.READ_EPG_DATA,nl.giejay.android.tv.immich.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000027', 57, '20.2.6', 21,
   'https://github.com/ClassicOldSong/moonlight-android/releases/download/v20.2.6/artemis-nonRoot_game-release.apk',
   '6735b5fdd790410ea726754235f49757fa594ef01da1e5acadf72690c9423f6c', 12082799,
   'd06f9a5fadeddef3910b1506e7a24d1c628ce42e72ba3660340dbb9f5dea81d6', 'Artemis',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.POST_NOTIFICATIONS,android.permission.REORDER_TASKS,android.permission.VIBRATE,android.permission.WAKE_LOCK,android.permission.ACCESS_WIFI_STATE,com.android.providers.tv.permission.READ_EPG_DATA,com.android.providers.tv.permission.WRITE_EPG_DATA,android.permission.CHANGE_WIFI_MULTICAST_STATE,com.limelight.noir.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000028', 328, '1.5', 21,
   'https://github.com/supertuxkart/stk-code/releases/download/1.5/SuperTuxKart-1.5.apk',
   'e1f2f49152abfb8f3ed0ced47981e84096758bff9758563aa3b917111a2a3cbd', 183727403,
   '326b6dc20bfee3eda6bf25624e164a2a266e3f7a094d6fded99dda29da92f8bb', 'SuperTuxKart',
   '{android.permission.READ_EXTERNAL_STORAGE,android.permission.INTERNET,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.BLUETOOTH,android.permission.VIBRATE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000029', 1291, '5.0.6', 21,
   'https://github.com/yairm210/Unciv/releases/download/5.0.6/Unciv-signed.apk',
   '69d88b09cb8a13bb182697d2e11b452a7536c62076c70de462409d1ae5cf0659', 27662625,
   '7d6e6bea768161c3d8da8b3fb00def5377effe65dc7268482f8f779bb4fc6e2e', 'Unciv',
   '{android.permission.INTERNET,android.permission.POST_NOTIFICATIONS,android.permission.WAKE_LOCK,android.permission.ACCESS_NETWORK_STATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.FOREGROUND_SERVICE,com.unciv.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000030', 33, '1.0.1', 19,
   'https://github.com/agateau/pixelwheels/releases/download/1.0.1/pixelwheels-itchio-1.0.1.apk',
   '78fe17b60412358cb3b0b9e0052df3c9a8e2b42359bdca6d56a05982eb5a9a12', 29444553,
   '8a8ff484fdd780b3fbdb14183a5373dbe11b026edd3e6fec297e5f10aa3f32f1', 'Pixel Wheels',
   '{android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_PHONE_STATE,android.permission.READ_EXTERNAL_STORAGE,com.agateau.tinywheels.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000031', 519, '1.0.20260315', 24,
   'https://download.wireguard.com/android-client/com.wireguard.android-1.0.20260315.apk',
   'f92971bc804f4c448e8845ae97e426095eab06ec09a2473a3fa2cfe7288e3298', 16943472,
   '84a13fa2c4e0064b0c11654b8a86574b7a9b9352a3834cee32455b061c3d4127', 'WireGuard',
   '{android.permission.CAMERA,android.permission.INTERNET,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.SYSTEM_ALERT_WINDOW,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.USE_BIOMETRIC,android.permission.USE_FINGERPRINT,com.wireguard.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000032', 225, '0.7.69', 23,
   'https://github.com/schwabe/ics-openvpn/releases/download/v0.7.69/ics-openvpn-0.7.69.apk',
   '883b90c4640c94ed3fc1fb6e078341d85276fb66cecb277cb8cd4c3ba4426efb', 39458029,
   'b26483ea68fb0ab6cd51420c7e5e84bb28b980d87036222f6927b361c7cba902', 'OpenVPN for Android',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.READ_EXTERNAL_STORAGE,android.permission.FOREGROUND_SERVICE,android.permission.POST_NOTIFICATIONS,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.ACCESS_LOCAL_NETWORK,android.permission.QUERY_ALL_PACKAGES,de.blinkt.openvpn.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000033', 42422002, '4.16.2', 28,
   'https://github.com/AdguardTeam/AdguardForAndroid/releases/download/v4.16.2/adguard-tv-4.16.2.apk',
   '46ee5f0d6cae5a5b24721d1c576a4131755ac89a5a84fab4a461751e958b68d5', 78917703,
   'bdcc3c69c26d4627773ae6d7e7e5b2c89e94ed8dc02261525ff80ac4c9412db7', 'AdGuard',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.INTERACT_ACROSS_USERS,android.permission.PACKAGE_USAGE_STATS,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.INTERNET,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_SHORT_SERVICE,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.permission.QUERY_ALL_PACKAGES,android.permission.SCHEDULE_EXACT_ALARM,android.permission.POST_NOTIFICATIONS,android.permission.WAKE_LOCK,com.adguard.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000034', 652, '1.19.0', 24,
   'https://github.com/localsend/localsend/releases/download/v1.19.0/LocalSend-1.19.0-android-arm32v7.apk',
   '75a5184bfc41be92b16a8506721761e8437634fe71df92c5fa0f3f4d8320cfb0', 39516499,
   '3220c353a73cfbd0c2f3052471c445324cf452bcba26de1c473a52fe5c44e1d6', 'LocalSend',
   '{android.permission.INTERNET,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_VIDEO,android.permission.ACCESS_MEDIA_LOCATION,android.permission.QUERY_ALL_PACKAGES,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.BIND_QUICK_SETTINGS_TILE,android.permission.ACCESS_LOCAL_NETWORK,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE,android.permission.WAKE_LOCK,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.POST_NOTIFICATIONS,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,org.localsend.localsend_app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000035', 25506, '2026.11.1-full', 23,
   'https://github.com/home-assistant/android/releases/download/2026.11.1/app-full-release.apk',
   '9c11abaf9e1b832894c49d806f66769ed76f99bac26cd1da029e2a9df227e41f', 43986826,
   '11194ba809b42ddf0e1a7dec6842a59c7ff1119c5482e95febffd5c6014daa5a', 'Home Assistant',
   '{com.google.android.gms.permission.CAR_FUEL,com.google.android.gms.permission.CAR_MILEAGE,com.google.android.gms.permission.CAR_SPEED,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.ACCESS_LOCAL_NETWORK,android.permission.CHANGE_WIFI_MULTICAST_STATE,android.permission.BLUETOOTH,android.permission.BLUETOOTH_ADMIN,android.permission.BLUETOOTH_ADVERTISE,android.permission.BLUETOOTH_CONNECT,android.permission.BLUETOOTH_SCAN,android.permission.INTERNET,android.permission.VIBRATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.ACCESS_FINE_LOCATION,android.permission.ACCESS_COARSE_LOCATION,android.permission.ACCESS_BACKGROUND_LOCATION,android.permission.CAMERA,android.permission.CALL_PHONE,android.permission.RECORD_AUDIO,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.permission.NFC,android.permission.ACTIVITY_RECOGNITION,com.google.android.gms.permission.ACTIVITY_RECOGNITION,android.permission.ACCESS_NOTIFICATION_POLICY,android.permission.QUERY_ALL_PACKAGES,com.android.alarm.permission.SET_ALARM,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_LOCATION,android.permission.FOREGROUND_SERVICE_MICROPHONE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING,android.permission.SYSTEM_ALERT_WINDOW,android.permission.MANAGE_ASSISTANT_AUDIO,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.WAKE_LOCK,android.permission.SCHEDULE_EXACT_ALARM,android.permission.PACKAGE_USAGE_STATS,android.permission.POST_NOTIFICATIONS,android.permission.POST_PROMOTED_NOTIFICATIONS,android.permission.WRITE_SETTINGS,android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND,android.permission.health.READ_ACTIVE_CALORIES_BURNED,android.permission.health.READ_BASAL_BODY_TEMPERATURE,android.permission.health.READ_BASAL_METABOLIC_RATE,android.permission.health.READ_BLOOD_GLUCOSE,android.permission.health.READ_BLOOD_PRESSURE,android.permission.health.READ_BODY_FAT,android.permission.health.READ_BODY_TEMPERATURE,android.permission.health.READ_BODY_WATER_MASS,android.permission.health.READ_BONE_MASS,android.permission.health.READ_DISTANCE,android.permission.health.READ_ELEVATION_GAINED,android.permission.health.READ_FLOORS_CLIMBED,android.permission.health.READ_HEART_RATE,android.permission.health.READ_HEART_RATE_VARIABILITY,android.permission.health.READ_HEIGHT,android.permission.health.READ_HYDRATION,android.permission.health.READ_LEAN_BODY_MASS,android.permission.health.READ_OXYGEN_SATURATION,android.permission.health.READ_RESPIRATORY_RATE,android.permission.health.READ_RESTING_HEART_RATE,android.permission.health.READ_SLEEP,android.permission.health.READ_STEPS,android.permission.health.READ_TOTAL_CALORIES_BURNED,android.permission.health.READ_VO2_MAX,android.permission.health.READ_WEIGHT,android.permission.READ_PHONE_STATE,android.permission.USE_BIOMETRIC,android.permission.USE_FINGERPRINT,com.google.android.c2dm.permission.RECEIVE,io.homeassistant.companion.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE}',
   'unknown', 'live'),

  ('5eed0001-0000-4000-8000-000000000036', 2000053, '2.0.3', 24,
   'https://f-droid.org/repo/org.fdroid.fdroid_2000053.apk',
   'dac55a0d17b1edf7e7286b48cfbd70c7c52fbb32a00af062c68830a437c47959', 12774751,
   '43238d512c1e5eb2d6569f4a3afbf5523418b82e0a3ed1552770abb9a9c9ccab', 'F-Droid',
   '{android.permission.ACCESS_WIFI_STATE,android.permission.CHANGE_WIFI_MULTICAST_STATE,android.permission.CHANGE_NETWORK_STATE,android.permission.CHANGE_WIFI_STATE,android.permission.BLUETOOTH,android.permission.BLUETOOTH_ADMIN,android.permission.BLUETOOTH_CONNECT,android.permission.BLUETOOTH_SCAN,android.permission.BLUETOOTH_ADVERTISE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.WRITE_SETTINGS,android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE,android.permission.WAKE_LOCK,android.permission.ACCESS_LOCAL_NETWORK,android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.POST_NOTIFICATIONS,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.REQUEST_DELETE_PACKAGES,android.permission.ENFORCE_UPDATE_OWNERSHIP,android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION,org.fdroid.fdroid.permission.UPDATE_REPOS,android.permission.QUERY_ALL_PACKAGES,org.fdroid.fdroid.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.CAMERA}',
   'unknown', 'live')
) as v (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
        cert_sha256, apk_label, permissions, scan_status, status)
where exists (select 1 from public.apps a where a.id = v.app_id::uuid);

-- Short codes from the same allocator the ingest pipeline uses.
select public.allocate_short_code('app', id)
from public.apps
where id::text like '5eed0001-%' and short_code is null
order by id;
