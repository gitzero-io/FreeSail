# FreeSail — Product Spec

> **Status: DRAFT v0.2 (2026-12-09).** Written from the founder's project brief;
> v0.2 records decisions made while building M1 (database).
> Anything marked **[DEFAULT]** was not in the brief and is a recommended choice
> that can be changed. This file is the source of truth: if code and spec
> disagree, the spec wins until it is updated.

## 1. What FreeSail is

A community app store for Android TV / Google TV. Anyone can post a sideloadable
app (by APK link, GitHub repo or file upload), get a short numeric code for it,
and collect likes. The TV app is for browsing, liking and installing. Posting
happens on a phone web companion.

Pitch: *a better Downloader with discovery, a leaderboard and social proof.*

FreeSail lists and installs apps. It never hosts, streams or links to media content.

## 2. Surfaces

| Surface | Purpose | Phase |
|---|---|---|
| TV app (`/tv-app`) | Browse, leaderboard, enter code, app page, like, report, install/update | 1 |
| Backend (`/backend`) | Supabase Postgres, RLS, Edge Functions (ingest, codes) | 1 |
| Ingest worker (`/worker`) | APK parsing if Edge Functions can't do it | 1, only if needed |
| Phone web companion (`/web`) | Posting, account, QR sign-in, managing listings | 2 |

## 3. Core concepts

- **App**: one listing, identified by package name + signing certificate.
  It has many **versions**.
- **Version**: one specific APK (file hash, version code, cert, permissions).
- **Post**: one submission by a user (the audit trail of who posted what, and
  the moderation outcome). A post creates a new app or a new version of one.
- **Short code**: a 5-7 digit number that opens an app or a stack from the TV
  "Enter code" screen. Apps and stacks share one code space.
- **Stack**: a user-curated list of apps with its own short code (data model
  in phase 1; UI later).
- **Unclaimed listing**: an app added by FreeSail (e.g. the seed set) with no
  owner. The real developer can claim it later by proving control of the
  signing key or repo (claim flow: phase 2).
- **Modified version**: a listing whose package name matches an existing app
  but whose signing cert differs. Allowed only as a separate, clearly labeled
  "Modified version of X" listing.

## 4. Features

### 4.1 Listings and posting (input)
- Source: APK URL, GitHub repo (latest release APK asset), or uploaded file.
- App name, description (**max 300 chars**), up to **3 category tags**,
  developer name (defaults to account display name), cover photo URL,
  up to **6 preview photo URLs**, optional custom short code.
- Extracted from the APK: package name, version name/code, minSdk, app label,
  icon, permissions, signing certificate SHA-256, file SHA-256.

### 4.2 Likes
The TV app calls these **favorites** (since 2026-12-22); the database and API still say likes.
App cards show the star average and the number of reviews; the favorites count is on the app's
page, and in Charts, which ranks by it.

- One like per user per app. Unliking is allowed.
- `apps.like_count` is kept by trigger.

### 4.3 "Is it working?" reports
**Since 2026-12-22 the TV app has no reports: star ratings replaced them** (4.2, decision 0014). The server
still takes them from TV apps already out there, and the website shows them.

- A signed-in user reports `working` or `broken` for an app, optionally with a
  short note. Device model and Android version are attached by the TV app.
  The report's timestamp is set by the server, never by the client.
- **[DEFAULT]** One active report per user per app per version; a new report
  replaces the old one.
- **[DEFAULT]** `apps.working_pct` = share of `working` reports **on the latest
  live version, from the last 30 days**. Shown from
  the first such report (since 2026-12-22; it was 5); NULL while there are none
  ("No reports yet"). This is because old reports go stale when a new version ships.
- Abuse reports (malware, illegal content, impersonation) use the same table
  with `kind = 'abuse'` and a reason. They never affect `working_pct`. The TV app's page has a
  Report button for them (`report_app`; the owner gets an alert: `docs/runbooks/app-reports.md`).
- The app page shows recent working/broken reports (note, device, version)
  **without** saying who filed them. Abuse reports are never shown publicly.

### 4.3b Star ratings and reviews (1.0)
- A signed-in account gives an app 1 to 5 stars, once; rating again changes it.
- It can add a written review of up to 500 characters, typed on a phone and run
  through the content filter like a note. No links.
- `apps.rating_avg` and `apps.rating_count` include every rating, written or not.
- Reviews show their stars, text and date, **without** saying who wrote them.
- Anyone signed in can report a review. A moderator hides its text or keeps it.
- Rules, limits and moderation: `docs/decisions/0014-ratings-and-reviews.md`.

### 4.4 Leaderboard
- Filters: **Week**, **Month**, **All time**, **Rising**.
- Week/Month = likes created in the last 7/30 days. All time = `like_count`.
- **[DEFAULT]** Rising = likes in the last 7 days divided by (likes in the
  previous 28 days / 4 + 1), only for apps first listed in the last 60 days.
- Ties are broken by `like_count`, then by the earliest listing.
- "Listed" means the moment an app first went live (`apps.listed_at`), not when
  its draft was created.
- Week, Month and Rising show only apps with at least one like in the window;
  All time shows every live app. (The TV home row can fall back to All time
  while the weekly list is short.)
- Like timestamps are set by the server, so likes can't be backdated.

### 4.5 Short codes
- 5-7 digits, stored as text (leading zeros matter).
- One shared code space for apps and stacks.
- A reserved list (e.g. `00000`, `11111`…`99999`, `12345`, `54321`, `01234`,
  `69420`, `80085`, and repeated/sequential patterns) is never assigned.
- Codes are **never reused**, even after removal.
- **[DEFAULT]** Auto-assigned codes are **scrambled**, not sequential: a
  sequence is fed through a reversible shuffle so neighbouring apps don't get
  neighbouring codes and codes can't be walked through. 5 digits first, then 6,
  then 7 once a length is ~70% used.
- Custom codes: a poster may pick any free, non-reserved 5-7 digit code, but
  **only after their first approved post**.
- Only the backend assigns or claims codes. Implementation and error messages:
  `docs/decisions/0001-short-codes.md`.
- A code that is unknown, retired, reserved, 18+ or in review opens nothing on
  the TV ("No app or stack with that code"); the cases aren't distinguished.

### 4.6 18+ apps
- `apps.is_adult` flag. Set automatically when the content filter matches
  adult terms, or by a moderator. "18+" is this flag only: it is not stored
  in `tags` and does not count toward the 3-tag limit.
- Excluded from **every** default query, leaderboard and code lookup.
- Tagged 18+ in Apps and Search; opening one asks an "over 18" question and a PIN (decisions 0017, 0020).

### 4.7 Install flow (TV)
Download with progress → verify SHA-256 against the listing (mismatch = abort
and delete) → install via the PackageInstaller session API. The app detects
installed apps and shows "Update available" when the listing has a higher
`version_code` **with the same signing cert**. On first run there is a guide
for the "Install unknown apps" permission.

### 4.8 Trust check (app page)
- Malware scan result (clean / pending / flagged / unknown) with the scan date.
- Permissions shown in plain language (e.g. `RECORD_AUDIO` → "Can use the
  microphone"). Dangerous permissions are listed first.
- Signing cert fingerprint (short form) and "Modified version" label if any.

### 4.9 Sharing (growth loop) [ADDED 2026-12-09]

Every share is free marketing: it shows the app, its social proof, and how to get FreeSail itself
(the same idea as Kalshi's shared bet slips). Phase 2 (needs the phone web companion), but design
the data and links for it now.

- **Share button** on every app page, stack page and leaderboard row.
- **On the TV:** Share opens a card with a QR code + short link. Scanning it on a phone opens the
  share page, ready to send by text or post. No typing on the remote.
- **On the phone companion:** native share sheet (Messages, Instagram, TikTok, Reddit, Discord)
  with a generated share image.
- **Share image** (square 1080x1080 and story 1080x1920): app icon, name, like count, working %,
  short code, "Get it on FreeSail", QR code, FreeSail logo. Stacks get one too
  ("Jacob's Sports night setup · 6 apps · code 55120").
- **Share page** on the web (e.g. `freesail.app/a/40271`, `/s/55120` for stacks): app card,
  screenshots, working/broken status, and two paths:
  "Already have FreeSail? Enter code 40271" and
  "New to FreeSail? Install it with Downloader code [CODE] in 2 minutes".
- **Referral credit:** share links carry the sharer's referral code (`?ref=<ref_code>`, a random
  10-character code per user, not a username; see decision 0002). New accounts can claim a
  referral once, within 7 days of sign-up. Shares that lead to new users count toward a
  "Top sharers" leaderboard and early-adopter perks; only real (non-anonymous) accounts count.
- **Same content rules as listings:** 18+ apps can't be shared publicly, no brand-name promises,
  removed apps show "no longer available".
- **Data:** add a `shares` table (id, user_id, target app_id or stack_id, channel, created_at) and
  record `referred_by` on new users.

## 5. Moderation

### 5.1 Listing status
`draft` → `review` → `live` | `rejected`; `live` → `removed`.

- **draft**: ingest succeeded and is waiting for the poster to confirm.
- **review**: a human must approve it. Not publicly visible.
- **live**: publicly visible.
- **rejected**: failed a hard rule; the poster sees why.
- **removed**: taken down after being live. The short code stays retired.

A post goes to **review** (not live) when any of these is true:
- the content filter returned a "review" match (e.g. brand names);
- there is a look-alike name/icon match;
- it is a "Modified version of X" listing;
- it is an update to an app that isn't live;
- the malware scan hasn't finished.

Otherwise it goes **live** immediately. A post that is only waiting for its scan
goes live by itself once the scan finishes, unless the file is flagged
(decision 0013).

### 5.2 Duplicates and fraudulent listings

| Situation | Outcome |
|---|---|
| Identical file SHA-256 already listed | **Reject**: "This exact file is already on FreeSail as code NNNNN." |
| Same package + same signing cert as an existing app | Attach to the existing app. If `version_code` is higher → offer as an **update**, whoever posts it (the signature proves it's genuine). If not higher → reject as a duplicate. |
| Same package + **different** cert | Allowed only as a separate listing labeled **"Modified version of X"**; always goes to review. Cannot use the original's name without the label. |
| Name or icon looks like an existing app's (different package) | **Review** (possible impersonation). |
| Malware scan flagged | **Reject**. |

**[DEFAULT]** Look-alike = normalized name edit distance ≤ 2 or containment,
or icon perceptual-hash distance ≤ 8 (icon hashing is phase 1 best-effort).

### 5.3 Content filter
Applied to the name, description, tags, developer name and APK label.

1. **Normalize**: lowercase, Unicode NFKC, remove emoji, de-leet
   (`0→o 1→i 3→e 4→a 5→s 7→t @→a $→s`), strip spaces and punctuation.
   Match both the stripped form and a word-tokenized form.
2. **Hard block** (reject): promises of free paid content ("free movies",
   "free PPV", "all channels free"), channel-count promises ("10,000+ channels"),
   cracked / premium-unlocked / modded-premium claims, and illegal sexual content.
3. **Review**: brand names on their own (Netflix, Disney+, ESPN…).
4. **Adult**: adult terms set `is_adult = true` (shown as 18+; see §4.6).

Word lists live in **database tables** (`filter_terms`) and are edited without
an app release. Each term has a category (`block` / `review` / `adult`), a
match type (`substring` / `word` / `regex`) and a note. Block terms also carry a
`reason` (`free_paid_content` / `channel_count` / `cracked` / `illegal_sexual`) that picks
the message shown to the poster.

### 5.4 Images
Cover and preview photos go through a nudity-moderation provider behind an
interface (provider TBD). Nudity → reject the image (and the post, until it is
replaced).

### 5.5 Malware
A scanner interface. First implementation: hash lookup (VirusTotal-style).
Unknown hash → `pending`; the file upload/scan happens asynchronously.

## 6. Data model

All ids are UUIDs unless noted. Timestamps are `timestamptz`.

- **users**: `id` (= `auth.users.id`), `display_name`, `approved_post_count`,
  `role` (`user` | `moderator` | `admin`), `created_at`.
- **apps**: `id`, `short_code`, `package_name`, `cert_sha256`, `name`,
  `description` (≤300), `tags` (≤3), `developer_name`, `owner_id` (NULL =
  unclaimed), `cover_url`, `preview_urls` (≤6), `icon_url`, `status`,
  `is_adult`, `modified_of_app_id`, `latest_version_id`, `like_count`,
  `working_pct`, `source_type`, `source_url`, `listed_at` (first went live),
  `created_at`, `updated_at` (listing edits only; counter changes don't touch
  it). Unique on (`package_name`, `cert_sha256`).
  `latest_version_id` = the live version with the highest `version_code`
  (kept by trigger).
- **versions**: `id`, `app_id`, `version_code`, `version_name`, `min_sdk`,
  `apk_url`, `file_sha256` (unique), `file_size`, `cert_sha256`, `apk_label`,
  `permissions` (text[]), `scan_status`, `scan_checked_at`, `status`,
  `created_at`. Unique on (`app_id`, `version_code`).
- **posts**: `id`, `user_id`, `app_id`, `version_id`, `kind` (`new_app` |
  `update` | `modified`), `status`, `review_reasons` (text[]),
  `rejection_reasons` (text[]), `reviewed_by`, `reviewed_at`, `created_at`.
- **likes**: (`user_id`, `app_id`) primary key, `created_at`.
- **reports**: `id`, `user_id`, `app_id`, `version_id`, `kind` (`working` |
  `broken` | `abuse`), `reason`, `note`, `device_model`, `android_sdk`,
  `created_at`.
- **stacks**: `id`, `short_code`, `owner_id`, `title`, `description`,
  `status`, `created_at`.
- **stack_apps**: (`stack_id`, `app_id`) primary key, `position`.
- **installs**: `id`, `user_id` (nullable), `device_id` (random per-install
  id, not a hardware id), `app_id`, `version_id`, `created_at`.
- Support tables: **short_codes** (`code` PK, `kind`, `ref_id`,
  `assigned_at`, `retired_at`; rows are never deleted), **reserved_codes**,
  **filter_terms**.

### Access rules (RLS)
- Anyone (including anonymous users) can read `live`, non-adult apps, their
  live versions, live stacks and aggregate counts.
- Only signed-in users can like, report or post.
- Users can read and edit only their own likes, reports, posts and drafts.
- Status, counters, codes and scan fields are written only by backend
  functions and triggers, never directly by clients. This is enforced with
  column-level grants as well as RLS.
- Clients write directly only: their likes, their reports, their
  `display_name`, and install records. Posting and editing drafts go through
  the ingest endpoint, so the content filter always runs.
- Moderators can read everything. Their changes (approve, reject, remove,
  edit word lists) go through backend functions, not direct table writes.
- 18+ apps are hidden from the tables for everyone but moderators and their owner. The 18+ section reads them
  through `adult_apps` and `adult_app` (decision 0017), and Apps and Search through `p_adult` (decision 0020).

## 7. Design (TV)

- Background `#0B0D11`. Glass cards `rgba(255,255,255,0.04–0.07)` with a 1px
  `rgba(255,255,255,0.08)` border; corners 20–28dp.
- Accent electric blue `#3D9BFF` (likes, focus ring, primary buttons).
- Working green `#2BD67B`, broken red `#F2555A`. **Used only for working/broken.**
- Trust check tokens: clean `#7DD3FC` (`TrustClean`), warning/signer mismatch
  `#F5A623` (`TrustWarn`), flagged `#F28B82` (`TrustFlagged`), paired with status
  icons (`VerifiedUser`, `WarningAmber`, `GppBad`) and never reusing working
  green or broken red.
- Fallback app tiles and hero ambient glows draw from `FsColors.TilePalette`
  (cool and neutral swatches only, excluding red and green hues).
- Fonts: Space Grotesk (headings, numbers), Inter (body).
- Focus: 2dp accent border + scale 1.05. Everything works with a D-pad only.
  When the app page's main button changes (Install, Downloading, Open), focus stays on it only if
  it was there.
- Back: from a page to the screen under it; from a screen's content to its tab in the top bar;
  from another tab to Home; from Home out of the app. Search first closes the keyboard, then
  clears the query.
- Floating pill top nav: Search, Home, Apps, Charts, My apps (plus Code, Settings, Post).

## 8. Roadmap

**Phase 1**
- M1 Database: schema, triggers, short codes, RLS, seed (~5 open-source TV apps).
- M2 Posting/ingest pipeline endpoint.
- M3 TV app: Home, Leaderboard, App page, Enter code, Install flow.

**Not in phase 1**: phone web companion UI, QR sign-in (auth stubbed), stacks
UI, comments, payments/Pro, verified-developer badges, 18+ section UI and PIN,
listing claim flow.

## 9. Open questions
- Per-ABI APKs: a version is one APK, so listings use universal APKs. Some
  projects only publish per-ABI builds (e.g. LocalSend). Supporting them
  needs a schema change (several files per version).
- Icons: most apps use adaptive (XML) icons that must be rendered to an image
  during ingest.
- Install records can be written without sign-in and aren't rate limited;
  fine while they don't affect rankings. The TV sends each install record **at
  most once** (it retries only when the request certainly never reached the
  server). If FreeSail is killed mid-send, or the network fails in a way that
  leaves it unclear whether the server stored the record, that install goes
  unrecorded rather than being counted twice. Exactly-once would need an
  idempotent insert on the server.
- Nudity-moderation provider (founder to choose).
- Malware provider and API key / cost (VirusTotal public API has strict rate
  limits and its terms restrict commercial use; check before launch).
- Where uploaded APKs are stored (Supabase Storage vs. linking to the source URL
  only). **[DEFAULT]** Store a copy, so hashes stay verifiable if the source changes.
