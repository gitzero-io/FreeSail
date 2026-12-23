-- 20 popular phone and tablet apps as UNCLAIMED listings (owner_id NULL), added
-- the same way as 20261212001000_more_tv_apps_drafts.sql. The first batch chosen
-- for phones: a TV launcher entry is NOT required (AnkiDroid and Termux have one).
-- The first tag of each, 'mobile', marks it.
--
-- Every value was read on 2026-12-23 with the FreeSail worker's inspect code
-- (aapt2 + apksigner) from the exact official APK at apk_url. All have one signer.
-- Icons come from those APKs or, for Bitwarden (rendered from its vector icon),
-- Brave and Proton Mail, from the app's own source code. No banners.
-- Firefox and Brave are arm64 only: Firefox's universal APK is over the 300 MB limit.
--
-- They start as hidden DRAFTS with scan_status 'pending' for the VirusTotal
-- scan job. A later migration publishes the ones that come back clean.
--
-- Apps whose package is already listed are skipped.

create temporary table new_apps (like public.apps including defaults) on commit drop;
insert into new_apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url)
values
  ('5eed0001-0000-4000-8000-000000000113', 'org.mozilla.firefox', 'a78b62a5165b4494b2fead9e76a280d22d937fee6251aece599446b2ea319b04', 'Firefox',
   'Web browser from Mozilla with tracking protection, add-ons such as ad blockers, and optional sync with Firefox on your computer. For 64-bit (arm64) devices.',
   '{mobile,browser}', 'Mozilla', 'draft', 'apk_url', 'https://www.mozilla.org/firefox/browsers/mobile/android/',
   '/storage/v1/object/public/app-images/seed/org.mozilla.firefox.webp'),

  ('5eed0001-0000-4000-8000-000000000114', 'com.brave.browser', '9c2db70513515fdbfbbc585b3edf3d7123d4dc67c94ffd306361c1d79bbf18ac', 'Brave',
   'Web browser that blocks ads and trackers by default, with optional sync between your devices. For 64-bit (arm64) devices.',
   '{mobile,browser}', 'Brave Software', 'draft', 'github', 'https://github.com/brave/brave-browser',
   '/storage/v1/object/public/app-images/seed/com.brave.browser.png'),

  ('5eed0001-0000-4000-8000-000000000115', 'com.x8bit.bitwarden', '24e06c04c208048f19f1c993b4dda4430ea8b06db8375ea0e37b834696b9ac3a', 'Bitwarden',
   'Password manager that stores and fills in your logins and passkeys, synced across your devices. Needs a Bitwarden account or your own server. Open source.',
   '{mobile,tools}', 'Bitwarden', 'draft', 'github', 'https://github.com/bitwarden/android',
   '/storage/v1/object/public/app-images/seed/com.x8bit.bitwarden.png'),

  ('5eed0001-0000-4000-8000-000000000116', 'ch.protonmail.android', 'dcc9439ec1a6c6a8d0203f3423ee42bcc8b970628e53cb73a0393f398dd5b853', 'Proton Mail',
   'End-to-end encrypted email from Proton. Needs a Proton account; free and paid plans are available. Open source.',
   '{mobile,tools}', 'Proton AG', 'draft', 'github', 'https://github.com/ProtonMail/android-mail',
   '/storage/v1/object/public/app-images/seed/ch.protonmail.android.png'),

  ('5eed0001-0000-4000-8000-000000000117', 'app.organicmaps.web', 'b9c7ae79a5a90270df08a132e536b9c666f5bef1f59b304fcecf8687865e4b5b', 'Organic Maps',
   'Offline maps and navigation for driving, hiking and cycling, using OpenStreetMap data. No ads or tracking. Open source.',
   '{mobile,tools}', 'Organic Maps', 'draft', 'github', 'https://github.com/organicmaps/organicmaps',
   '/storage/v1/object/public/app-images/seed/app.organicmaps.web.png'),

  ('5eed0001-0000-4000-8000-000000000118', 'net.thunderbird.android', 'b6524779b3dbbc5ac17a5ac271ddb29dcfbf723578c238e03c3c217811356dd1', 'Thunderbird',
   'Email app that brings several accounts into one inbox. Works with most email providers. Open source, based on K-9 Mail.',
   '{mobile,tools}', 'Mozilla Thunderbird', 'draft', 'github', 'https://github.com/thunderbird/thunderbird-android',
   '/storage/v1/object/public/app-images/seed/net.thunderbird.android.png'),

  ('5eed0001-0000-4000-8000-000000000119', 'md.obsidian', 'bd3bd52f4427b5ab7f8059d071a35e3de943c646546d32313da5f1cac254b7e4', 'Obsidian',
   'Notes kept as plain Markdown files on your device, linked together and extended with plugins. Sync between devices is a paid extra.',
   '{mobile,tools}', 'Obsidian', 'draft', 'github', 'https://github.com/obsidianmd/obsidian-releases',
   '/storage/v1/object/public/app-images/seed/md.obsidian.png'),

  ('5eed0001-0000-4000-8000-000000000120', 'com.termux', '228fb2cfe90831c1499ec3ccaf61e96e8e1ce70766b9474672ce427334d41c42', 'Termux',
   'Terminal and Linux environment with packages you can install, no root needed. This is the F-Droid build. Open source.',
   '{mobile,tools}', 'Termux', 'draft', 'apk_url', 'https://f-droid.org/packages/com.termux/',
   '/storage/v1/object/public/app-images/seed/com.termux.png'),

  ('5eed0001-0000-4000-8000-000000000121', 'net.cozic.joplin', '55f25cfd1ec9e4dea2c2ed79a61e9728815096c74b3d2c8f0fa218a6ed68326d', 'Joplin',
   'Notes and to-do lists in Markdown, with optional encrypted sync through several cloud services. Open source.',
   '{mobile,tools}', 'Laurent Cozic', 'draft', 'github', 'https://github.com/laurent22/joplin-android',
   '/storage/v1/object/public/app-images/seed/net.cozic.joplin.png'),

  ('5eed0001-0000-4000-8000-000000000122', 'com.nextcloud.client', 'fb009522f65e25802261b67b10a45fd70e610031976f40b28a649e152ded0373', 'Nextcloud',
   'Browse, upload and share the files on your own Nextcloud server, with automatic photo upload. Needs a Nextcloud account. Open source.',
   '{mobile,files}', 'Nextcloud GmbH', 'draft', 'github', 'https://github.com/nextcloud/android',
   '/storage/v1/object/public/app-images/seed/com.nextcloud.client.png'),

  ('5eed0001-0000-4000-8000-000000000123', 'org.joinmastodon.android', 'a3f19b26da3fe12b0285685f6ecc41515e6a9adcc5530b47c95d847cdae4a7e8', 'Mastodon',
   'Official app for Mastodon, the decentralized social network. Join a server and follow people on any other. Open source.',
   '{mobile,social}', 'Mastodon gGmbH', 'draft', 'github', 'https://github.com/mastodon/mastodon-android',
   '/storage/v1/object/public/app-images/seed/org.joinmastodon.android.png'),

  ('5eed0001-0000-4000-8000-000000000124', 'org.fossify.gallery', 'affdb124d3f4720c2f98dbca9eacba0514fba4306e20a2786c861c3c0d6ff292', 'Fossify Gallery',
   'Photo and video gallery that works offline, with basic editing, hidden folders and a recycle bin. No ads. Open source.',
   '{mobile,media}', 'Fossify', 'draft', 'github', 'https://github.com/FossifyOrg/Gallery',
   '/storage/v1/object/public/app-images/seed/org.fossify.gallery.webp'),

  ('5eed0001-0000-4000-8000-000000000125', 'app.alextran.immich', '86c5c455dfaf4985923a8f35adb31d0c9e0b957d7f94c2d2af6a2438aa960020', 'Immich',
   'Back up and browse your photos and videos on your own Immich server. Needs a server you run or have access to. Open source.',
   '{mobile,media}', 'Immich', 'draft', 'github', 'https://github.com/immich-app/immich',
   '/storage/v1/object/public/app-images/seed/app.alextran.immich.png'),

  ('5eed0001-0000-4000-8000-000000000126', 'com.ichi2.anki', '2071534f0f4b5e54ae952dd275d70da6e3459ee69909d2ab1b4843c4c5b21a45', 'AnkiDroid',
   'Learn with flashcards that come back just before you would forget them. Works with Anki decks and AnkiWeb sync. Open source.',
   '{mobile,education}', 'AnkiDroid Open Source Team', 'draft', 'github', 'https://github.com/ankidroid/Anki-Android',
   '/storage/v1/object/public/app-images/seed/com.ichi2.anki.png'),

  ('5eed0001-0000-4000-8000-000000000127', 'org.breezyweather', '29d435f70aa9aec3c1faff7f7ffa6e15785088d87f06ecfcab9c3cc62dc269d8', 'Breezy Weather',
   'Weather app with forecasts, air quality, alerts and widgets from a choice of weather sources. No ads. Open source.',
   '{mobile,weather}', 'Breezy Weather', 'draft', 'github', 'https://github.com/breezy-weather/breezy-weather',
   '/storage/v1/object/public/app-images/seed/org.breezyweather.webp'),

  ('5eed0001-0000-4000-8000-000000000128', 'helium314.keyboard', '5ec0a5313aa43558ee75b20b58ccd8194cdbf066df94a43ba288d933d60b86ce', 'HeliBoard',
   'Customizable on-screen keyboard that works without internet access, with suggestions, themes and many layouts. Open source.',
   '{mobile,keyboard}', 'HeliBoard', 'draft', 'github', 'https://github.com/Helium314/HeliBoard',
   '/storage/v1/object/public/app-images/seed/helium314.keyboard.png'),

  ('5eed0001-0000-4000-8000-000000000129', 'de.danoeh.antennapod', '179430565a4a04bfe7827483243099bd10870410800cd7c4c7b48d8d3226df55', 'AntennaPod',
   'Podcast player: subscribe to any feed, download episodes and listen offline. No account needed. This is the F-Droid build. Open source.',
   '{mobile,podcasts}', 'AntennaPod', 'draft', 'apk_url', 'https://f-droid.org/packages/de.danoeh.antennapod/',
   '/storage/v1/object/public/app-images/seed/de.danoeh.antennapod.png'),

  ('5eed0001-0000-4000-8000-000000000130', 'com.kunzisoft.keepass.libre', '7d55b8af210381aabf960f07e17cf7857b6d2a642ca2da6bf0bdf1b200362f04', 'KeePassDX',
   'Password manager that keeps your logins in an encrypted KeePass file you control, with autofill. Works offline. Open source.',
   '{mobile,tools}', 'Kunzisoft', 'draft', 'github', 'https://github.com/Kunzisoft/KeePassDX',
   '/storage/v1/object/public/app-images/seed/com.kunzisoft.keepass.libre.png'),

  ('5eed0001-0000-4000-8000-000000000131', 'io.ente.auth.independent', 'ba8bf03298627005eddff6b1d60b3bfaa14ee8bdc7614ffb3bb11c588d9e3ad7', 'Ente Auth',
   'Makes two-factor login codes, with optional end-to-end encrypted backup and sync. Works without an account. Open source.',
   '{mobile,tools}', 'Ente', 'draft', 'github', 'https://github.com/ente/ente',
   '/storage/v1/object/public/app-images/seed/io.ente.auth.independent.png'),

  ('5eed0001-0000-4000-8000-000000000132', 'com.junkfood.seal', '4493582a4148df38fc269073c8787c31c431ed5b6d62710892a0406ff50c4d67', 'Seal',
   'Downloads video and audio from links you share to it, using yt-dlp. Only save what you have the right to. Open source.',
   '{mobile,video}', 'JunkFood02', 'draft', 'github', 'https://github.com/JunkFood02/Seal',
   '/storage/v1/object/public/app-images/seed/com.junkfood.seal.png');

insert into public.apps
  (id, package_name, cert_sha256, name, description, tags, developer_name,
   status, source_type, source_url, icon_url)
select id, package_name, cert_sha256, name, description, tags, developer_name,
       status, source_type, source_url, icon_url
from new_apps n
where not exists (select 1 from public.apps a where a.package_name = n.package_name);

insert into public.versions
  (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
   cert_sha256, apk_label, permissions, scan_status, status)
select v.app_id::uuid, v.version_code, v.version_name, v.min_sdk, v.apk_url, v.file_sha256,
       v.file_size, v.cert_sha256, v.apk_label, v.permissions::text[],
       v.scan_status::public.scan_status, v.status::public.listing_status
from (values
  ('5eed0001-0000-4000-8000-000000000113', 2016202818, '162.0.2', 26,
   'https://archive.mozilla.org/pub/fenix/releases/162.0.2/android/fenix-162.0.2-android-arm64-v8a/fenix-162.0.2.multi.android-arm64-v8a.apk',
   '1443acb8c0fdb4eb47252d44baf71a9b3fb17506f58bbb731a1d748f60aad13d', 139301019,
   'a78b62a5165b4494b2fead9e76a280d22d937fee6251aece599446b2ea319b04', 'Firefox',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.ACCESS_COARSE_LOCATION,android.permission.ACCESS_FINE_LOCATION,android.permission.ACCESS_LOCAL_NETWORK,android.permission.CAMERA,android.permission.RECORD_AUDIO,com.android.launcher.permission.INSTALL_SHORTCUT,android.permission.VIBRATE,android.permission.USE_BIOMETRIC,android.permission.QUERY_ALL_PACKAGES,android.permission.POST_NOTIFICATIONS,android.permission.READ_MEDIA_AUDIO,android.permission.CREDENTIAL_MANAGER_SET_ORIGIN,android.permission.CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS,com.adjust.preinstall.READ_PERMISSION,org.mozilla.firefox.permission.PROFILER_INTERNAL,android.permission.REQUEST_DELETE_PACKAGES,android.permission.READ_MEDIA_VISUAL_USER_SELECTED,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE,android.permission.DOWNLOAD_WITHOUT_NOTIFICATION,org.mozilla.firefox.permission.RECEIVE_DOWNLOAD_BROADCAST,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.WAKE_LOCK,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.USE_FINGERPRINT,com.google.android.gms.permission.AD_ID,com.google.android.c2dm.permission.RECEIVE,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.RECEIVE_BOOT_COMPLETED,org.mozilla.firefox.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000114', 430106804, '1.101.68', 29,
   'https://github.com/brave/brave-browser/releases/download/v1.101.68/Bravearm64Universal.apk',
   '622c5d62339459de40ac93c1be51e02bf80f04dad5b93c0ec864d38ce2ace2aa', 215286523,
   '9c2db70513515fdbfbbc585b3edf3d7123d4dc67c94ffd306361c1d79bbf18ac', 'Brave',
   '{android.permission.ACCESS_COARSE_LOCATION,android.permission.ACCESS_FINE_LOCATION,android.permission.ACCESS_NETWORK_STATE,android.permission.CAMERA,android.permission.CAPTURE_KEYBOARD,android.permission.DOWNLOAD_WITHOUT_NOTIFICATION,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MICROPHONE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_SHORT_SERVICE,android.permission.RUN_USER_INITIATED_JOBS,android.permission.INTERNET,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.POST_NOTIFICATIONS,android.permission.POST_PROMOTED_NOTIFICATIONS,android.permission.QUERY_ALL_PACKAGES,android.permission.READ_EXTERNAL_STORAGE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.RECORD_AUDIO,android.permission.REPOSITION_SELF_WINDOWS,android.permission.VIBRATE,android.permission.WAKE_LOCK,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS,android.permission.CREDENTIAL_MANAGER_SET_ALLOWED_PROVIDERS,android.permission.CREDENTIAL_MANAGER_SET_ORIGIN,android.permission.QUERY_ADVANCED_PROTECTION_MODE,android.permission.ACCESS_HID,android.permission.USE_LOOPBACK_INTERFACE,android.permission.ACCESS_LOCAL_NETWORK,com.brave.browser.permission.C2D_MESSAGE,com.brave.browser.permission.READ_WRITE_BOOKMARK_FOLDERS,com.brave.browser.TOS_ACKED,com.chrome.permission.DEVICE_EXTRAS,com.google.android.c2dm.permission.RECEIVE,com.android.launcher.permission.INSTALL_SHORTCUT,android.permission.USE_PINNED_WINDOWING_LAYER,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE,com.android.vending.BILLING}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000115', 22118, '2026.12.0', 29,
   'https://github.com/bitwarden/android/releases/download/v2026.12.0-bwpm/com.x8bit.bitwarden.apk',
   '0656d28820c101f5b2fbce56623a42eda8237ba3c06d5011f59226fedc69b48e', 147087500,
   '24e06c04c208048f19f1c993b4dda4430ea8b06db8375ea0e37b834696b9ac3a', 'Bitwarden',
   '{android.permission.ACCESS_LOCAL_NETWORK,android.permission.ACCESS_NETWORK_STATE,android.permission.USE_BIOMETRIC,android.permission.NFC,android.permission.CAMERA,horizons.permission.HEADSET_CAMERA,android.permission.INTERNET,android.permission.POST_NOTIFICATIONS,android.permission.READ_USER_DICTIONARY,android.permission.USE_FINGERPRINT,com.android.vending.BILLING,android.permission.WAKE_LOCK,com.google.android.c2dm.permission.RECEIVE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.FOREGROUND_SERVICE,com.x8bit.bitwarden.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000116', 19532, '7.12.14', 29,
   'https://github.com/ProtonMail/android-mail/releases/download/7.12.14%2819532%29/ProtonMail-7.12.14_19532.apk',
   '600d0e9438d3fd69d997caa8fa57fe0bdba4b68163b43180998a889a6a9b97fb', 177962332,
   'dcc9439ec1a6c6a8d0203f3423ee42bcc8b970628e53cb73a0393f398dd5b853', 'Proton Mail',
   '{android.permission.INTERNET,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.POST_NOTIFICATIONS,android.permission.USE_BIOMETRIC,android.permission.READ_CONTACTS,android.permission.CAMERA,android.permission.USE_FINGERPRINT,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.ACCESS_NETWORK_STATE,com.android.vending.BILLING,android.permission.WAKE_LOCK,com.google.android.c2dm.permission.RECEIVE,ch.protonmail.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000117', 26122301, '2026.12.23-1-Web', 21,
   'https://github.com/organicmaps/organicmaps/releases/download/2026.12.23-1-android/OrganicMaps-26122301-web-release.apk',
   '716cc28bc92280e435220d2fd2f29346950e9d29dbd34c5c4afce7a4193534b0', 66138937,
   'b9c7ae79a5a90270df08a132e536b9c666f5bef1f59b304fcecf8687865e4b5b', 'Organic Maps',
   '{android.permission.READ_EXTERNAL_STORAGE,android.permission.ACCESS_COARSE_LOCATION,android.permission.ACCESS_FINE_LOCATION,android.permission.ACCESS_LOCATION_EXTRA_COMMANDS,android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.WAKE_LOCK,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_LOCATION,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.POST_NOTIFICATIONS,androidx.car.app.ACCESS_SURFACE,androidx.car.app.NAVIGATION_TEMPLATES,android.permission.RECEIVE_BOOT_COMPLETED,app.organicmaps.web.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000118', 36, '26.1', 24,
   'https://github.com/thunderbird/thunderbird-android/releases/download/THUNDERBIRD_26_1/thunderbird-26.1.apk',
   'd1c5e82481cfb1b3506c64da61c8788a94d2549ab6af5e007b8409322743d866', 11754721,
   'b6524779b3dbbc5ac17a5ac271ddb29dcfbf723578c238e03c3c217811356dd1', 'Thunderbird',
   '{android.permission.CAMERA,android.permission.READ_CONTACTS,android.permission.POST_NOTIFICATIONS,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.READ_SYNC_SETTINGS,android.permission.ACCESS_NETWORK_STATE,android.permission.INTERNET,android.permission.VIBRATE,android.permission.WAKE_LOCK,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.SCHEDULE_EXACT_ALARM,android.permission.USE_BIOMETRIC,android.permission.USE_FINGERPRINT,net.thunderbird.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000119', 438, '1.16.2', 23,
   'https://github.com/obsidianmd/obsidian-releases/releases/download/v1.16.2/Obsidian-1.16.2.apk',
   'aaf65feb8b1b2dc0f7766c24b9e8490a8e45acb654be3b4943b34f83314b534c', 22321131,
   'bd3bd52f4427b5ab7f8059d071a35e3de943c646546d32313da5f1cac254b7e4', 'Obsidian',
   '{android.permission.INTERNET,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.ACCESS_COARSE_LOCATION,android.permission.ACCESS_FINE_LOCATION,android.permission.RECORD_AUDIO,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MICROPHONE,android.permission.POST_NOTIFICATIONS,android.permission.VIBRATE,android.permission.WAKE_LOCK,android.permission.ACCESS_NETWORK_STATE,android.permission.RECEIVE_BOOT_COMPLETED,md.obsidian.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000120', 1002, '0.118.3', 24,
   'https://f-droid.org/repo/com.termux_1002.apk',
   'e6265a57eb5ca363808488e3b01955958bed93bc0c8a0d281849b363b11027ec', 113880067,
   '228fb2cfe90831c1499ec3ccaf61e96e8e1ce70766b9474672ce427334d41c42', 'Termux',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.INTERNET,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.WAKE_LOCK,android.permission.VIBRATE,android.permission.FOREGROUND_SERVICE,android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.permission.SYSTEM_ALERT_WINDOW,android.permission.READ_LOGS,android.permission.DUMP,android.permission.WRITE_SECURE_SETTINGS,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.PACKAGE_USAGE_STATS,com.android.alarm.permission.SET_ALARM,android.permission.READ_EXTERNAL_STORAGE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000121', 2097824, '3.7.15', 24,
   'https://github.com/laurent22/joplin-android/releases/download/android-v3.7.15/joplin-v3.7.15.apk',
   '9e9f0e3f970f922973b1cbab5e769c7bf5de2fe8088b137f1138647168d65249', 177189715,
   '55f25cfd1ec9e4dea2c2ed79a61e9728815096c74b3d2c8f0fa218a6ed68326d', 'Joplin',
   '{android.permission.INTERNET,android.permission.ACCESS_FINE_LOCATION,android.permission.CAMERA,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.ACCESS_NETWORK_STATE,android.permission.USE_BIOMETRIC,android.permission.POST_NOTIFICATIONS,android.permission.READ_EXTERNAL_STORAGE,android.permission.RECORD_AUDIO,android.permission.VIBRATE,android.permission.WAKE_LOCK,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.ACCESS_WIFI_STATE,com.android.vending.CHECK_LICENSE,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.USE_FINGERPRINT,net.cozic.joplin.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000122', 350010190, '35.1.1', 28,
   'https://github.com/nextcloud/android/releases/download/35.1.1/nextcloud-files-generic-350010190.apk',
   'a0cce016bb5dde8e0973cc30a1a3d5702c121e09d88eeaa654e5bf79347cca5c', 108763479,
   'fb009522f65e25802261b67b10a45fd70e610031976f40b28a649e152ded0373', 'Nextcloud',
   '{android.permission.READ_CONTACTS,android.permission.WRITE_CONTACTS,android.permission.READ_CALENDAR,android.permission.WRITE_CALENDAR,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.READ_EXTERNAL_STORAGE,android.permission.CAMERA,android.permission.VIBRATE,android.permission.INTERNET,android.permission.READ_SYNC_STATS,android.permission.READ_SYNC_SETTINGS,android.permission.WRITE_SYNC_SETTINGS,android.permission.ACCESS_NETWORK_STATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.WAKE_LOCK,android.permission.USE_BIOMETRIC,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.permission.POST_NOTIFICATIONS,com.android.launcher.permission.INSTALL_SHORTCUT,android.permission.ACCESS_MEDIA_LOCATION,android.permission.FOREGROUND_SERVICE,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_VIDEO,android.permission.READ_MEDIA_VISUAL_USER_SELECTED,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.AUTHENTICATE_ACCOUNTS,android.permission.GET_ACCOUNTS,android.permission.MANAGE_ACCOUNTS,android.permission.USE_CREDENTIALS,com.nextcloud.client.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000123', 198, '2.13.7', 23,
   'https://github.com/mastodon/mastodon-android/releases/download/v2.13.7/mastodon-githubRelease.apk',
   '72077e077a1b7d29bd45ceef77d6a2d39ddec501138deb61b2ebf7c471db2193', 4874552,
   'a3f19b26da3fe12b0285685f6ecc41515e6a9adcc5530b47c95d847cdae4a7e8', 'Mastodon',
   '{android.permission.REQUEST_INSTALL_PACKAGES,android.permission.INTERNET,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.VIBRATE,android.permission.WRITE_EXTERNAL_STORAGE,org.joinmastodon.android.permission.C2D_MESSAGE,com.google.android.c2dm.permission.RECEIVE,android.permission.POST_NOTIFICATIONS,android.permission.ACCESS_LOCAL_NETWORK,android.permission.READ_EXTERNAL_STORAGE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000124', 50, '1.14.3', 26,
   'https://github.com/FossifyOrg/Gallery/releases/download/1.14.3/gallery-50-foss-release.apk',
   '2d330eda61579d2ae499bc2accab6e4d6bb77de96d2877ff90e481fac96e1b76', 38543199,
   'affdb124d3f4720c2f98dbca9eacba0514fba4306e20a2786c861c3c0d6ff292', 'Gallery',
   '{android.permission.WRITE_EXTERNAL_STORAGE,android.permission.SET_WALLPAPER,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.ACCESS_MEDIA_LOCATION,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_VIDEO,android.permission.READ_MEDIA_VISUAL_USER_SELECTED,android.permission.POST_NOTIFICATIONS,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.MANAGE_MEDIA,org.fossify.android.permission.WRITE_GLOBAL_SETTINGS,android.permission.WAKE_LOCK,android.permission.USE_FINGERPRINT,android.permission.READ_EXTERNAL_STORAGE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000125', 4000199, '4.0.1', 26,
   'https://github.com/immich-app/immich/releases/download/v4.0.1/app-release.apk',
   '6fbdbcb7f18fa8678c83b7ab06cd12e84e9c341cd2b6f1d002d3cbf21f390a0a', 194118975,
   '86c5c455dfaf4985923a8f35adb31d0c9e0b957d7f94c2d2af6a2438aa960020', 'Immich',
   '{android.permission.INTERNET,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.ACCESS_MEDIA_LOCATION,android.permission.MANAGE_MEDIA,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_VIDEO,android.permission.READ_MEDIA_AUDIO,android.permission.POST_NOTIFICATIONS,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_FINE_LOCATION,android.permission.ACCESS_COARSE_LOCATION,android.permission.READ_MEDIA_VISUAL_USER_SELECTED,android.permission.ACCESS_WIFI_STATE,android.permission.ACCESS_BACKGROUND_LOCATION,android.permission.USE_BIOMETRIC,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_LOCATION,android.permission.CHANGE_WIFI_MULTICAST_STATE,android.permission.VIBRATE,android.permission.WAKE_LOCK,android.permission.USE_FINGERPRINT,android.permission.RECEIVE_BOOT_COMPLETED,app.alextran.immich.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000126', 22503300, '2.25.3', 24,
   'https://github.com/ankidroid/Anki-Android/releases/download/v2.25.3/AnkiDroid-2.25.3-full-universal.apk',
   'cccf84acc2187eb710614538b80d12d8692f5411dc1b8bfaf0ac08005a84f665', 111759228,
   '2071534f0f4b5e54ae952dd275d70da6e3459ee69909d2ab1b4843c4c5b21a45', 'AnkiDroid',
   '{android.permission.WRITE_EXTERNAL_STORAGE,android.permission.VIBRATE,android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.RECORD_AUDIO,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.WAKE_LOCK,android.permission.GET_PACKAGE_SIZE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.POST_NOTIFICATIONS,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,com.ichi2.anki.permission.READ_WRITE_DATABASE,com.ichi2.anki.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000127', 60203, '6.2.3', 24,
   'https://github.com/breezy-weather/breezy-weather/releases/download/v6.2.3/breezy-weather-v6.2.3_standard.apk',
   '186c76c6946b66f974cdb3858981d93ac9755e993934429894d1f0ca4760a3ee', 21868423,
   '29d435f70aa9aec3c1faff7f7ffa6e15785088d87f06ecfcab9c3cc62dc269d8', 'Breezy Weather',
   '{android.permission.ACCESS_FINE_LOCATION,android.permission.ACCESS_COARSE_LOCATION,android.permission.ACCESS_BACKGROUND_LOCATION,android.permission.READ_EXTERNAL_STORAGE,android.permission.FOREGROUND_SERVICE,android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.INTERNET,android.permission.RECEIVE_BOOT_COMPLETED,com.android.alarm.permission.SET_ALARM,android.permission.EXPAND_STATUS_BAR,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.POST_NOTIFICATIONS,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.WAKE_LOCK,org.breezyweather.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000128', 4201, '4.2', 21,
   'https://github.com/Helium314/HeliBoard/releases/download/v4.2/HeliBoard_4.2-release.apk',
   '69b2b2fb349934371b1ed2d3569541cc0bda987f8aaf5eb5f5b157961f76de86', 22431797,
   '5ec0a5313aa43558ee75b20b58ccd8194cdbf066df94a43ba288d933d60b86ce', 'HeliBoard',
   '{android.permission.READ_USER_DICTIONARY,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.VIBRATE,android.permission.WRITE_USER_DICTIONARY,android.permission.READ_CONTACTS,helium314.keyboard.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000129', 3130095, '3.13.0', 23,
   'https://f-droid.org/repo/de.danoeh.antennapod_3130095.apk',
   '61ebc5e7fba80c671e227363dd43b62ee0a1b572a5dcb66593877a9131765b95', 16592245,
   '179430565a4a04bfe7827483243099bd10870410800cd7c4c7b48d8d3226df55', 'AntennaPod',
   '{android.permission.INTERNET,android.permission.WAKE_LOCK,android.permission.ACCESS_NETWORK_STATE,android.permission.FOREGROUND_SERVICE,android.permission.POST_NOTIFICATIONS,android.permission.ACCESS_WIFI_STATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.BLUETOOTH,android.permission.VIBRATE,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,de.danoeh.antennapod.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000130', 46200, '4.6.2', 19,
   'https://github.com/Kunzisoft/KeePassDX/releases/download/4.6.2/KeePassDX-4.6.2-libre.apk',
   'cd63cd41cb9aabc35099bdfa19b1f89c54839227e037e7251ef32609513fa4af', 16359011,
   '7d55b8af210381aabf960f07e17cf7857b6d2a642ca2da6bf0bdf1b200362f04', 'KeePassDX',
   '{android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.POST_NOTIFICATIONS,android.permission.SCHEDULE_EXACT_ALARM,android.permission.USE_BIOMETRIC,android.permission.VIBRATE,android.permission.USE_FINGERPRINT,com.kunzisoft.keepass.libre.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000131', 1158, '4.4.27', 24,
   'https://github.com/ente/ente/releases/download/auth-v4.4.27/ente-auth-v4.4.27.apk',
   'dbb1a3cf5324d62990439b4e0385611a802b6800429c8939daa07dc06b784758', 72428887,
   'ba8bf03298627005eddff6b1d60b3bfaa14ee8bdc7614ffb3bb11c588d9e3ad7', 'Ente Auth',
   '{android.permission.INTERNET,android.permission.READ_EXTERNAL_STORAGE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.USE_BIOMETRIC,android.permission.ACCESS_NETWORK_STATE,android.permission.CAMERA,android.permission.VIBRATE,android.permission.POST_NOTIFICATIONS,android.permission.USE_FINGERPRINT,io.ente.auth.independent.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000132', 11310, '1.13.1', 21,
   'https://github.com/JunkFood02/Seal/releases/download/v1.13.1/Seal-1.13.1-universal-release.apk',
   'e52c2657fe8fd5a6a970e505171399f1b674c6a7015c15557879e4672e7fa85c', 144991600,
   '4493582a4148df38fc269073c8787c31c431ed5b6d62710892a0406ff50c4d67', 'Seal',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.INTERNET,android.permission.FOREGROUND_SERVICE,android.permission.POST_NOTIFICATIONS,android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,com.junkfood.seal.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.READ_EXTERNAL_STORAGE}',
   'pending', 'draft')
) as v (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
        cert_sha256, apk_label, permissions, scan_status, status)
where exists (select 1 from public.apps a where a.id = v.app_id::uuid);

-- Short codes from the same allocator the ingest pipeline uses.
select public.allocate_short_code('app', id)
from public.apps
where id::text like '5eed0001-%' and short_code is null
order by id;
