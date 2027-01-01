<p align="center">
  <img src="docs/brand/freesail-tv-banner-640x360.png" alt="FreeSail" width="420">
</p>

# FreeSail

A community software hub where people discover, share and install apps, games, tools and more.
The FreeSail app runs on Android TV and Google TV. You'll also find apps for phones and computers, web games and browser extensions.
New Android apps are scanned with VirusTotal before they're listed.

Anyone can post a sideloadable app (by APK link, GitHub repo or upload) and get a short numeric
code for it. People find apps on the TV by browsing, by the charts, or by typing the code
with the remote. Then they install it, rate it, and add it to their favorites.
Think of it as a better Downloader, with discovery and social proof.

FreeSail lists and installs apps. It never hosts, streams or links to media content.

## Get it on your TV

<img src="docs/qr-landing.svg" alt="QR code for gitzero-io.github.io/FreeSail" width="150" align="right">

**[Download FreeSail 0.17.0](https://github.com/gitzero-io/FreeSail/releases/latest/download/FreeSail.apk)**
(3.1 MB, Android TV / Google TV, Android 10 or newer). On Android 6 to 9, use
[FreeSail 0.8.5](https://github.com/gitzero-io/FreeSail/releases/download/v0.8.5/FreeSail.apk).

With the **Downloader** app on your TV, enter the code **4644450** (or open
`https://gitzero-io.github.io/FreeSail/`). The download starts by itself; then choose **Install**. If your TV asks, allow Downloader to install
unknown apps. Release notes, the APK hash and the signing fingerprint are on the
[releases page](https://github.com/gitzero-io/FreeSail/releases).
Scan the QR code to open the [install page](https://gitzero-io.github.io/FreeSail/) on your phone.

On a computer or phone, browse the apps and post your own in the
**[web store](https://gitzero-io.github.io/FreeSail/store/)** (sign in with GitHub to post).
To install an app on a TV, type its short code in FreeSail. Android apps can also be downloaded
straight from the developer on their page in the store.

<br clear="right">

> **Status:** the TV app is released and runs against the hosted backend: browse, rate, report,
> install, and post apps from your phone or the web store (new posts are checked by a person
> before they go live). FreeSail keeps itself up to date from Settings. Apps can be shared with a
> QR code and a web page. Signing in on the TV comes later.
> The full product spec is in [`docs/SPEC.md`](docs/SPEC.md).

## Screenshots

FreeSail 0.17.0 on a TV, and the web store.

| Home | Home (top app selected) |
|------------------|--------------------------|
| ![Home: a crew pick at the top and the recently added apps below](docs/screenshots/1-home.png) | ![Home with the top app's Install button selected](docs/screenshots/12-home-expanded.png) |
| **Home (more rows)** | **Apps** |
| ![Home scrolled down to Top rated and Top favorites this week](docs/screenshots/9-home-see-all.png) | ![Apps: every app, with categories, sorting and filters](docs/screenshots/7-apps.png) |
| **Apps (one category)** | **Charts** |
| ![Apps showing only games](docs/screenshots/8-apps-filtered.png) | ![Charts ranked by favorites, with ratings and a detail panel](docs/screenshots/2-leaderboard.png) |
| **Search** | **App page (with trust check)** |
| ![Search with popular searches and categories](docs/screenshots/10-search.png) | ![App page with ratings, screenshots, version and trust check](docs/screenshots/3-app-page.png) |
| **My apps** | **Enter code** |
| ![My apps showing the installed apps](docs/screenshots/11-my-apps.png) | ![Number pad for entering a short code](docs/screenshots/4-enter-code.png) |
| **Post an app** | **Settings** |
| ![Post an app: scan the QR code or type the 6-digit code on your phone](docs/screenshots/5-post-an-app.png) | ![Settings: updates, sounds and appearance](docs/screenshots/6-settings.png) |

**Web store**

![The web store's Home page in a browser](docs/screenshots/13-web-store.png)

## What works today

**TV app** (`tv-app/`, Kotlin + Compose for TV + Material 3 Expressive 1.5, Android 7.0+)
- Home (full-bleed immersive featured carousel, "Top favorites" & category banner rows, end-of-row
  "See all" cards), Apps (unified catalog with category `FilterChip`s), Charts (this week / this
  month / all time / rising), Search (accent-insensitive server-backed search), Enter code
  (on-screen keypad or the remote's number keys), My apps.
- App page with a trust check: malware scan status, signer, sensitive permissions in plain language,
  and where the file comes from (for a tracked app, the source's kind and domain only).
- Star ratings from the remote, reviews written on a phone, favorites, a report button on every app, and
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
- `/`: the install page Downloader opens. `/store/`: the web store (Home, Apps, Charts,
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

## Design philosophy

FreeSail uses **Material 3 Expressive** engineering for a clean, Play-Store-like 10-foot browsing
experience:

- **Tonal surface hierarchy.** Background `#0B0D11` steps through opaque tonal containers
  (`#141A24` → `#1D2533` → `#273143` → `#323E54`) so cards, chips, and lists separate cleanly at
  viewing distance without noisy borders.
- **Brand identity & semantic color restraint.** FreeSail's `#3D9BFF` accent, Space Grotesk
  headings/numbers, and Inter body text stay consistent everywhere. Green (`#2BD67B`) and red
  (`#F2555A`) are reserved strictly for app working/broken report status.
- **Native M3 & TV Compose components.** Built on TV Material 3 `TabRow`, `Carousel`, `ListItem`,
  `FilterChip`, `Switch`, `Button`, and `IconButton`, paired with **Material 3 Expressive 1.5**
  `LinearWavyProgressIndicator` and `ContainedLoadingIndicator`.
- **Content-first navigation.** Five tabs (**Search**, **Home**, **Apps**, **Charts**, **My apps**)
  live in a 10-foot pill `TabRow` next to the vector sails mark, with **Code**, **Settings**, and
  **Post** on the right. *Browse* and *Categories* are unified in **Apps** with category
  `FilterChip`s, and grids use 16:9 `AppBannerCard`s with title and metadata below.
- **Predictable D-pad focus & motion.** Every row, grid, and tab bar uses `focusRestorer()`.
  Switching tabs glides with spring pill indicators and horizontal swipe transitions, and Back
  steps cleanly: content → `TabRow` → **Home** → exit.
- **Responsive TV sizing.** Layout sizes, typography, and focus spacing scale dynamically to the
  real screen via the `Sizing` tokens (`px`, `fs`, `Hairline`, `FocusBorder`).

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

   **Keep `landing/version.json` on 0.8.5.** FreeSail 0.8.4 and older read it, and offer whatever it
   lists on any Android version. 0.8.5 is the bridge to `updates.json`: those TVs update to 0.8.5 first,
   then to the newest version offered for their Android. `--min-sdk=29` offers a version from Android 10
   on, as for 0.9.0. Only a release that still runs on Android 6 may replace 0.8.5 (`--bridge`).

## Design & Development Acknowledgments

Special thanks to [@XDanfr](https://github.com/XDanfr) for his contributions to the FreeSail Material 3 redesign, including original design concepts, creative direction, and implementation work. His contributions helped shape the application's visual identity and user experience.

## Licence

MIT, see [`LICENSE`](LICENSE). The fonts and the seed apps' icons keep their own licences; see
[`THIRD_PARTY.md`](THIRD_PARTY.md).
