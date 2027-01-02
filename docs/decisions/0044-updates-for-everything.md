# 0044 Updates for everything in the catalog

Date: 2027-01-01. Status: proposed. Asked for by the owner. Builds on [0004](0004-source-tracker.md) and
[0005](0005-tracker-publishing.md). Migration: `20270101004000_track_everything.sql`.

## Why
On 2027-01-01 the tracker followed 154 of 193 Android apps. Nothing looked at the 138 files for Windows, Mac and Linux,
or at the 83 store pages and websites. 13 of those files already had a newer version.

## Decision
| Entry | How a new version or a problem is noticed | How often |
|---|---|---|
| Android on GitHub | The newest release **of the same product** | 6 hours |
| Android on F-Droid | As before | 6 hours |
| Android elsewhere | What the developer's site says (`_shared/sites.ts`), else whether the file changed | 6 hours |
| Windows, Mac, Linux | The same two ways; the same file of the newer version, for the same processor | 6 hours |
| Store pages, websites | Whether they are still there. Stores update their apps themselves | 1 day |

- **Nothing is left out.** An app gets its source when it goes live, whoever added it. Other entries are looked at
  because they are live, without a list to keep. Uploads are never touched.
- **One repository, several products.** GitHub's "latest" is one per repository. Ente, Thunderbird and Bitwarden publish
  several apps in one place, so the newest release whose tag has the same form counts (`auth-v4.5`, not `photos-v1.3`).
  This also follows projects that only publish pre-releases.
- **A new file for a computer** is read by the worker, must be the same type for the same system, is scanned under the
  rules for posts ([0027](0027-scan-gate.md)), and waits. Publishing it takes the old file down.
- **A person decides, on one page:** `/updates/`. The database checks the moderator role in every function; the page
  itself holds no rights. It can't publish a file an engine objects to.
- **Automatic publishing stays off** and doesn't exist for computer files: unlike an APK, they have no signer FreeSail
  could compare, so a hijacked project would go straight through.

## Limits
- About a dozen Android apps have links that never show a new version (pixeldrain, Dropbox, a version in the file name on
  a site without a list). FreeSail notices when such a file changes or disappears; the page lists them under "Check by hand".
- Files for computers share VirusTotal's 150 requests a day with the other builds (0039). On a day with many releases
  some wait until the next one.
- A developer's site can change its pages. That shows as a problem, not as "no update".
- The TV says "a link to the latest version" only for links where that is true.

## Undo
`backend/supabase/reverse/20270101004000_track_everything.down.sql`, then delete the Edge Function `updates`.
