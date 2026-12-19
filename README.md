<p align="center">
  <img src="docs/brand/freesail-tv-banner-640x360.png" alt="FreeSail" width="420">
</p>

# FreeSail

A community app store for Android TV and Google TV.

Anyone can post a sideloadable app (by APK link, GitHub repo or upload) and get a short numeric
code for it. People find apps on the TV by browsing, by the charts, or by typing the code
with the remote. Then they like the app, report whether it works on their TV, and install it.
Think of it as a better Downloader, with discovery and social proof.

FreeSail lists and installs apps. It never hosts, streams or links to media content.

## Get it on your TV

<img src="docs/qr-landing.svg" alt="QR code for gitzero-io.github.io/FreeSail" width="150" align="right">

**[Download FreeSail 0.8.4](https://github.com/gitzero-io/FreeSail/releases/latest/download/FreeSail.apk)**
(8.9 MB, Android TV / Google TV, Android 6.0 or newer)

With the **Downloader** app on your TV, enter the code **4644450** (or open
`https://gitzero-io.github.io/FreeSail/`). The download starts by itself; then choose **Install**. If your TV asks, allow Downloader to install
unknown apps. Release notes, the APK hash and the signing fingerprint are on the
[releases page](https://github.com/gitzero-io/FreeSail/releases).
Scan the QR code to open the [install page](https://gitzero-io.github.io/FreeSail/) on your phone.

On a computer or phone, browse the apps and post your own in the
**[web store](https://gitzero-io.github.io/FreeSail/store/)** (sign in with GitHub to post).
Installing always happens on the TV: every app has a short code to type in FreeSail.

<br clear="right">

> **Status:** the TV app is released and runs against the hosted backend: browse, like, report,
> install, and post apps from your phone or the web store (new posts are checked by a person
> before they go live). FreeSail keeps itself up to date from Settings. Apps can be shared with a
> QR code and a web page. Signing in on the TV comes later.
> The full product spec is in [`docs/SPEC.md`](docs/SPEC.md).

## Screenshots

| Home | Charts |
|------|-------------|
| ![Home: top app this week and the most liked row](docs/screenshots/1-home.png) | ![Charts with working status and a detail panel](docs/screenshots/2-leaderboard.png) |
| **App page** | **Enter code** |
| ![App page with install, screenshots and working reports](docs/screenshots/3-app-page.png) | ![Number pad for entering a short code](docs/screenshots/4-enter-code.png) |
| **Post an app** | **Settings** |
| ![Post an app: scan the QR code or type the 6-digit code on your phone](docs/screenshots/5-post-an-app.png) | ![Settings: updates, install permission and reset](docs/screenshots/6-settings.png) |
| ![Categories: video, music, games and more](docs/screenshots/7-categories.png) | ![One category: the Games apps](docs/screenshots/8-category-games.png) |

<sub>Taken on the Android TV emulator against the local stack. Like counts and "working"
reports are demo data; the apps, icons, versions and permissions are real.</sub>

## What works today

**TV app** (`tv-app/`, Kotlin + Compose for TV, Android 6.0+)
- Home (top app plus a "Most liked" row), Charts (this week / this month / all time / rising),
  Browse, Enter code (on-screen keypad or the remote's number keys), My apps.
- App page with a trust check: malware scan status, signer, sensitive permissions in plain language,
  and where the file comes from (for a tracked app, the source's kind and domain only).
- "Is it working?" reports from other people's TVs, with short notes written on a phone, likes, and
  one-press install. Every screenshot, with a full-screen viewer.
- Safe installs: the APK is downloaded and its SHA-256 must match the listing (otherwise it's
  deleted); then it goes through Android's own installer. "Update available" only appears when
  the version is newer *and* the signing certificate matches what's installed.
- First-run guide for Android's "Install unknown apps" permission. Everything works with a D-pad.

**Backend** (`backend/`, Supabase)
- Postgres schema with row-level security: apps, versions, posts, likes, reports, stacks,
  installs, shares, short codes.
- Short codes: 5-digit codes that look random, are never reused, and skip easy-to-confuse
  patterns like 11111 or 12345.
- Charts, "working %" from recent reports, rate limits, moderation functions.
- `ingest` Edge Function: validates a post, runs duplicate and look-alike checks, runs the
  content filter (it catches "free movies", channel-count claims, cracked apps and more, even
  when disguised with leetspeak, look-alike letters or extra spacing), stores the icon and
  banner, and creates a draft. The short code is assigned on confirm.
- Sharing: share log, per-user referral codes, "Top sharers".
- Sign in with GitHub (web only, through Supabase Auth).
- Daily active TVs: each TV sends a random id made only for this, once a day, with no account,
  IP or hardware id; kept 90 days, then only daily totals (docs/decisions/0006-active-devices.md).

**Web** (`landing/`, plain HTML/JS on GitHub Pages)
- `/`: the install page Downloader opens. `/store/`: the web store (Home, Charts, Browse,
  app pages, My posts). `/post/`: post an app, connected to a TV or signed in with GitHub.
  `/a/?c=<code>`: the share page an app's QR code opens.

**Worker** (`worker/`, Node in Docker)
- Downloads an APK safely: HTTPS only, private network addresses blocked (also after
  redirects), size limits. Reads the package name, version, signer and permissions with
  Google's `aapt2` and `apksigner`, and extracts the icon and banner.

## Repository layout

| Folder | What's in it |
|--------|--------------|
| [`tv-app/`](tv-app) | Android TV app. Open this folder in Android Studio. |
| [`backend/`](backend) | Supabase: SQL migrations, pgTAP tests, Edge Functions (Deno), seed data |
| [`worker/`](worker) | APK inspection worker (Docker) |
| [`web/`](web) | Phone companion, phase 2 (empty for now) |
| [`docs/`](docs) | [Spec](docs/SPEC.md), [decision records](docs/decisions), [screen designs](docs/designs), [brand](docs/brand) |

## Tests

```sh
cd backend && supabase test db                     # database: 246 pgTAP tests
cd backend/supabase/functions && deno test         # content filter, validation, GitHub asset choice
cd worker && npm test                              # APK parsing, network safety, images
cd tv-app && ./gradlew :app:testDebugUnitTest      # hash checks, update rules, code entry, text
```

The tests focus on the logic that protects users: short-code generation, the content filter,
duplicate and signature checks, and hash verification.

## Design

Dark glass look on `#0B0D11` with accent `#3D9BFF`. Green `#2BD67B` and red `#F2555A` are used
only for working and broken status. Headings and numbers use Space Grotesk; body text uses Inter.
Screen designs are in [`docs/designs`](docs/designs) and brand assets in [`docs/brand`](docs/brand).

## Releasing a new version

1. Raise `versionCode` and `versionName` in `tv-app/app/build.gradle.kts`, then build with
   `./gradlew :app:assembleRelease` (signed with the key in `~/freesail-keystore.properties`).
2. Create the GitHub release `v<versionName>` with the APK attached as `FreeSail.apk`.
3. Only then write the update files and publish the website:
   `python3 tv-app/scripts/make_version_json.py <FreeSail.apk> "<one-line notes>"`, commit
   `landing/updates.json`, and `git subtree push --prefix landing origin gh-pages`.
   TVs check it once a day and offer the update in Settings. The app installs it only if the
   SHA-256 matches and it's signed with the same key.

   **Keep `landing/version.json` where it is.** FreeSail 0.8.4 and older read it, and would offer an
   Android 7 version even on Android 6. It stays on 0.8.5, the bridge to `updates.json`: those TVs
   update to 0.8.5 first, then to the newest version their Android can run. Only a release that still
   runs on Android 6 may replace it (add `--bridge` to the command, and commit both files).

## Licence

MIT, see [`LICENSE`](LICENSE). The fonts and the seed apps' icons keep their own licences; see
[`THIRD_PARTY.md`](THIRD_PARTY.md).
