# Catalog candidates: 36 → 100 apps

Written 2026-12-12. The catalog has 36 apps (seed.sql + the two catalog migrations).
These are candidates for the next ~64. Every one must pass the same checks as the
existing 36 before it is listed:

1. Official source only (the developer's own site, GitHub/GitLab releases, or F-Droid/IzzyOnDroid
   build signed by the developer). Never a mirror or APK re-host site.
2. Worker `/inspect` on the exact APK: single signer, record package, cert, version, permissions.
3. **Leanback (TV) launcher entry required.** Drop the app if it has none.
4. VirusTotal scan clean (0 flags, or 1–2 minor flags reviewed by hand and noted).
5. Free to download (paid accounts/services are fine, paid APKs are not).
6. Description follows the content rules: no brand-name promises, no "free movies/TV".
7. Skip any package already listed.

Source pages below are starting points: resolve the current APK URL from each.
Pick the arm64 or universal APK when there's a choice (arm 32-bit only if nothing else).

Not included on purpose: streaming-aggregator apps (left to community posts, not seeded
by FreeSail), anything Play-only with no official APK, and
emulators/forks with legal problems (Yuzu/Ryujinx forks, DuckStation, NetherSX2).

## Video & players
| App | Package (expected) | Source |
|---|---|---|
| Stremio | com.stremio.one | https://www.stremio.com/downloads |
| Emby for Android TV | com.mb.android / tv.emby.embyatv | https://emby.media/download.html |
| Channels (DVR client) | com.getchannels.dvr.app | https://getchannels.com |
| Grayjay | com.futo.platformplayer | https://grayjay.app |
| Findroid | dev.jdtech.jellyfin | https://github.com/jarnedemeulemeester/findroid |

## Games & emulators
| App | Package (expected) | Source |
|---|---|---|
| RetroArch (64-bit) | com.retroarch.aarch64 | https://www.retroarch.com/?page=platforms |
| Flycast (Dreamcast) | com.flycast.emulator | https://github.com/flyinghead/flycast |
| Redream (Dreamcast) | io.recompiled.redream | https://redream.io/download |
| MAME4droid 2024 | com.seleuco.mame4d2024 | https://github.com/seleuco/MAME4droid-2024 |
| Pegasus Frontend | org.pegasus_frontend.android | https://pegasus-frontend.org |
| Azahar (3DS) | io.github.lime3ds.android / org.azahar_emu.azahar | https://github.com/azahar-emu/azahar |
| melonDS (DS) | me.magnum.melonds | https://github.com/rafaelvcaetano/melonDS-android |
| NooDS (DS/GBA) | com.hydra.noods | https://github.com/Hydr8gon/NooDS |
| Vita3K | org.vita3k.emulator | https://github.com/Vita3K/Vita3K-Android |
| Mupen64Plus AE (N64) | org.mupen64plusae.v3.alpha | https://github.com/mupen64plus-ae/mupen64plus-ae |
| Snes9x EX+ | com.explusalpha.Snes9xPlus | https://github.com/Rakashazi/emu-ex-plus-alpha |
| GBA.emu | com.explusalpha.GbaEmu | same repo |
| GBC.emu | com.explusalpha.GbcEmu | same repo |
| NES.emu | com.explusalpha.NesEmu | same repo |
| MD.emu (Genesis/Mega Drive) | com.explusalpha.MdEmu | same repo |
| NEO.emu (Neo Geo) | com.explusalpha.NeoEmu | same repo |
| PCE.emu (TurboGrafx) | com.explusalpha.PceEmu | same repo |
| Saturn.emu | com.explusalpha.SaturnEmu | same repo |
| MSX.emu | com.explusalpha.MsxEmu | same repo |
| C64.emu | com.explusalpha.C64Emu | same repo |
| NGP.emu (Neo Geo Pocket) | com.explusalpha.NgpEmu | same repo |
| Swan.emu (WonderSwan) | com.explusalpha.SwanEmu | same repo |
| Lynx.emu | com.explusalpha.LynxEmu | same repo |
| chiaki-ng (PlayStation Remote Play) | io.github.streetpea.chiaking | https://github.com/streetpea/chiaki-ng |
| XStreaming (Xbox streaming) | com.xstreaming | https://github.com/Geocld/XStreaming |
| Parsec | com.parsec.app | https://parsec.app/downloads |
| Mindustry | io.anuke.mindustry | https://github.com/Anuken/Mindustry |
| Luanti (formerly Minetest) | net.minetest.minetest | https://github.com/luanti-org/luanti |
| OpenRCT2 | io.openrct2 | https://github.com/OpenRCT2/OpenRCT2 |

## VPN & network
| App | Package (expected) | Source |
|---|---|---|
| Mullvad VPN | net.mullvad.mullvadvpn | https://mullvad.net/en/download/vpn/android |
| Tailscale | com.tailscale.ipn | https://pkgs.tailscale.com/stable/#android |
| Windscribe | com.windscribe.vpn | https://windscribe.com/download |
| Surfshark | com.surfshark.vpnclient.android | https://surfshark.com/download/android |
| NordVPN | com.nordvpn.android | https://nordvpn.com/download/android/ |
| ExpressVPN | com.expressvpn.vpn | https://www.expressvpn.com/vpn-download/vpn-android |
| Private Internet Access | com.privateinternetaccess.android | https://www.privateinternetaccess.com/download/android-vpn |
| IVPN | net.ivpn.client | https://github.com/ivpn/android-app |
| Blokada (ad blocker) | org.blokada.fem.fdroid | https://blokada.org |

## Launchers & home screen
| App | Package (expected) | Source |
|---|---|---|
| Wolf Launcher | com.wolf.firelauncher | developer site (verify) |
| TvOverlay (notifications/clock overlay) | com.tabdeveloper.tvoverlay | https://github.com/gugutab/TvOverlay |

## Tools & utilities
| App | Package (expected) | Source |
|---|---|---|
| X-plore File Manager | com.lonelycatgames.Xplore | https://www.lonelycatgames.com/apps/xplore |
| Total Commander | com.ghisler.android.TotalCommander | https://www.ghisler.com/android.htm |
| AnExplorer (files) | dev.dworks.apps.anexplorer | https://github.com/1hakr/AnExplorer |
| Aerial Dream (screensaver) | com.codingbuffalo.aerialdream | https://github.com/cachapa/AerialDream |
| Termux | com.termux | https://github.com/termux/termux-app |
| Syncthing-Fork | com.github.catfriend1.syncthingandroid | https://github.com/Catfriend1/syncthing-android |
| AnyDesk (remote access) | com.anydesk.anydeskandroid | https://anydesk.com/en/downloads/android |
| RustDesk (remote access) | com.carriez.flutter_hbb | https://github.com/rustdesk/rustdesk |

Total: 62 candidates. Expect some to fail the TV launcher check (most likely: Findroid,
Grayjay, Mindustry, Luanti, OpenRCT2, AnExplorer, Termux, Syncthing-Fork, Blokada, NooDS).
Packages marked "expected" must be confirmed by /inspect, not trusted from this list.

## IPTV players (added 2026-12-15)
Players that open a playlist the user brings are listed like any other player. Official
APK only: never a provider-branded build, a "premium unlocked" mod or an app with channels
built in. See `20261215002000_iptv_players_drafts.sql`.

| App | Package | Source | Status |
|---|---|---|---|
| TiviMate | ar.tvplayer.tv | https://tivimate.com/apk | draft, scan pending |
| M3U | com.m3u.smartphone | https://github.com/oxyroid/M3UAndroid | draft, scan pending |
| OTT Navigator | studio.scillarium.ottnavigator | none found | skipped: ottnavigator.app is a mod site |
| Perfect Player | com.niklabs.pp | none | skipped: niklabs.com is parked |
| StreamVault | com.streamvault.app | https://github.com/Davidona/StreamVault-IPTV | scanned clean 2026-12-22, published by `20261222005000_publish_streamvault.sql` |
| IPTV Smarters Pro | com.nst.iptvsmarterstvbox | whmcssmarters.com? | not checked: site blocks automated fetches; TROYPOINT copy is a MediaFire re-host |

## From the TROYPOINT Toolbox (2026-12-15)
Source list: troypoint.com/troypoint-toolboxbak. Only entries the Toolbox links to on the
developer's own domain, GitHub releases or F-Droid were considered, and APKs were taken from
there (latest official release where the Toolbox linked an old one).
See `20261215003000_toolbox_apps_drafts.sql`.

Added as drafts (scan pending): Surfshark, WAVEO, NexTv, Wiseplay, PiqoTV Player, ChillHub,
Leanback on Fire, TizenTube, Aurora Store, Launch on Boot, Monitor Dot, Projectivy Icon Pack.

Left out:
- Already listed: Kodi, Stremio, SmartTube, Projectivy Launcher, LTvLauncher, TiviMate, StreamVault.
- Re-hosted only (MediaFire, catbox, Dropbox, APKPure, appboxes, Aptoide user uploads):
  TROYPOINT Kodi fork, XCIPTV, Sparkle, IPTV Smarters Pro, Wolf/Sideload Launcher, Just Player,
  AMPlayer, Drama Live, Netflix and Prime Video APKs, LM/FireTV/Easy Fire tools, analiti MOD,
  APKPREEM, remote ADB shell, Set Orientation, VirusTotal, KM2 remote, Aptoide TV.
- No TV launcher entry: Premium TV Launcher, ReVanced Manager.
- APKTime: debug-signed, and a store for streaming aggregators.
- "App Cloner" from android.app-cloner.com (dev.app.cloosi, not the real com.applisto.appcloner)
  and App Virtualizer from the same signer style: impostor risk.
- Streaming aggregators (left to community posts, as above): Nuvio, DodoStream, STRMR,
  CloudStream, Stremize, ARVIO, RealStream, Lumera, Debrify, WuPlay, Syncler.
- PC tools (.exe/.dmg/.zip): adbLink, ADB and Fastboot++, Amlogic USB Burning Tool.

## Speed tests and SideCheck (2026-12-21)
See `20261222003000_sidecheck_neon_speed_drafts.sql`.

Added: SideCheck, Neon Speed (scanned clean 2026-12-22, published by `20261222004000_publish_sidecheck_neon_speed.sql`).

Left out:
- Speedtest by Ookla (org.zwanoo.android.speedtest): no official APK found, Google Play and mirrors only.
- Speedyt: Google Play only. Edge Speed (aashishvanand/speed-android): no release yet.
- FairSpeed, LibreSpeed: no TV launcher entry.
