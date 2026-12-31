-- Software for Windows, Mac, Linux, iPhone and iPad (the owner's request of 2026-12-30):
-- 25 new projects as UNCLAIMED listings (owner_id NULL), and computer versions of apps that were
-- already listed for Android. One project stays one page, whatever it runs on (decision 0019).
--
-- Every file value was read on 2026-12-31 with the FreeSail worker's own inspect code from the exact
-- file at its address, which is the developer's own release page or download server. Where GitHub
-- publishes a checksum, it matched. Processor types come from the file, its name or the program in it.
-- Files over the worker's 300 MB limit and installers that only download the real program are left out.
--
-- Files are hidden DRAFTS with scan_status 'pending'; the scanner takes one every ten minutes, and a
-- later migration publishes the clean ones. App Store pages have nothing to scan: they go live here.
-- Each was found on the developer's own site or README, because lookalikes exist.

-- ---- New projects

create temporary table new_apps on commit drop as
select * from (values
  ('5eed0001-0000-4000-8000-000000000147'::uuid, 'OBS Studio', 'OBS Project', 'https://github.com/obsproject/obs-studio', 'utilities', '{video,tools}'::text[], false, '/storage/v1/object/public/app-images/seed/obs.webp', 
   'Records your screen and streams live to services such as Twitch and YouTube. Mix windows, cameras, images and sound into scenes. Open source.'),
  ('5eed0001-0000-4000-8000-000000000148'::uuid, 'HandBrake', 'HandBrake Team', 'https://github.com/HandBrake/HandBrake', 'utilities', '{video,tools}'::text[], false, '/storage/v1/object/public/app-images/seed/handbrake.webp', 
   'Converts video files to modern formats, with presets for phones, TVs and the web. Open source.'),
  ('5eed0001-0000-4000-8000-000000000149'::uuid, 'Audacity', 'Audacity Team', 'https://github.com/audacity/audacity', 'music', '{music,tools}'::text[], false, '/storage/v1/object/public/app-images/seed/audacity.webp', 
   'Records and edits sound: cut, mix, clean up and add effects over several tracks. Open source.'),
  ('5eed0001-0000-4000-8000-000000000150'::uuid, 'ShareX', 'ShareX Team', 'https://github.com/ShareX/ShareX', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/sharex.webp', 
   'Takes screenshots and records the screen, then edits, saves or uploads them the way you set up. Open source.'),
  ('5eed0001-0000-4000-8000-000000000151'::uuid, 'KeePassXC', 'KeePassXC Team', 'https://github.com/keepassxreboot/keepassxc', 'privacy', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/keepassxc.webp', 
   'Password manager that keeps your logins in one encrypted file on your computer, without an account or cloud. Open source.'),
  ('5eed0001-0000-4000-8000-000000000152'::uuid, 'qBittorrent', 'The qBittorrent project', 'https://github.com/qbittorrent/qBittorrent', 'files', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/qbittorrent.webp', 
   'BitTorrent client without ads, with built-in search, RSS and remote control from a browser. Open source.'),
  ('5eed0001-0000-4000-8000-000000000153'::uuid, 'Notepad++', 'Don Ho', 'https://github.com/notepad-plus-plus/notepad-plus-plus', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/notepadpp.webp', 
   'Small, fast text and code editor with tabs, syntax colors and plugins. Open source.'),
  ('5eed0001-0000-4000-8000-000000000154'::uuid, 'RustDesk', 'RustDesk', 'https://github.com/rustdesk/rustdesk', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/rustdesk.webp', 
   'Control another computer from yours, for example to help someone. Works through RustDesk''s servers or your own. Open source. Never let someone you don''t know connect to your computer.'),
  ('5eed0001-0000-4000-8000-000000000155'::uuid, 'Sunshine', 'LizardByte', 'https://github.com/SunshineStream/Sunshine', 'games', '{games,tools}'::text[], false, '/storage/v1/object/public/app-images/seed/sunshine.webp', 
   'Streams the games on your computer to your TV, phone or another computer running Moonlight. Open source.'),
  ('5eed0001-0000-4000-8000-000000000156'::uuid, 'Flameshot', 'Flameshot', 'https://github.com/flameshot-org/flameshot', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/flameshot.webp', 
   'Takes screenshots and lets you draw arrows, boxes and text or blur parts before you save them. Open source.'),
  ('5eed0001-0000-4000-8000-000000000157'::uuid, 'Rufus', 'Pete Batard', 'https://github.com/pbatard/rufus', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/rufus.webp', 
   'Makes bootable USB sticks for installing Windows or Linux. It erases the stick you choose. Open source.'),
  ('5eed0001-0000-4000-8000-000000000158'::uuid, 'IINA', 'IINA', 'https://github.com/iina/iina', 'players', '{video,player}'::text[], false, '/storage/v1/object/public/app-images/seed/iina.webp', 
   'Video player made for the Mac, built on mpv. Plays almost any file, with subtitles, playlists and picture-in-picture. Open source.'),
  ('5eed0001-0000-4000-8000-000000000159'::uuid, 'Stats', 'exelban', 'https://github.com/exelban/stats', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/stats.webp', 
   'Shows processor, memory, disk, network, battery and temperature in the Mac''s menu bar. Open source.'),
  ('5eed0001-0000-4000-8000-000000000160'::uuid, 'MonitorControl', 'MonitorControl', 'https://github.com/MonitorControl/MonitorControl', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/monitorcontrol.webp', 
   'Changes the brightness and volume of external displays from your Mac, also with the keyboard. Open source.'),
  ('5eed0001-0000-4000-8000-000000000161'::uuid, 'Rectangle', 'Ryan Hanson', 'https://github.com/rxhanson/Rectangle', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/rectangle.webp', 
   'Moves and resizes windows on the Mac with keyboard shortcuts or by dragging them to an edge. Open source.'),
  ('5eed0001-0000-4000-8000-000000000162'::uuid, 'Maccy', 'Alex Rodionov', 'https://github.com/p0deje/Maccy', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/maccy.webp', 
   'Remembers what you copied on the Mac, so you can search it and paste it again. Open source.'),
  ('5eed0001-0000-4000-8000-000000000163'::uuid, 'Zen Browser', 'Zen Browser', 'https://github.com/zen-browser/desktop', 'browsers', '{browser}'::text[], false, '/storage/v1/object/public/app-images/seed/zen.webp', 
   'Web browser based on Firefox, with tabs at the side, workspaces and split view. Open source.'),
  ('5eed0001-0000-4000-8000-000000000164'::uuid, 'Zed', 'Zed Industries', 'https://github.com/zed-industries/zed', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/zed.webp', 
   'Fast code editor for working alone or together, with optional AI features that need an account. Open source.'),
  ('5eed0001-0000-4000-8000-000000000165'::uuid, 'VSCodium', 'VSCodium', 'https://github.com/VSCodium/vscodium', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/vscodium.webp', 
   'Visual Studio Code built from its open source code, without Microsoft''s branding and usage tracking.'),
  ('5eed0001-0000-4000-8000-000000000166'::uuid, '7-Zip', 'Igor Pavlov', 'https://github.com/ip7z/7zip', 'files', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/7zip.webp', 
   'Opens and makes compressed files such as 7z and zip, and opens many others such as rar and iso. Open source.'),
  ('5eed0001-0000-4000-8000-000000000167'::uuid, 'UniGetUI', 'Devolutions', 'https://github.com/Devolutions/UniGetUI', 'app_stores', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/unigetui.webp', 
   'Finds, installs and updates Windows programs from WinGet, Scoop, Chocolatey and others in one window. Open source.'),
  ('5eed0001-0000-4000-8000-000000000168'::uuid, 'Heroic Games Launcher', 'Heroic Games Launcher', 'https://github.com/Heroic-Games-Launcher/HeroicGamesLauncher', 'games', '{games,launcher}'::text[], true, '/storage/v1/object/public/app-images/seed/heroic.webp', 
   'Installs and starts your games from Epic Games, GOG and Amazon in one place. Needs an account with those stores. Open source.'),
  ('5eed0001-0000-4000-8000-000000000169'::uuid, 'Prism Launcher', 'Prism Launcher', 'https://github.com/PrismLauncher/PrismLauncher', 'games', '{games,launcher}'::text[], true, '/storage/v1/object/public/app-images/seed/prism.webp', 
   'Launcher for Minecraft: Java Edition that keeps several installations with their own mods apart. Needs a Microsoft account that owns the game. Open source.'),
  ('5eed0001-0000-4000-8000-000000000170'::uuid, 'Anki', 'Ankitects', 'https://github.com/ankitects/anki', 'everyday', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/anki.webp', 
   'Flashcards that come back just before you''d forget them. Make your own or use shared decks. AnkiDroid is its companion for Android. Open source.'),
  ('5eed0001-0000-4000-8000-000000000171'::uuid, 'balenaEtcher', 'balena', 'https://github.com/balena-io/etcher', 'utilities', '{tools}'::text[], false, '/storage/v1/object/public/app-images/seed/etcher.webp', 
   'Writes system images to SD cards and USB sticks and checks the result. It erases the one you choose. Open source.')
) as v (id, name, developer_name, source_url, category, tags, needs_account, icon_url, description);

delete from new_apps n using public.apps a where private.link_key(a.source_url) = private.link_key(n.source_url);
insert into public.apps
  (id, name, description, tags, developer_name, status, source_type, source_url, icon_url, category, open_source, price, needs_account)
select id, name, description, tags, developer_name, 'draft', 'github', source_url, icon_url, category, true, 'free', needs_account
from new_apps;
select public.allocate_short_code('app', n.id) from new_apps n order by n.id;

-- ---- Files

create temporary table new_files on commit drop as
select * from (values
  (null, 'org.localsend.localsend_app', 'windows', 'https://github.com/localsend/localsend/releases/download/v1.19.1/LocalSend-1.19.1-windows-x86-64.exe', '1.19.1', 'x64', 'exe', '3769facc20090100b40b68836d8dee24fb4a7d5321124af6aad2281f483df98a', 19942288),
  (null, 'org.localsend.localsend_app', 'macos', 'https://github.com/localsend/localsend/releases/download/v1.19.1/LocalSend-1.19.1.dmg', '1.19.1', 'universal', 'dmg', '92e70bef9a521623de8e2575fe2f2092e72e72fa7c5482b8b4db3ce6a6649b8c', 52946666),
  (null, 'org.localsend.localsend_app', 'linux', 'https://github.com/localsend/localsend/releases/download/v1.19.1/LocalSend-1.19.1-linux-x86-64.AppImage', '1.19.1', 'x64', 'appimage', '4759ffbe0e6bfe126ff27025b151a803333ed05afe97a9407b5457812a6800ff', 61809856),
  (null, 'org.localsend.localsend_app', 'linux', 'https://github.com/localsend/localsend/releases/download/v1.19.1/LocalSend-1.19.1-linux-x86-64.deb', '1.19.1', 'x64', 'deb', '18b5973b332144b75470f1a28d51321da33ba698e286211226fe5278a0181ef8', 24667436),
  (null, 'net.cozic.joplin', 'macos', 'https://github.com/laurent22/joplin/releases/download/v3.7.27/Joplin-3.7.27-arm64.DMG', '3.7.27', 'arm64', 'dmg', '0691a898fe0e4642121136a147d58ac3269acc493cf332968726a88dc4cf16ee', 212073622),
  (null, 'net.cozic.joplin', 'macos', 'https://github.com/laurent22/joplin/releases/download/v3.7.27/Joplin-3.7.27.dmg', '3.7.27', 'x64', 'dmg', 'fe03293923fbb1bac883e5977ce5103cf55af549fa33b1acdb6de0e4dc59f8d0', 209112357),
  (null, 'net.cozic.joplin', 'linux', 'https://github.com/laurent22/joplin/releases/download/v3.7.27/Joplin-3.7.27.AppImage', '3.7.27', 'x64', 'appimage', 'c015ff90600864ce4498b2a56166a86fbfef1afc5b4e7f0e294f1c9cefc89b57', 207403448),
  (null, 'net.cozic.joplin', 'linux', 'https://github.com/laurent22/joplin/releases/download/v3.7.27/Joplin-3.7.27.deb', '3.7.27', 'x64', 'deb', '10738ea27c45ab2fb5d5ddb9ce7bfbc548f95b735dfa85476f6c3a4bd6419a8b', 167774980),
  (null, 'md.obsidian', 'linux', 'https://github.com/obsidianmd/obsidian-releases/releases/download/v1.16.2/Obsidian-1.16.2.AppImage', '1.16.2', 'x64', 'appimage', 'f864abc0c82497b1487ba764f1b5332beb1673cd37ceb76c948f4d71fc73b8b5', 134831776),
  (null, 'md.obsidian', 'macos', 'https://github.com/obsidianmd/obsidian-releases/releases/download/v1.16.2/Obsidian-1.16.2.dmg', '1.16.2', 'universal', 'dmg', 'fbe15c03e21526a54c8a770de4abbb3fa8b9771bdb8db5a6084c6b0ec50ec81c', 234372692),
  (null, 'md.obsidian', 'windows', 'https://github.com/obsidianmd/obsidian-releases/releases/download/v1.16.2/Obsidian-1.16.2.exe', '1.16.2', 'x64', 'exe', '7091e2cbb364120d9a217a63c9eb95e09998d19cd888d1a5dced8b6f461d7f4c', 250394528),
  (null, 'md.obsidian', 'linux', 'https://github.com/obsidianmd/obsidian-releases/releases/download/v1.16.2/obsidian_1.16.2_amd64.deb', '1.16.2', 'x64', 'deb', 'e9423adc37eda5fd60abb335a4c3b5e008c204ec90dfb59b7ab68dc557bcaeaf', 107992072),
  (null, 'com.brave.browser', 'windows', 'https://github.com/brave/brave-browser/releases/download/v1.101.68/BraveBrowserStandaloneSetup.exe', '1.101.68', 'x64', 'exe', '9fe16c1b7b2b79555cf063bb63e21279860e68bb1325a0be560b36d38c983549', 175736160),
  (null, 'com.brave.browser', 'macos', 'https://github.com/brave/brave-browser/releases/download/v1.101.68/Brave-Browser-arm64.dmg', '1.101.68', 'arm64', 'dmg', '3adb7cb9cf76eb9c4083a8eb763267db2f56bc07709fa9fc0223cec6186d8da9', 258519506),
  (null, 'com.brave.browser', 'macos', 'https://github.com/brave/brave-browser/releases/download/v1.101.68/Brave-Browser-x64.dmg', '1.101.68', 'x64', 'dmg', 'e57cb8ed8c843e3f82bc98dc0d0567bed0562e6452c1d86a98e46a8059ed30f2', 278606635),
  (null, 'com.brave.browser', 'linux', 'https://github.com/brave/brave-browser/releases/download/v1.101.68/brave-browser_1.101.68_amd64.deb', '1.101.68', 'x64', 'deb', 'b42cd44a50005c4bae9779ce6376051336722da3de0672fb5260d9c472a0cb25', 160326596),
  (null, 'com.limelight', 'windows', 'https://github.com/moonlight-stream/moonlight-qt/releases/download/v6.2.0/MoonlightSetup-6.2.0.exe', '6.2.0', 'x64', 'exe', 'ee2a1b56ec83010f4f8a275bb71892a7dc7a3bc874dfaebe706b74d5d10831bd', 55920336),
  (null, 'com.limelight', 'macos', 'https://github.com/moonlight-stream/moonlight-qt/releases/download/v6.2.0/Moonlight-6.2.0.dmg', '6.2.0', 'universal', 'dmg', '43617e5210d53968fcfb4a46526d1625a9056c6fe97e731673c31193dae776fc', 78299984),
  (null, 'com.limelight', 'linux', 'https://github.com/moonlight-stream/moonlight-qt/releases/download/v6.2.0/Moonlight-6.2.0-x86_64.AppImage', '6.2.0', 'x64', 'appimage', '787b0dcbd42ae90620e76fb8d77d7c441ba6473a91c2d7fc3a0fc2466f992437', 54032888),
  (null, 'com.x8bit.bitwarden', 'linux', 'https://github.com/bitwarden/clients/releases/download/desktop-v2026.11.2/bit-Bitwarden-2026.11.2-amd64.deb', '2026.11.2', 'x64', 'deb', '8b74ca4a30f2e2c0def160140484bd674179e9fcaca59c4c1bd6e36d9bce814d', 130621432),
  (null, 'com.x8bit.bitwarden', 'macos', 'https://github.com/bitwarden/clients/releases/download/desktop-v2026.11.2/bit-Bitwarden-2026.11.2-universal.dmg', '2026.11.2', 'universal', 'dmg', '80cef91d20762d4454a90f576b3b176b92429d6b580b6f8816899689f6dea1c5', 311507943),
  (null, 'com.x8bit.bitwarden', 'linux', 'https://github.com/bitwarden/clients/releases/download/desktop-v2026.11.2/bit-Bitwarden-2026.11.2-x86_64.AppImage', '2026.11.2', 'x64', 'appimage', '55cca1ae2de34e50037fecb7baf94de43e7aaf7409fb715cc944b7850fb43e78', 164800909),
  (null, 'app.hiddify.com', 'windows', 'https://github.com/hiddify/hiddify-app/releases/download/v5.9.15/Hiddify-Windows-Setup-x64.exe', '5.9.15', 'x64', 'exe', '817bf87f2d0c268f4b5c1169784ac19c5acd60d59a006e928a8c44b685997164', 51208848),
  (null, 'app.hiddify.com', 'macos', 'https://github.com/hiddify/hiddify-app/releases/download/v5.9.15/Hiddify-MacOS.dmg', '5.9.15', 'universal', 'dmg', '5d095a63af1130535f3f2dc50342242df2c2ea5bc153151c8ef79923cc6cbd3f', 125188029),
  (null, 'app.hiddify.com', 'linux', 'https://github.com/hiddify/hiddify-app/releases/download/v5.9.15/Hiddify-Debian-x64.deb', '5.9.15', 'x64', 'deb', 'f90762994b274e0b51c871739f4b6bc8ea7cda3139f897efc49e101fc5c00d77', 57827856),
  (null, 'app.hiddify.com', 'linux', 'https://github.com/hiddify/hiddify-app/releases/download/v5.9.15/Hiddify-Linux-x64.AppImage', '5.9.15', 'x64', 'appimage', '07e6565e8479a6789ca6456924a91ce886e7167f83864f0ba20bc328e9b6e4cb', 73644536),
  (null, 'org.amnezia.vpn', 'macos', 'https://github.com/amnezia-vpn/amnezia-client/releases/download/5.1.1.10/AmneziaVPN_5.1.1.10_macos_x64.pkg', '5.1.1.10', 'x64', 'pkg', 'fb68f3818ee32ceb8a8d83988cbbd86a063e55bb93fbbc81cc67cfb28be5d2bb', 116501830),
  (null, 'org.amnezia.vpn', 'windows', 'https://github.com/amnezia-vpn/amnezia-client/releases/download/5.1.1.10/AmneziaVPN_5.1.1.10_windows_x64.exe', '5.1.1.10', 'x64', 'exe', '58ecdebd470cf74b5db081d18f0ab310d618b17f6defb55ce07804493c129d19', 116049160),
  (null, 'org.azahar_emu.azahar', 'windows', 'https://github.com/azahar-emu/azahar/releases/download/2127.1.1/azahar-windows-msvc-2127.1.1-installer.exe', '2127.1.1', 'x64', 'exe', 'f4532120cddd4197b243e3c69d82eac50f93ce200344f3b4803b0351e425d6a5', 38894426),
  (null, 'org.azahar_emu.azahar', 'macos', 'https://github.com/azahar-emu/azahar/releases/download/2127.1.1/azahar-macos-universal-2127.1.1.zip', '2127.1.1', 'universal', 'zip', 'a23434a62f920db9616c3b88c1ab61d00a1dfd12743491215fc2152b93310aa0', 129482366),
  (null, 'org.azahar_emu.azahar', 'linux', 'https://github.com/azahar-emu/azahar/releases/download/2127.1.1/azahar.AppImage', '2127.1.1', 'x64', 'appimage', '0338235f2391744ec4ce11b624e5d4b1ff59b344175f91d5e7d7c2c65fd59641', 135600632),
  (null, 'com.unciv.app', 'windows', 'https://github.com/yairm210/Unciv/releases/download/5.0.11/Unciv.msi', '5.0.11', 'x64', 'msi', '273aa79459eee6f8ede00655c2d3d4eaca4267a240b3bef328e132fafaa7a92c', 90640602),
  (null, 'com.unciv.app', 'linux', 'https://github.com/yairm210/Unciv/releases/download/5.0.11/Unciv-Linux64.zip', '5.0.11', 'x64', 'zip', '06729cac8712d555fefd47fab0573e441b898d8d4cc0cf78ed1f6cabe138b87b', 109334653),
  (null, 'com.agateau.tinywheels.android', 'linux', 'https://github.com/agateau/pixelwheels/releases/download/1.0.1/pixelwheels-1.0.1-linux64.zip', '1.0.1', 'x64', 'zip', '48c4783b7cdb4db87da8b13e00dbdddabd51287e37e326388a8d504a1f3c6dde', 83794592),
  (null, 'com.agateau.tinywheels.android', 'macos', 'https://github.com/agateau/pixelwheels/releases/download/1.0.1/pixelwheels-1.0.1-mac.zip', '1.0.1', 'x64', 'zip', '239b741bbbd4baf70ba55172f677fc8fabc9d50e03d894420a6677b0c1f9b861', 80768025),
  (null, 'com.agateau.tinywheels.android', 'windows', 'https://github.com/agateau/pixelwheels/releases/download/1.0.1/pixelwheels-1.0.1-windows64.zip', '1.0.1', 'x64', 'zip', '7a87920415d95baab9993425b80adbb1ae793c697048045d169cdee4156aadf8', 79262554),
  (null, 'nl.jknaapen.fladder', 'windows', 'https://github.com/DonutWare/Fladder/releases/download/v0.12.1/Fladder-Windows-0.12.1-Setup.exe', '0.12.1', 'x64', 'exe', '5b219386145b06e6a3bc6755e99bebc9e3e8bd900a4c01ee8b97a6ddceafa081', 66457810),
  (null, 'nl.jknaapen.fladder', 'macos', 'https://github.com/DonutWare/Fladder/releases/download/v0.12.1/Fladder-macOS-0.12.1.dmg', '0.12.1', 'universal', 'dmg', '468f095d5e12c0950766f478df789207cade4ab62db3f005b2bcd448a7920f8e', 78188123),
  (null, 'nl.jknaapen.fladder', 'linux', 'https://github.com/DonutWare/Fladder/releases/download/v0.12.1/Fladder-Linux-0.12.1.AppImage', '0.12.1', 'x64', 'appimage', 'f6a40ea276e1c3e843cb49eab1f840d72534d9fb217859e17148b95b10f7b134', 30512320),
  (null, 'nl.jknaapen.fladder', 'linux', 'https://github.com/DonutWare/Fladder/releases/download/v0.12.1/Fladder-Linux-0.12.1.flatpak', '0.12.1', 'x64', 'flatpak', '01fef7d86ed619535160a7490069d6ad6b536e6c7671953992bf3af8e0f4fdb4', 29921568),
  (null, 'org.moonfin.androidtv', 'windows', 'https://github.com/Moonfin-Client/Moonfin-Core/releases/download/3.2.0/Moonfin_Windows_v3.2.0.exe', '3.2.0', 'x64', 'exe', '85b39f6c57c0c6034196052bcfb1a703a6429a7bb5e657d6f168d7abe9c892ec', 87195128),
  (null, 'org.moonfin.androidtv', 'macos', 'https://github.com/Moonfin-Client/Moonfin-Core/releases/download/3.2.0/Moonfin_macOS_v3.2.0.dmg', '3.2.0', 'universal', 'dmg', '55ade681683d026ff4801d80b9146efde77a940dfa1f43875276186203b0413e', 182178859),
  (null, 'org.moonfin.androidtv', 'linux', 'https://github.com/Moonfin-Client/Moonfin-Core/releases/download/3.2.0/Moonfin_Linux_v3.2.0.AppImage', '3.2.0', 'x64', 'appimage', 'd496c6fd7bb846325337dd1d39d83773686964341779d5ed7cd8219d08fe7cc9', 185424376),
  (null, 'org.moonfin.androidtv', 'linux', 'https://github.com/Moonfin-Client/Moonfin-Core/releases/download/3.2.0/Moonfin_Linux_v3.2.0.deb', '3.2.0', 'x64', 'deb', '62d8823441300566aedf1ecdf4c5b80bceb42794143e976d4b5ca59e42d3aeec', 160061326),
  (null, 'com.nextcloud.client', 'windows', 'https://github.com/nextcloud-releases/desktop/releases/download/v35.0.7/Nextcloud-35.0.7-x64.msi', '35.0.7', 'x64', 'msi', '8d564a7df534fa33912186603dd6e39c94614a1da21a33a125a83b12fcb55f6d', 63414272),
  (null, 'com.nextcloud.client', 'macos', 'https://github.com/nextcloud-releases/desktop/releases/download/v35.0.7/Nextcloud-35.0.7.pkg', '35.0.7', 'universal', 'pkg', '9ace8498adbdab7c7226b223f2d247203ce8001803fddbc9d63a3a4179f4c642', 157960954),
  (null, 'com.nextcloud.client', 'linux', 'https://github.com/nextcloud-releases/desktop/releases/download/v35.0.7/Nextcloud-35.0.7-x86_64.AppImage', '35.0.7', 'x64', 'appimage', 'a0534be99ab4d7c0166c73b9f0c764c572916908fd61055eccc0b1988b7c0c50', 63764984),
  (null, 'org.ppsspp.ppsspp', 'windows', 'https://github.com/hrydgard/ppsspp/releases/download/v2.0.2/PPSSPP-v2.0.2-Windows-x64.zip', '2.0.2', 'x64', 'zip', '2daea2ef643667d199978168d4a45d15dea50a37d0136a6f5283a68855250b0c', 20742586),
  (null, 'org.ppsspp.ppsspp', 'macos', 'https://github.com/hrydgard/ppsspp/releases/download/v2.0.2/PPSSPPSDL-macOS-v2.0.2.zip', '2.0.2', 'arm64', 'zip', 'c331e06f6560e897eab5b1bba860a6845f65df998df4e3e3a1acdbdb9912bba4', 30101724),
  (null, 'org.ppsspp.ppsspp', 'linux', 'https://github.com/hrydgard/ppsspp/releases/download/v2.0.2/PPSSPP-v2.0.2-anylinux-x86_64.AppImage', '2.0.2', 'x64', 'appimage', '39c8fbfa9f36794d92f674213e02c5c5ba3a3accab1cb72c6c7c1eb4f2887298', 61331557),
  (null, 'com.arn.scrobble', 'windows', 'https://github.com/kawaiiDango/pano-scrobbler/releases/download/448/pano-scrobbler-windows-x64.exe', '448', 'x64', 'exe', 'c3f0d6e5d6c91352cfa67557464b99e76bee94dfff9d10882a715af2276ec993', 43615329),
  (null, 'com.arn.scrobble', 'linux', 'https://github.com/kawaiiDango/pano-scrobbler/releases/download/448/pano-scrobbler-linux-x64.AppImage', '448', 'x64', 'appimage', '823bcc1156fd325d47cb8e125ebf0da78ad604627932e2a6ed02467179cf2e4c', 54589944),
  (null, 'com.arn.scrobble', 'linux', 'https://github.com/kawaiiDango/pano-scrobbler/releases/download/448/pano-scrobbler-linux-x64.deb', '448', 'x64', 'deb', 'd28984bb1c1376a49c76605c44b338fabd662b6972325f4e84a35609926079e5', 46155910),
  (null, 'io.ente.auth.independent', 'windows', 'https://github.com/ente/ente/releases/download/auth-v4.4.27/ente-auth-v4.4.27-installer.exe', '4.4.27', 'x64', 'exe', 'c1ee9f3afc58f5b7e97894e881a80c762f846e25e52c4a4e2179227ea0116b60', 31021840),
  (null, 'io.ente.auth.independent', 'macos', 'https://github.com/ente/ente/releases/download/auth-v4.4.27/ente-auth-v4.4.27.dmg', '4.4.27', 'universal', 'dmg', '9c05d588b612d697f50d5b54cce1677cfac3c38a9aa32910279f68cd81f6c718', 58891715),
  (null, 'io.ente.auth.independent', 'linux', 'https://github.com/ente/ente/releases/download/auth-v4.4.27/ente-auth-v4.4.27-x86_64.AppImage', '4.4.27', 'x64', 'appimage', '3e0d8518211944cb837f680153e4db28079399c85bbc6f26a0b4ea3771806b62', 38795768),
  (null, 'io.ente.auth.independent', 'linux', 'https://github.com/ente/ente/releases/download/auth-v4.4.27/ente-auth-v4.4.27-x86_64.deb', '4.4.27', 'x64', 'deb', '252800cc91404de982a00b6174a8f79da3380754c7aba482544329f4d90edde2', 21991602),
  ('5eed0001-0000-4000-8000-000000000147', null, 'macos', 'https://github.com/obsproject/obs-studio/releases/download/33.1.0/OBS-Studio-33.1.0-macOS-Apple.dmg', '33.1.0', 'arm64', 'dmg', 'c881f919b9f5e44f5021828828f519ee7d08f4a1b3bf86a42c5495f306aa33a2', 209749838),
  ('5eed0001-0000-4000-8000-000000000147', null, 'macos', 'https://github.com/obsproject/obs-studio/releases/download/33.1.0/OBS-Studio-33.1.0-macOS-Intel.dmg', '33.1.0', 'x64', 'dmg', '44f0ffbff2dab3c8f77360498943d6fcb7c608a9f501298dc10e55727794dfa3', 221952406),
  ('5eed0001-0000-4000-8000-000000000147', null, 'linux', 'https://github.com/obsproject/obs-studio/releases/download/33.1.0/OBS-Studio-33.1.0-Ubuntu-26.04-x86_64.deb', '33.1.0', 'x64', 'deb', '39f6de18a2729d8b38f4a61ca764091aadeb482b75d23c8b7922bc949e6f7b7a', 159574206),
  ('5eed0001-0000-4000-8000-000000000147', null, 'windows', 'https://github.com/obsproject/obs-studio/releases/download/33.1.0/OBS-Studio-33.1.0-Windows-x64-Installer.exe', '33.1.0', 'x64', 'exe', 'dd4ad6c5de5ed5ed0883d96b7eb537dae3184b99e873c8d705895b7530d1171d', 194166512),
  ('5eed0001-0000-4000-8000-000000000148', null, 'windows', 'https://github.com/HandBrake/HandBrake/releases/download/1.12.0/HandBrake-1.12.0-x86_64-Win_GUI.exe', '1.12.0', 'x64', 'exe', '11935f48c0b8414c8ff944e3e24e19783980493522a0853f70e44f2e8bfdca67', 26790128),
  ('5eed0001-0000-4000-8000-000000000148', null, 'linux', 'https://github.com/HandBrake/HandBrake/releases/download/1.12.0/HandBrake-1.12.0-x86_64.flatpak', '1.12.0', 'x64', 'flatpak', '8d3e562526c93a5cecb099a6cde0afacc74ce36264cb4b0ac9365842adcd691b', 33169880),
  ('5eed0001-0000-4000-8000-000000000148', null, 'macos', 'https://github.com/HandBrake/HandBrake/releases/download/1.12.0/HandBrake-1.12.0.dmg', '1.12.0', 'universal', 'dmg', '8d3de56b9a72146bb1804e53af56a97816509f98f478a520e8ea15499ed31309', 51164193),
  ('5eed0001-0000-4000-8000-000000000149', null, 'linux', 'https://github.com/audacity/audacity/releases/download/Audacity-4.0.2/audacity-linux-4.0.2-x86_64.AppImage', '4.0.2', 'x64', 'appimage', 'a5f8787aa13cdb500a60fc013403b986776876b960cca962bc6e7fff066172f3', 73726456),
  ('5eed0001-0000-4000-8000-000000000149', null, 'macos', 'https://github.com/audacity/audacity/releases/download/Audacity-4.0.2/audacity-macOS-4.0.2-universal.dmg', '4.0.2', 'universal', 'dmg', '73f1090b7dde6ff181c994af50dd927ea118cf9525b129133a2ae82e79a506a3', 91997209),
  ('5eed0001-0000-4000-8000-000000000149', null, 'windows', 'https://github.com/audacity/audacity/releases/download/Audacity-4.0.2/audacity-win-4.0.2-x86_64.msi', '4.0.2', 'x64', 'msi', 'ff6cad670befee96fee563056965fa5e17bfa8c7ea3aba10c461c18799409e22', 49823744),
  ('5eed0001-0000-4000-8000-000000000150', null, 'windows', 'https://github.com/ShareX/ShareX/releases/download/v22.5.0/ShareX-22.5.0-setup-x64.exe', '22.5.0', 'x64', 'exe', '0ac699fde6d29c53ec135864509a7b802fa2e9004484f34165095e5a744d4c0f', 168213936),
  ('5eed0001-0000-4000-8000-000000000151', null, 'macos', 'https://github.com/keepassxreboot/keepassxc/releases/download/2.8.0/KeePassXC-2.8.0-arm64.dmg', '2.8.0', 'arm64', 'dmg', '223d5c71ae6c11d48192c69fd582fd5f10047e91ebcebc014de33a42539b9519', 47298038),
  ('5eed0001-0000-4000-8000-000000000151', null, 'windows', 'https://github.com/keepassxreboot/keepassxc/releases/download/2.8.0/KeePassXC-2.8.0-x64.msi', '2.8.0', 'x64', 'msi', '4f105af5ba780428718c8be5614cf95deceed5cb3b474a9bd624c5df81cec6e5', 69419008),
  ('5eed0001-0000-4000-8000-000000000151', null, 'linux', 'https://github.com/keepassxreboot/keepassxc/releases/download/2.8.0/KeePassXC-2.8.0-x86_64.AppImage', '2.8.0', 'x64', 'appimage', 'b52889fd627ae7a1c609b91b2526ccd5d847ec6707ac6eb634553186dee4f705', 52062712),
  ('5eed0001-0000-4000-8000-000000000151', null, 'macos', 'https://github.com/keepassxreboot/keepassxc/releases/download/2.8.0/KeePassXC-2.8.0-x86_64.dmg', '2.8.0', 'x64', 'dmg', '002b805ede4d9755b554987b9c482fb8bab79ec01d18d1f70dbf3114e2f9469a', 49264037),
  ('5eed0001-0000-4000-8000-000000000152', null, 'macos', 'https://github.com/qbittorrent/qBittorrent/releases/download/release-5.3.2/qbittorrent-5.3.2.dmg', '5.3.2', 'universal', 'dmg', '67d6b55c8da4ded29212f490c17f172c311d4d263974bcaea23ddacf06a8ced6', 54241915),
  ('5eed0001-0000-4000-8000-000000000152', null, 'linux', 'https://github.com/qbittorrent/qBittorrent/releases/download/release-5.3.2/qbittorrent-5.3.2_x86_64.AppImage', '5.3.2', 'x64', 'appimage', '95ac2ee5c1b90a562fc240dcff1b65833ecb17e17451e4d30d192ff23f200bfd', 110655992),
  ('5eed0001-0000-4000-8000-000000000152', null, 'windows', 'https://github.com/qbittorrent/qBittorrent/releases/download/release-5.3.2/qbittorrent_5.3.2_x64_setup.exe', '5.3.2', 'x64', 'exe', 'be11da32eeaedba833c0c05a01f763f0528c41afd020addfdf0f5c9b8d2f0984', 50744180),
  ('5eed0001-0000-4000-8000-000000000153', null, 'windows', 'https://github.com/notepad-plus-plus/notepad-plus-plus/releases/download/v8.9.9.1/npp.8.9.9.1.Installer.x64.exe', '8.9.9.1', 'x64', 'exe', 'ce3267f5c4e7e42f847e00f4b20234da6150647203033cdde34a69593efc3152', 7048536),
  ('5eed0001-0000-4000-8000-000000000154', null, 'macos', 'https://github.com/rustdesk/rustdesk/releases/download/1.5.5/rustdesk-1.5.5-aarch64.dmg', '1.5.5', 'arm64', 'dmg', '9ba7e31579d205f8e45aa2701f476f0bd42800f816a98167adec51202c98eb0a', 31416044),
  ('5eed0001-0000-4000-8000-000000000154', null, 'linux', 'https://github.com/rustdesk/rustdesk/releases/download/1.5.5/rustdesk-1.5.5-x86_64.AppImage', '1.5.5', 'x64', 'appimage', '9ba9e4f84956ddbe72199876d2b14380eadef4c604a0e6d203367c0a91a46df3', 89164280),
  ('5eed0001-0000-4000-8000-000000000154', null, 'linux', 'https://github.com/rustdesk/rustdesk/releases/download/1.5.5/rustdesk-1.5.5-x86_64.deb', '1.5.5', 'x64', 'deb', '351ad84e10042e061170287ef5332c9fd8d2c8a41596441ea1fefbc452f4f26f', 25697372),
  ('5eed0001-0000-4000-8000-000000000154', null, 'macos', 'https://github.com/rustdesk/rustdesk/releases/download/1.5.5/rustdesk-1.5.5-x86_64.dmg', '1.5.5', 'x64', 'dmg', '394f9951c073bc5c6e26a99fe91da84f97287fb4ba933f626bd1afeb90a0120c', 38140478),
  ('5eed0001-0000-4000-8000-000000000154', null, 'windows', 'https://github.com/rustdesk/rustdesk/releases/download/1.5.5/rustdesk-1.5.5-x86_64.exe', '1.5.5', 'x64', 'exe', '24102101febd3cecd44a31b015c36221bb21bd5369a580435252b43353888cd9', 26389016),
  ('5eed0001-0000-4000-8000-000000000155', null, 'macos', 'https://github.com/SunshineStream/Sunshine/releases/download/v2026.914.233613/Sunshine-macOS-arm64.dmg', '2026.914.233613', 'arm64', 'dmg', '795f03a389c5726f9a7b15f501dc1ddf204b442cae565859ac83aae027a9e07c', 40375035),
  ('5eed0001-0000-4000-8000-000000000155', null, 'macos', 'https://github.com/SunshineStream/Sunshine/releases/download/v2026.914.233613/Sunshine-macOS-x86_64.dmg', '2026.914.233613', 'x64', 'dmg', '764b11674babac0cd838c2883359207a481c462f355ccbfd1ec91f6d44672101', 43417393),
  ('5eed0001-0000-4000-8000-000000000155', null, 'windows', 'https://github.com/SunshineStream/Sunshine/releases/download/v2026.914.233613/Sunshine-Windows-AMD64-installer.msi', '2026.914.233613', 'x64', 'msi', '1d7fed8beecd5889dc7ff14cf9f42d6d38f37c3066c13c6c2a5f4e91847e0ccf', 33710080),
  ('5eed0001-0000-4000-8000-000000000155', null, 'linux', 'https://github.com/SunshineStream/Sunshine/releases/download/v2026.914.233613/Sunshine_2026.914.233613_x86_64.AppImage', '2026.914.233613', 'x64', 'appimage', '6f80297a853bcf8cda114ff131b5c0a8c9a4d96a2a9c3dee1f04c39c54206846', 43883000),
  ('5eed0001-0000-4000-8000-000000000156', null, 'macos', 'https://github.com/flameshot-org/flameshot/releases/download/v15.0.0/Flameshot-15.0.0-macos-arm64.dmg', '15.0.0', 'arm64', 'dmg', 'ff2f63fb630992385a8738f45fb819051dd6a30ff87909a8e98bfbf21170df3d', 38997972),
  ('5eed0001-0000-4000-8000-000000000156', null, 'macos', 'https://github.com/flameshot-org/flameshot/releases/download/v15.0.0/Flameshot-15.0.0-macos-intel.dmg', '15.0.0', 'x64', 'dmg', 'bb3ba6c0f556c32051795d7007409e4d5ec2d810adb6c4e6e58498eeb1b51204', 43497495),
  ('5eed0001-0000-4000-8000-000000000156', null, 'windows', 'https://github.com/flameshot-org/flameshot/releases/download/v15.0.0/Flameshot-15.0.0-win64.msi', '15.0.0', 'x64', 'msi', '69b8245ab4cb060e70716f493a7b2319e0421649d3e1b194a1b81503f3199a2d', 19062784),
  ('5eed0001-0000-4000-8000-000000000156', null, 'linux', 'https://github.com/flameshot-org/flameshot/releases/download/v15.0.0/Flameshot-15.0.0.x86_64.AppImage', '15.0.0', 'x64', 'appimage', 'd84d44e5394ca3949d067b11bb2d94fafb6df51120e020598418ca1cc3ec3de2', 58296824),
  ('5eed0001-0000-4000-8000-000000000157', null, 'windows', 'https://github.com/pbatard/rufus/releases/download/v4.16/rufus-4.16.exe', '4.16', 'x64', 'exe', '8351a56c134aa6dd26a930d702cc3fd57f11ef90b17e55a8de960d5a73d46cfc', 1985016),
  ('5eed0001-0000-4000-8000-000000000158', null, 'macos', 'https://github.com/iina/iina/releases/download/v1.5.2/IINA.v1.5.2.dmg', '1.5.2', 'universal', 'dmg', '59f72c0ce3d70f929ced4e4343124705db55fb2aa1acf46d7c8dd1e5b7134b17', 112444318),
  ('5eed0001-0000-4000-8000-000000000159', null, 'macos', 'https://github.com/exelban/stats/releases/download/v3.1.6/Stats.dmg', '3.1.6', 'universal', 'dmg', 'a6de60051f0d17b01f270c7813c9f2e79942e1dbf272b67c7a2504ba5dfd7026', 9013507),
  ('5eed0001-0000-4000-8000-000000000160', null, 'macos', 'https://github.com/MonitorControl/MonitorControl/releases/download/v4.4.0/MonitorControl.4.4.0.dmg', '4.4.0', 'universal', 'dmg', 'e058da598b92f6ca674f4398c0b6fa49b3b5567ccfddccf6c6a5b23c5c625612', 20391423),
  ('5eed0001-0000-4000-8000-000000000161', null, 'macos', 'https://github.com/rxhanson/Rectangle/releases/download/v2.0.7/Rectangle2.0.7.dmg', '2.0.7', 'universal', 'dmg', 'b01cbc6308cbaa9130c80dd51e326abe404eda78e1485c5f090167270173827a', 5452788),
  ('5eed0001-0000-4000-8000-000000000162', null, 'macos', 'https://github.com/p0deje/Maccy/releases/download/2.8.0/Maccy.app.zip', '2.8.0', 'universal', 'zip', 'e684e1ce0c60d7cffd3a2b182dc37bd7e88c29967a64a431a2c71be65b1d27e0', 5288775),
  ('5eed0001-0000-4000-8000-000000000163', null, 'windows', 'https://github.com/zen-browser/desktop/releases/download/1.28b/zen.installer.exe', '1.28b', 'x64', 'exe', '5f29eb21ebc749bda9d576b6dc0145c1218dab2ce83c2410ac7c06fff45c2f17', 121100872),
  ('5eed0001-0000-4000-8000-000000000163', null, 'macos', 'https://github.com/zen-browser/desktop/releases/download/1.28b/zen.macos-universal.dmg', '1.28b', 'universal', 'dmg', '16a9a3919fc8c57df82044066099a216dc8d27662caeec238f977e8c39810958', 244772924),
  ('5eed0001-0000-4000-8000-000000000163', null, 'linux', 'https://github.com/zen-browser/desktop/releases/download/1.28b/zen-x86_64.AppImage', '1.28b', 'x64', 'appimage', '086eb590a4baac086b65cf93e572acccfc877fc3eec4ecc9255bff5458a01f33', 151627904),
  ('5eed0001-0000-4000-8000-000000000164', null, 'macos', 'https://github.com/zed-industries/zed/releases/download/v1.33.0/Zed-aarch64.dmg', '1.33.0', 'arm64', 'dmg', '5d80497d046a802b9b9f418a35a3ff6ff31ccb691bcbba4328a8f0168e626938', 96082832),
  ('5eed0001-0000-4000-8000-000000000164', null, 'macos', 'https://github.com/zed-industries/zed/releases/download/v1.33.0/Zed-x86_64.dmg', '1.33.0', 'x64', 'dmg', '41f993a702f64ade9d17f717faa7ea9888b9586d5d35f493834937c889017695', 105911144),
  ('5eed0001-0000-4000-8000-000000000164', null, 'windows', 'https://github.com/zed-industries/zed/releases/download/v1.33.0/Zed-x86_64.exe', '1.33.0', 'x64', 'exe', '24dc5959b4b39de3e547176bd09c0fb8a2705e0cc66625f56eff54d775f395d5', 71222488),
  ('5eed0001-0000-4000-8000-000000000164', null, 'linux', 'https://github.com/zed-industries/zed/releases/download/v1.33.0/zed-linux-x86_64.tar.gz', '1.33.0', 'x64', 'tar.gz', '6faf1458d6b77315b9db8d1e5d2ce8d38bf0b0ed31b70d546abc040760da3eba', 99311926),
  ('5eed0001-0000-4000-8000-000000000165', null, 'windows', 'https://github.com/VSCodium/vscodium/releases/download/1.143.17232/VSCodiumSetup-x64-1.143.17232.exe', '1.143.17232', 'x64', 'exe', '012125ae30f70d1c2f6366ec8c47aa0e293f0e799b704c0eb3721089f69bbdca', 164378472),
  ('5eed0001-0000-4000-8000-000000000165', null, 'macos', 'https://github.com/VSCodium/vscodium/releases/download/1.143.17232/VSCodium.arm64.1.143.17232.dmg', '1.143.17232', 'arm64', 'dmg', 'da2d91385ae73594b13208bc9df20cf4d905a94f84796a33bb3e09162481e475', 206610884),
  ('5eed0001-0000-4000-8000-000000000165', null, 'macos', 'https://github.com/VSCodium/vscodium/releases/download/1.143.17232/VSCodium.x64.1.143.17232.dmg', '1.143.17232', 'x64', 'dmg', 'a9df6a0aa4c17b3ba3c0e71a329d473ab54d570a8254b813739b185264e02920', 213871511),
  ('5eed0001-0000-4000-8000-000000000165', null, 'linux', 'https://github.com/VSCodium/vscodium/releases/download/1.143.17232/codium_1.143.17232_amd64.deb', '1.143.17232', 'x64', 'deb', '988330df203f4d2dbfb9ee0052a0356a27af7c0a2a7ff606424c531ae4a7b538', 152019492),
  ('5eed0001-0000-4000-8000-000000000166', null, 'windows', 'https://github.com/ip7z/7zip/releases/download/26.07/7z2607-x64.exe', '26.07', 'x64', 'exe', '8e060d5a418d7f546bfe731676c8eccf7955f529f17b15a33bf4059200c37e49', 1662272),
  ('5eed0001-0000-4000-8000-000000000167', null, 'windows', 'https://github.com/Devolutions/UniGetUI/releases/download/v2027.1.0/UniGetUI.Installer.x64.exe', '2027.1.0', 'x64', 'exe', '4e5f6cf2eaebcef1dbf5ef397fd35472d57c23ba06fa08be1b23803cb5982e94', 42314384),
  ('5eed0001-0000-4000-8000-000000000168', null, 'linux', 'https://github.com/Heroic-Games-Launcher/HeroicGamesLauncher/releases/download/v2.22.4/Heroic-2.22.4-linux-amd64.deb', '2.22.4', 'x64', 'deb', '46aa36778f16d98a86823fc42fcb7ef47efab346ff19380165201aa373ebf70a', 127567920),
  ('5eed0001-0000-4000-8000-000000000168', null, 'linux', 'https://github.com/Heroic-Games-Launcher/HeroicGamesLauncher/releases/download/v2.22.4/Heroic-2.22.4-linux-x86_64.AppImage', '2.22.4', 'x64', 'appimage', '1664fc3c8e746325f049273272a0eae5a7f653bd3eb4534c2e2a26ef90086e99', 158632422),
  ('5eed0001-0000-4000-8000-000000000168', null, 'macos', 'https://github.com/Heroic-Games-Launcher/HeroicGamesLauncher/releases/download/v2.22.4/Heroic-2.22.4-macOS-arm64.dmg', '2.22.4', 'arm64', 'dmg', '29d5476a4bf1aea4dd3c907253a49ba3272223b420c5bac8c72995b36b57cd89', 169869962),
  ('5eed0001-0000-4000-8000-000000000168', null, 'macos', 'https://github.com/Heroic-Games-Launcher/HeroicGamesLauncher/releases/download/v2.22.4/Heroic-2.22.4-macOS-x64.dmg', '2.22.4', 'x64', 'dmg', '20f99a94ae49068c9a79f3f2ee79932fcf1d0bdc903e19e9a5a09d1683733c08', 176421205),
  ('5eed0001-0000-4000-8000-000000000168', null, 'windows', 'https://github.com/Heroic-Games-Launcher/HeroicGamesLauncher/releases/download/v2.22.4/Heroic-2.22.4-Setup-x64.exe', '2.22.4', 'x64', 'exe', 'a0e26e782cb0d7afa7be6469c1d2d5502fc3b559a82f84a7e7dde934879a6810', 154830152),
  ('5eed0001-0000-4000-8000-000000000169', null, 'linux', 'https://github.com/PrismLauncher/PrismLauncher/releases/download/12.0.0/PrismLauncher-Linux-x86_64.AppImage', '12.0.0', 'x64', 'appimage', '272c0a3278a8035dd3fcee9dc124783cc27d4c8b9f820684704034b0786b6863', 98427192),
  ('5eed0001-0000-4000-8000-000000000169', null, 'macos', 'https://github.com/PrismLauncher/PrismLauncher/releases/download/12.0.0/PrismLauncher-macOS-12.0.0.dmg', '12.0.0', 'universal', 'dmg', '63119db454dc06ecde41bcee519962e7c2d55d8befa5ab3198c7a8f29afe8181', 46164107),
  ('5eed0001-0000-4000-8000-000000000169', null, 'windows', 'https://github.com/PrismLauncher/PrismLauncher/releases/download/12.0.0/PrismLauncher-Windows-MSVC-Setup-12.0.0.exe', '12.0.0', 'x64', 'exe', '13ec8066b9ac3f05d6a9ed75dbc7614df9153d925a9e2dee2e2a7f9789eb32a1', 24189520),
  ('5eed0001-0000-4000-8000-000000000170', null, 'macos', 'https://github.com/ankitects/anki/releases/download/26.11/anki-26.11-mac-apple.dmg', '26.11', 'arm64', 'dmg', '961b20790f26f1f82bd33fb8250071dd9ed4b718bbf110a45c7163a2996cdda0', 219744056),
  ('5eed0001-0000-4000-8000-000000000170', null, 'macos', 'https://github.com/ankitects/anki/releases/download/26.11/anki-26.11-mac-intel.dmg', '26.11', 'x64', 'dmg', 'eea84c40d4c6067fcec29830d45f2c9524b2214e520c982994c5e1e79b08e553', 238065562),
  ('5eed0001-0000-4000-8000-000000000170', null, 'windows', 'https://github.com/ankitects/anki/releases/download/26.11/anki-26.11-win-x64.msi', '26.11', 'x64', 'msi', '198418d3356e232533d7bb80c3881fb1b82c20bffc1abe26afcadc17eb5f08d8', 202170368),
  ('5eed0001-0000-4000-8000-000000000171', null, 'macos', 'https://github.com/balena-io/etcher/releases/download/v2.1.12/Etcher-2.1.12-arm64.dmg', '2.1.12', 'arm64', 'dmg', '93e01f2fc970e8f6d6fd3a5eded7c3e3bf102a31514476868a9dd72113691ebf', 201357364),
  ('5eed0001-0000-4000-8000-000000000171', null, 'macos', 'https://github.com/balena-io/etcher/releases/download/v2.1.12/Etcher-2.1.12-x64.dmg', '2.1.12', 'x64', 'dmg', 'f3b5c747450109a90482262349600f92196f9961f8f1554ca0112e8697caf043', 210903344),
  ('5eed0001-0000-4000-8000-000000000171', null, 'windows', 'https://github.com/balena-io/etcher/releases/download/v2.1.12/Etcher-2.1.12.Setup.exe', '2.1.12', 'x64', 'exe', '6d05593b1b08ae886ff85c4bb70db494d7c628538b18aecd54a436fcb19c078e', 273744536),
  ('5eed0001-0000-4000-8000-000000000171', null, 'linux', 'https://github.com/balena-io/etcher/releases/download/v2.1.12/balena-etcher_2.1.12_amd64.deb', '2.1.12', 'x64', 'deb', '1210dd4c708746e1760575f0c65cfa600bc435a759471165eda8c36e308b4629', 149878298),
  (null, 'org.mozilla.firefox', 'windows', 'https://ftp.mozilla.org/pub/firefox/releases/162.0.2/win64/en-US/Firefox%20Setup%20162.0.2.exe', '162.0.2', 'x64', 'exe', '5c5920bc40f1bc130adfefa1a97ccf39153f9fac7ebcacbb40788f605a7d7b93', 97443160),
  (null, 'org.mozilla.firefox', 'macos', 'https://ftp.mozilla.org/pub/firefox/releases/162.0.2/mac/en-US/Firefox%20162.0.2.dmg', '162.0.2', 'universal', 'dmg', 'ee89a010cdb8febbc9883fa48b690f5c301971a0ea40050920242a50bacb62e6', 168844096),
  (null, 'org.mozilla.firefox', 'linux', 'https://ftp.mozilla.org/pub/firefox/releases/162.0.2/linux-x86_64/en-US/firefox-162.0.2.deb', '162.0.2', 'x64', 'deb', '529cda560bc027c9f34ce4a42f34c277cff07a19d5fc5d5ed604d827f0212061', 95748762),
  (null, 'net.thunderbird.android', 'windows', 'https://ftp.mozilla.org/pub/thunderbird/releases/162.0/win64/en-US/Thunderbird%20Setup%20162.0.exe', '162.0', 'x64', 'exe', '11fb2870b6709bc25ed8042d05f1eaf66d918cf3cc305bb672d421b7b9e65264', 90004424),
  (null, 'net.thunderbird.android', 'macos', 'https://ftp.mozilla.org/pub/thunderbird/releases/162.0/mac/en-US/Thunderbird%20162.0.dmg', '162.0', 'universal', 'dmg', '99a10e67ac44332e05f3a199965e1fc05e07b9584a251bc75b55b1c2b2a38832', 167781190),
  (null, 'net.thunderbird.android', 'linux', 'https://ftp.mozilla.org/pub/thunderbird/releases/162.0/linux-x86_64/en-US/thunderbird-162.0.deb', '162.0', 'x64', 'deb', '19362d20a18c1ab9b91bac2a6eda7bba957848b9f8037a39bac603d595591201', 92324734),
  (null, 'org.videolan.vlc', 'windows', 'https://download.videolan.org/pub/videolan/vlc/3.0.24/win64/vlc-3.0.24-win64.exe', '3.0.24', 'x64', 'exe', 'd711e1e1fe52052748c39080c7dce63f6b7e4c315efedf1774a3f1957b782ff3', 46269360),
  (null, 'org.dolphinemu.dolphinemu', 'macos', 'https://dl.dolphin-emu.org/releases/2612/dolphin-2612-universal.dmg', '2612', 'universal', 'dmg', '04b2c9711ac2ff41a9b2043075d267fa6db603050966b93a3ff740df28de54f0', 50666959),
  (null, 'org.dolphinemu.dolphinemu', 'linux', 'https://dl.dolphin-emu.org/releases/2612/dolphin-2612-x64.AppImage', '2612', 'x64', 'appimage', 'ed4559203f9212cd9a265dd5cdec08219b8918f5b7fea75f9a32a67ac688bd01', 96770552),
  (null, 'org.dolphinemu.dolphinemu', 'linux', 'https://dl.dolphin-emu.org/releases/2612/dolphin-2612-x86_64.flatpak', '2612', 'x64', 'flatpak', 'e5a447e2dd97db22d264b96474112fb87401cbbecefe740a8cbe1070c8151472', 18778280),
  (null, 'org.scummvm.scummvm', 'windows', 'https://downloads.scummvm.org/frs/scummvm/2026.4.0/scummvm-2026.4.0-win32.exe', '2026.4.0', 'x86', 'exe', '0d1dd3a541e303a70850c86863047c2994912f7b3552a8df77bd63aa806c086b', 139966330),
  (null, 'org.scummvm.scummvm', 'macos', 'https://downloads.scummvm.org/frs/scummvm/2026.4.0/scummvm-2026.4.0-macosx.dmg', '2026.4.0', 'universal', 'dmg', '5614527fa57ffce14773c69923b96eeb7b1b135bcd96bfe74640ca341cad4598', 169280944),
  (null, 'org.scummvm.scummvm', 'linux', 'https://downloads.scummvm.org/frs/scummvm/2026.4.0/scummvm_2026.4.0-1_debian13_amd64.deb', '2026.4.0', 'x64', 'deb', '4295e960d62b65d627cea5a9288f192853a470553311016c41a7206cbb89da90', 132051484),
  (null, 'org.videolan.vlc', 'macos', 'https://download.videolan.org/pub/videolan/vlc/3.0.24/macosx/vlc-3.0.24-arm64.dmg', '3.0.24', 'arm64', 'dmg', '64a89d93cdd30b0e97131743e246373db82d6826ea882d265d46d74b136da2b7', 56960605),
  (null, 'org.videolan.vlc', 'macos', 'https://download.videolan.org/pub/videolan/vlc/3.0.24/macosx/vlc-3.0.24-intel64.dmg', '3.0.24', 'x64', 'dmg', '1ef6c903e2dc026d4e58ddf7b2a9ed0eb6f8caf80a9a9f46f96490340b962707', 63465193),
  (null, 'com.x8bit.bitwarden', 'windows', 'https://github.com/bitwarden/clients/releases/download/desktop-v2026.11.2/bit-Bitwarden-Portable-2026.11.2.exe', '2026.11.2', 'x86', 'exe', '59e21a8cc923d8ba5fae20724cdf8b12d1a2792cc53a03a02a7ffd6122237bcd', 258215600)
) as v (app_id, package_name, platform, url, version_name, arch, format, file_sha256, file_size);

insert into public.downloads (app_id, platform, kind, url, version_name, arch, format, file_sha256, file_size)
select a.id, f.platform::public.platform, 'file', f.url, f.version_name, f.arch, f.format, f.file_sha256, f.file_size::bigint
from new_files f
join public.apps a on a.owner_id is null
  and (a.id = f.app_id::uuid or (a.package_name = f.package_name and a.status = 'live'))
where not exists (select 1 from public.downloads d where d.app_id = a.id and d.file_sha256 = f.file_sha256);

-- ---- iPhone and iPad

create temporary table new_ios on commit drop as
select * from (values
  ('org.localsend.localsend_app', 'https://apps.apple.com/app/id1661733229'),
  ('net.cozic.joplin', 'https://apps.apple.com/app/id1315599797'),
  ('md.obsidian', 'https://apps.apple.com/app/id1557175442'),
  ('com.brave.browser', 'https://apps.apple.com/app/id1052879175'),
  ('com.limelight', 'https://apps.apple.com/app/id1000551566'),
  ('com.x8bit.bitwarden', 'https://apps.apple.com/app/id1137397744'),
  ('app.hiddify.com', 'https://apps.apple.com/app/id6596777532'),
  ('org.amnezia.vpn', 'https://apps.apple.com/app/id1600529900'),
  ('com.nextcloud.client', 'https://apps.apple.com/app/id1125420102'),
  ('org.videolan.vlc', 'https://apps.apple.com/app/id650377962'),
  ('org.mozilla.firefox', 'https://apps.apple.com/app/id989804926'),
  ('org.ppsspp.ppsspp', 'https://apps.apple.com/app/id6496972903'),
  ('io.ente.auth.independent', 'https://apps.apple.com/app/id6444121398'),
  ('app.alextran.immich', 'https://apps.apple.com/app/id1613945652'),
  ('io.homeassistant.companion.android', 'https://apps.apple.com/app/id1099568401'),
  ('org.joinmastodon.android', 'https://apps.apple.com/app/id1571998974'),
  ('app.organicmaps.web', 'https://apps.apple.com/app/id1567437057'),
  ('com.wireguard.android', 'https://apps.apple.com/app/id1441195209'),
  ('com.privateinternetaccess.android', 'https://apps.apple.com/app/id955626407'),
  ('com.surfshark.vpnclient.android', 'https://apps.apple.com/app/id1391782046'),
  ('com.fredrikburmester.streamyfin', 'https://apps.apple.com/app/id6593660679'),
  ('org.scummvm.scummvm', 'https://apps.apple.com/app/id6446184412'),
  ('org.moonfin.androidtv', 'https://apps.apple.com/app/id6761283970')
) as v (package_name, url);

insert into public.downloads (app_id, platform, kind, url, status)
select a.id, 'ios', 'store', i.url, 'live'
from new_ios i join public.apps a on a.package_name = i.package_name and a.status = 'live' and a.owner_id is null
where not exists (select 1 from public.downloads d where d.app_id = a.id and d.platform = 'ios');

-- ---- Descriptions that only fit a TV or Android
update public.apps a set description = v.description
from (values
  ('com.limelight', 'Stream games from your own gaming PC to your TV, phone or another computer over your home network. Open-source client for NVIDIA GameStream and Sunshine hosts, with controller support.'),
  ('io.homeassistant.companion.android', 'Official companion app for Home Assistant. Control your lights, climate, cameras and other smart home devices from your TV, phone or tablet.'),
  ('org.scummvm.scummvm', 'Play classic point-and-click adventure games. Several full games are free to download from scummvm.org; others need your own copy.'),
  ('org.amnezia.vpn', 'Open-source VPN client for servers you set up yourself (AmneziaWG, WireGuard, OpenVPN, XRay and more), or for the paid Amnezia Premium service. On Android it needs version 11 or newer.'),
  ('com.brave.browser', 'Web browser that blocks ads and trackers by default, with optional sync between your devices. The Android version is for 64-bit (arm64) devices.'),
  ('org.mozilla.firefox', 'Web browser from Mozilla with tracking protection, add-ons such as ad blockers, and optional sync between your devices. The Android version is for 64-bit (arm64) devices.'),
  ('com.fredrikburmester.streamyfin', 'Open-source Jellyfin client with a modern interface. Browse and play the movies and shows on your own Jellyfin server. The Android file is the TV build.')
) as v (package_name, description)
where a.package_name = v.package_name and a.owner_id is null;
