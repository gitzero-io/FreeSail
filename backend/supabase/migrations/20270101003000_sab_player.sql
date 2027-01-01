-- SAB Player Pro, asked for by the owner on 2027-01-01, as an UNCLAIMED listing (owner_id NULL) that its developer can claim
-- (decision 0041): the files come from sabplayer.com, so a code on that website proves it.
--
-- Read on 2027-01-01 from the exact file at each address. The APK is the one behind the site's Downloader code 1626352, signed
-- with the key Google Play uses for it. Price "extras": free, except on iPhone, where a trial leads to a one-time purchase.
-- The APK's address has no version in it: when a new one is put there, the listing needs that version before it installs again.
--
-- Everything stays a hidden DRAFT until the scans are clean and the owner publishes it.

insert into public.apps
  (id, package_name, cert_sha256, name, description, tags, developer_name, status, source_type, source_url,
   icon_url, cover_url, preview_urls, category, open_source, price, needs_account, tv_ready)
select '5eed0001-0000-4000-8000-000000000198', 'com.sab.player', 'e55ee325c6662322dfb66a3fef2406826a440119056f7297acbfd5b8dde47afb', 'SAB Player Pro',
  'Player for your own IPTV playlists, from an M3U link or Xtream Codes. Live TV with a program guide, catch-up, movies and series that resume where you stopped. Comes without channels: you add your own. On iPhone it is a trial, then a one-time purchase.',
  '{"live tv",video,player,mobile}', 'SABMEDIA LTD', 'draft', 'apk_url', 'https://sabplayer.com/',
  '/storage/v1/object/public/app-images/seed/com.sab.player.webp', '/storage/v1/object/public/app-images/seed/banners/com.sab.player.webp',
  array['https://sabplayer.com/img/app/en-accueil-1280.webp', 'https://sabplayer.com/img/app/en-direct-1280.webp',
        'https://sabplayer.com/img/app/en-films-1280.webp', 'https://sabplayer.com/img/app/en-lecteur-1280.webp'],
  'live_tv', false, 'extras', null, true
where not exists (select 1 from public.apps a
                  where a.package_name = 'com.sab.player' or private.link_key(a.source_url) = private.link_key('https://sabplayer.com/'));

insert into public.versions
  (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size, cert_sha256, apk_label, permissions, scan_status, status)
select a.id, 147, '2.1.0', 24, 'https://sabplayer.com/android/sab2.apk',
  'd081a0379db8bf652eb3e98e0825ee841650bba5ded152f2d1df77fa00752c64', 21412106,
  'e55ee325c6662322dfb66a3fef2406826a440119056f7297acbfd5b8dde47afb', 'SAB Player Pro',
  array['android.permission.POST_NOTIFICATIONS', 'android.permission.INTERNET', 'android.permission.ACCESS_NETWORK_STATE', 'android.permission.WAKE_LOCK',
        'com.google.android.c2dm.permission.RECEIVE', 'com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE',
        'com.sab.player.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'],
  'pending', 'draft'
from public.apps a where a.id = '5eed0001-0000-4000-8000-000000000198';

insert into public.downloads (app_id, platform, kind, url, version_name, arch, format, file_sha256, file_size)
select a.id, d.platform::public.platform, d.kind::public.download_kind, d.url, d.version_name, d.arch, d.format, d.file_sha256, d.file_size::bigint
from public.apps a, (values
  ('windows', 'file', 'https://api.sabplayer.com/pc/SAB-Player-Pro-Setup-2.1.0.exe', '2.1.0', 'x64', 'exe', '132e4fdd76e13fd64b2d75f6dd6fe2b5a0ee175d9912cbf7dc2d99a98a615939', 162551213),
  ('macos', 'file', 'https://api.sabplayer.com/mac/SAB-Player-Pro-2.1.0.dmg', '2.1.0', 'universal', 'dmg', 'f0cd55df8ac421684c6ec7f743d5b1e6b7a66a2f69fc1636ad7fa3d60befdb4f', 235159220),
  ('linux', 'file', 'https://api.sabplayer.com/linux/SAB-Player-Pro-2.1.0-x86_64.AppImage', '2.1.0', 'x64', 'appimage', '97acb247c5a5adfb133ecae083166e559aecba0becf1ced097fabef2c97ac4c3', 173998969),
  ('linux', 'file', 'https://api.sabplayer.com/linux/sab-player-pro_2.1.0_amd64.deb', '2.1.0', 'x64', 'deb', 'e50832fab9e48763d8f0bae91b15463bafbb5cdf0bf660c59dcf6eaef5abb4d5', 149394300),
  ('linux', 'file', 'https://api.sabplayer.com/linux/SAB-Player-Pro-2.1.0-arm64.AppImage', '2.1.0', 'arm64', 'appimage', '79cd5047cfafe8bd1af532b9b5e2eaab0d0888110b5103027d83cc7bb337cef4', 168144989),
  ('linux', 'file', 'https://api.sabplayer.com/linux/sab-player-pro_2.1.0_arm64.deb', '2.1.0', 'arm64', 'deb', '0a932170b3740d03f96197e5175c71659dbd7ecb9dd320dd7ceedeb3b7c6858e', 136754028),
  ('ios', 'store', 'https://apps.apple.com/app/id6468574684', null, null, null, null, null)
) as d (platform, kind, url, version_name, arch, format, file_sha256, file_size)
where a.id = '5eed0001-0000-4000-8000-000000000198';

select public.allocate_short_code('app', a.id) from public.apps a where a.id = '5eed0001-0000-4000-8000-000000000198' and a.short_code is null;
