# 0019: One project, several systems

**Decided:** 2026-12-27. The owner asked for Windows, Linux, macOS, iOS and more, as one FreeSail
with an app per kind of device. Migration: `20261228001000_platforms.sql`.

| Part | Shows |
|---|---|
| TV app | Android only, as before |
| Website | Every system (next step) |

- **One row per project** in `apps`, so one page, one code and one set of reviews. APKs stay in
  `versions`; everything else is in the new `downloads`.
- **Windows, macOS, Linux:** a file pinned by its hash and size, shown only once scanned and not
  flagged; or a store link. No signer means unsigned, and the page should say so.
- **iOS:** App Store or TestFlight links only. **Web:** a link.
- **Projects without an Android version have no package name.** TVs in use expect one on every app,
  so the `apps` table never returns those projects, not even to their owner or a moderator. The
  website reads `catalog_apps` and `catalog_app` instead.
- **`tv_ready`:** false means made for phones. Unknown is null and still shown on TVs.

## Not yet
- Nothing writes `downloads`: posting, inspecting, scanning and tracking come in later steps.
- Codes of projects without an Android version don't open anywhere until the website can show them.
- 18+ projects without an Android version show nowhere: the 18+ section is on the TV.
- The TV app doesn't use `tv_ready` yet.

## Order
Apply the migration before the website uses it. The TV app and today's website need no change.
