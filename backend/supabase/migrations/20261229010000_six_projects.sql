-- Six projects the owner asked for on 2026-12-29, as UNCLAIMED listings (owner_id NULL):
-- Glass Launcher, CaenOS, Stream Goat, Deskland Preview, Play Tabcade and Rapid Tide.
-- The first ones with Windows, macOS, Linux and web versions (decision 0019).
--
-- Every file value was read on 2026-12-29 with the FreeSail worker's own inspect code from the
-- exact file at its address. Processor types come from the file, its name or the project's install guide.
-- Stream Goat for Intel Macs is left out: its install guide says those aren't supported yet.
-- Glass Launcher is a fork that kept the package name of tlfares/GlassLauncher, with its own
-- signing key; the original isn't listed.
-- Rapid Tide names no developer, so its web address stands there.
--
-- Play Tabcade and Rapid Tide are links with nothing to scan: they go live here. The other four stay
-- hidden DRAFTS, files with scan_status 'pending', until a later migration publishes the clean ones. Apps whose package or source is already listed are skipped.

-- ---- Scanning
-- Until now only files from a post were scanned. Files of a draft without an owner, added by a
-- migration like this one, are scanned too. Their result publishes and rejects nothing.
create or replace function private.download_scan_due(d public.downloads)
returns boolean language sql stable set search_path = '' as $$
  select d.kind = 'file'
    and ((d.status = 'review' and d.post_id is not null)
      or (d.status = 'draft' and d.post_id is null
        and exists (select 1 from public.apps a where a.id = d.app_id and a.owner_id is null)))
    and (
    (d.scan_status = 'pending' and d.scan_attempts < 8
      and (d.scan_checked_at is null
        or d.scan_checked_at < now() - interval '10 minutes' * power(2, greatest(d.scan_attempts - 1, 0))))
    or (d.scan_status = 'clean' and d.scan_unseen
      and d.scan_checked_at < now() - interval '30 minutes'
      and not private.download_scan_confirmed(d.id)
      and (select count(*) < 4 and min(r.checked_at) <= now() - interval '60 minutes'
           from private.download_scan_results r where r.download_id = d.id and r.status = 'clean')));
$$;

-- ---- The projects
create temporary table new_apps (like public.apps including defaults) on commit drop;
insert into new_apps
  (id, package_name, cert_sha256, name, description, tags, developer_name, status, source_type, source_url,
   icon_url, cover_url, preview_urls, category, open_source, price, needs_account, tv_ready)
values
  ('5eed0001-0000-4000-8000-000000000141', 'com.fares.glass', '454983b43f3a1a36953a4bc49e66229603b2bcae6bdbcb189c01cdbddaf19107', 'Glass Launcher',
   'Home screen for Android TV and Fire TV with a glass look: favorite apps, a control center, weather, song lyrics and wallpapers that follow the sky. Works from Android 7.1. An extended version of Glass by tlfares with the same app ID, so remove one before installing the other. Open source.',
   '{launcher}', 'lwrnccena-ctrl', 'draft', 'github', 'https://github.com/lwrnccena-ctrl/GlassLauncher',
   '/storage/v1/object/public/app-images/seed/com.fares.glass.webp', '/storage/v1/object/public/app-images/seed/banners/com.fares.glass.webp',
   array['https://raw.githubusercontent.com/lwrnccena-ctrl/GlassLauncher/e8f5397b130b818dcb7a8055ff54a32cea4008f6/docs/screenshots/home-room.jpg',
     'https://raw.githubusercontent.com/lwrnccena-ctrl/GlassLauncher/e8f5397b130b818dcb7a8055ff54a32cea4008f6/docs/screenshots/home-rain.jpg',
     'https://raw.githubusercontent.com/lwrnccena-ctrl/GlassLauncher/e8f5397b130b818dcb7a8055ff54a32cea4008f6/docs/screenshots/control-center-2.jpg',
     'https://raw.githubusercontent.com/lwrnccena-ctrl/GlassLauncher/e8f5397b130b818dcb7a8055ff54a32cea4008f6/docs/screenshots/wallpapers.jpg',
     'https://raw.githubusercontent.com/lwrnccena-ctrl/GlassLauncher/e8f5397b130b818dcb7a8055ff54a32cea4008f6/docs/screenshots/settings.jpg'],
   'launchers', true, 'free', false, true),

  ('5eed0001-0000-4000-8000-000000000142', 'dev.caenos', '2fddd74869ef0bcf31288e7b2f0ac944614acd561e365a845829399ff322fcd1', 'CaenOS',
   'Simple home screen for Android TV and Google TV. A dock and one page with your apps, folders, what to continue watching, a control center, up to eight profiles, a passcode for the apps you choose and remote buttons that open any app. In seven languages, without ads, account or tracking. Open source.',
   '{launcher}', 'emircqn', 'draft', 'github', 'https://github.com/emircqn/CaenOS',
   '/storage/v1/object/public/app-images/seed/dev.caenos.webp', '/storage/v1/object/public/app-images/seed/banners/dev.caenos.webp',
   array['https://raw.githubusercontent.com/emircqn/CaenOS/d686c6e03d07e69b04b586ebcc18a88b97cb0384/docs/readme/social.png',
     'https://raw.githubusercontent.com/emircqn/CaenOS/d686c6e03d07e69b04b586ebcc18a88b97cb0384/docs/readme/bento-en.webp'],
   'launchers', true, 'free', false, true),

  ('5eed0001-0000-4000-8000-000000000143', 'io.github.sherazi5110.cloudstream', '4bd6323e90096e32d6d7cbd46a111e4e8afe2a45756b6feac2b8e1233d2c3024', 'Stream Goat',
   'Media player and organizer for Android TV, phones, tablets, computers and the browser. Runs CloudStream extensions and Stremio add-ons that you add yourself; it comes without any content. The Mac and Linux versions are new and little tested. Open source.',
   '{video,streaming,player}', 'Syed Ali Hamza', 'draft', 'github', 'https://github.com/sherazi5110/stream-goat',
   '/storage/v1/object/public/app-images/seed/io.github.sherazi5110.cloudstream.webp', '/storage/v1/object/public/app-images/seed/banners/io.github.sherazi5110.cloudstream.webp',
   array['https://raw.githubusercontent.com/sherazi5110/stream-goat/d33594e842b540f4f66fb4e0a97cac384f61319e/docs/screenshots/home.jpg'],
   'streaming', true, 'free', null, true),

  ('5eed0001-0000-4000-8000-000000000144', null, null, 'Deskland Preview',
   'Living wallpaper for Windows 10 and 11 that arranges itself around your desktop icons: move an icon and the beach or meadow reshapes itself around it. This is the free, open source edition with two complete themes. The full edition with more themes is on the developer''s website.',
   '{wallpaper,tools}', 'BLEZZ0102', 'draft', 'github', 'https://github.com/BLEZZ0102/Deskland',
   '/storage/v1/object/public/app-images/seed/deskland.webp', '/storage/v1/object/public/app-images/seed/banners/deskland.webp',
   array['https://raw.githubusercontent.com/BLEZZ0102/Deskland/b5d91239d0d5a9039338f9a45e243050637666b7/docs/images/beach.webp',
     'https://raw.githubusercontent.com/BLEZZ0102/Deskland/b5d91239d0d5a9039338f9a45e243050637666b7/docs/images/meadow.webp'],
   'utilities', true, 'free', false, null),

  ('5eed0001-0000-4000-8000-000000000145', null, null, 'Play Tabcade',
   'Directory of more than a thousand free browser games by solo makers and small teams. Pick one and it opens on its maker''s own site, with nothing to install. Has lists for phones, gamepads and online multiplayer.',
   '{games}', 'Manuel Sierra', 'draft', 'apk_url', 'https://playtabcade.com/',
   '/storage/v1/object/public/app-images/seed/play-tabcade.webp', '/storage/v1/object/public/app-images/seed/banners/play-tabcade.webp',
   '{}',
   'games', null, 'free', false, null),

  ('5eed0001-0000-4000-8000-000000000146', null, null, 'Rapid Tide',
   'Powerboat racing game that runs in the browser. Race against the computer or online, try the daily time trial, or just ride around. Plays with a keyboard, a controller or touch, and needs a browser with WebGPU or WebGL 2.',
   '{games}', 'rapid-tide.vercel.app', 'draft', 'apk_url', 'https://rapid-tide.vercel.app/',
   '/storage/v1/object/public/app-images/seed/rapid-tide.webp', '/storage/v1/object/public/app-images/seed/banners/rapid-tide.webp',
   '{}',
   'games', null, null, false, null);

insert into public.apps
  (id, package_name, cert_sha256, name, description, tags, developer_name, status, source_type, source_url,
   icon_url, cover_url, preview_urls, category, open_source, price, needs_account, tv_ready)
select id, package_name, cert_sha256, name, description, tags, developer_name, status, source_type, source_url,
       icon_url, cover_url, preview_urls, category, open_source, price, needs_account, tv_ready
from new_apps n
where not exists (select 1 from public.apps a
                  where a.package_name = n.package_name or private.link_key(a.source_url) = private.link_key(n.source_url));

insert into public.versions
  (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
   cert_sha256, apk_label, permissions, scan_status, status)
select v.app_id::uuid, v.version_code, v.version_name, v.min_sdk, v.apk_url, v.file_sha256,
       v.file_size, v.cert_sha256, v.apk_label, v.permissions::text[],
       v.scan_status::public.scan_status, v.status::public.listing_status
from (values
  ('5eed0001-0000-4000-8000-000000000141', 227, '2.53.0', 25,
   'https://github.com/lwrnccena-ctrl/GlassLauncher/releases/download/v2.53.0/app-release.apk',
   '212257ef5c05b0434a2bcad1d35b74bc777dce003cd9c57436887bdb8daa7c32', 23980599,
   '454983b43f3a1a36953a4bc49e66229603b2bcae6bdbcb189c01cdbddaf19107', 'Glass',
   '{android.permission.INTERNET,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.READ_EXTERNAL_STORAGE,android.permission.ACCESS_WIFI_STATE,android.permission.CHANGE_WIFI_STATE,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_COARSE_LOCATION,android.permission.ACCESS_FINE_LOCATION,android.permission.NEARBY_WIFI_DEVICES,android.permission.BLUETOOTH,android.permission.BLUETOOTH_ADMIN,android.permission.BLUETOOTH_SCAN,android.permission.BLUETOOTH_CONNECT,android.permission.WRITE_SECURE_SETTINGS,android.permission.WRITE_SETTINGS,android.permission.SYSTEM_ALERT_WINDOW,android.permission.KILL_BACKGROUND_PROCESSES,android.permission.PACKAGE_USAGE_STATS,android.permission.READ_TV_LISTINGS,com.fares.glass.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,android.permission.WRITE_EXTERNAL_STORAGE,android.permission.READ_PHONE_STATE}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000142', 2, '0.1.1', 26,
   'https://github.com/emircqn/CaenOS/releases/download/v0.1.1/CaenOS.apk',
   'c1ab49b468e09460d754c87d42147eeb177266740529de2a077dcaa3756fefd2', 12425005,
   '2fddd74869ef0bcf31288e7b2f0ac944614acd561e365a845829399ff322fcd1', 'CaenOS',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.ACCESS_NOTIFICATION_POLICY,android.permission.INTERNET,android.permission.READ_TV_LISTINGS,com.android.providers.tv.permission.READ_EPG_DATA,android.permission.BLUETOOTH,android.permission.BLUETOOTH_ADMIN,android.permission.BLUETOOTH_CONNECT,android.permission.KILL_BACKGROUND_PROCESSES,android.permission.REQUEST_DELETE_PACKAGES}',
   'pending', 'draft'),

  ('5eed0001-0000-4000-8000-000000000143', 140005, '14.0.5', 23,
   'https://github.com/sherazi5110/stream-goat/releases/download/V14.0.5/streamgoat-android-universal.apk',
   '7faed185c2dbc4d23768cdcbf30a2816ff2726ac952ba198b5938e1261377360', 224060552,
   '4bd6323e90096e32d6d7cbd46a111e4e8afe2a45756b6feac2b8e1233d2c3024', 'Stream Goat',
   '{android.permission.INTERNET,android.permission.ACCESS_NETWORK_STATE,android.permission.WAKE_LOCK,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.POST_NOTIFICATIONS,android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE,android.permission.CHANGE_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.SYSTEM_ALERT_WINDOW,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.RECORD_AUDIO,android.permission.READ_MEDIA_VIDEO,android.permission.READ_EXTERNAL_STORAGE,android.permission.BLUETOOTH,io.github.sherazi5110.cloudstream.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}',
   'pending', 'draft')
) as v (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size,
        cert_sha256, apk_label, permissions, scan_status, status)
where exists (select 1 from public.apps a where a.id = v.app_id::uuid);

insert into public.downloads (app_id, platform, kind, url, version_name, arch, format, file_sha256, file_size)
select d.app_id::uuid, d.platform::public.platform, d.kind::public.download_kind, d.url,
       d.version_name, d.arch, d.format, d.file_sha256, d.file_size::bigint
from (values
  ('5eed0001-0000-4000-8000-000000000143', 'windows', 'file', 'https://github.com/sherazi5110/stream-goat/releases/download/V14.0.5/streamgoat-windows-14.0.4.msi',
   '14.0.4', 'x64', 'msi', 'ed07f5b727cde28ccffd0a53f119f0da6eee9c5b8f722f6ad1e8571484f0c013', 187478280),

  ('5eed0001-0000-4000-8000-000000000143', 'macos', 'file', 'https://github.com/sherazi5110/stream-goat/releases/download/V14.0.5/streamgoat-macos-arm64-14.0.4.dmg',
   '14.0.4', 'arm64', 'dmg', '678d71dc7632fb3600bdc5d535c6cc49e4c080e2169720e9b71c4c904ca7347a', 150515116),

  ('5eed0001-0000-4000-8000-000000000143', 'linux', 'file', 'https://github.com/sherazi5110/stream-goat/releases/download/V14.0.5/streamgoat-linux_14.0.4_amd64.deb',
   '14.0.4', 'x64', 'deb', 'cfa208c508214d77abae4b3ce41132c7bfc088ac2ed4ca464f3726c87b6b4e58', 71665208),

  ('5eed0001-0000-4000-8000-000000000143', 'linux', 'file', 'https://github.com/sherazi5110/stream-goat/releases/download/V14.0.5/streamgoat-linux.flatpak',
   '14.0.4', 'x64', 'flatpak', 'd10074fe8119ae7b461312b66831ce41153e51376762136893a18d70d4b6fc63', 74228672),

  ('5eed0001-0000-4000-8000-000000000144', 'windows', 'file', 'https://github.com/BLEZZ0102/Deskland/releases/download/v0.1.3/Deskland-Preview-0.1.3-win-x64-Setup.exe',
   '0.1.3', 'x64', 'exe', 'e253cad56f1ea0ee2fb9d13ebe8a44f7dbe7232a506ba752cbe54c939c17bf44', 28001125),

  ('5eed0001-0000-4000-8000-000000000143', 'web', 'web', 'https://sherazi5110.github.io/stream-goat/app/',
   null, null, null, null, null),

  ('5eed0001-0000-4000-8000-000000000145', 'web', 'web', 'https://playtabcade.com/',
   null, null, null, null, null),

  ('5eed0001-0000-4000-8000-000000000146', 'web', 'web', 'https://rapid-tide.vercel.app/',
   null, null, null, null, null)
) as d (app_id, platform, kind, url, version_name, arch, format, file_sha256, file_size)
where exists (select 1 from public.apps a where a.id = d.app_id::uuid);

-- Short codes from the same allocator the ingest pipeline uses.
select public.allocate_short_code('app', a.id)
from public.apps a join new_apps n on n.id = a.id
where a.short_code is null
order by a.id;

-- ---- The two links go live
update public.downloads d set status = 'live'
from public.apps a, new_apps n
where a.id = n.id and d.app_id = a.id and d.kind = 'web' and a.package_name is null and a.status = 'draft'
  and not exists (select 1 from public.downloads f where f.app_id = a.id and f.kind = 'file');
update public.apps a set status = 'live'
from new_apps n
where a.id = n.id and a.status = 'draft' and a.package_name is null
  and not exists (select 1 from public.downloads f where f.app_id = a.id and f.kind = 'file');
