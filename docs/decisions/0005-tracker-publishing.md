# 0005 Source tracker, inspect and publish

Date: 2026-12-17. Status: accepted (owner approved the Phase 1 roadmap: §3.1, §3.5 and §9 PR 7).
Builds on [0003](0003-scan-policy.md) and [0004](0004-source-tracker.md). Migration:
`20261217003000_tracker_publish.sql`. Rollback: [`docs/runbooks/rollback.md`](../runbooks/rollback.md).

## Flow
1. **Detect** (0004). A change with a file to fetch is queued in `private.tracker_inspections`.
   Such changes are a new GitHub release file, F-Droid's versioned file, or a latest-only link that
   changed or gives no headers. There is one open inspection per source, and a newer change
   replaces a queued one. A lower F-Droid version, or a change with no file, is only logged.
2. **Inspect** (cron `freesail-tracker-inspect`, every 10 minutes). `POST /ingest/track/inspect`
   takes one file and has the worker's existing `/inspect` read it.
   - Timeouts, a busy worker and failed downloads are retried after 30 minutes, then 1, 2 and 4
     hours. After 5 attempts the file is given up.
   - Final refusals are not retried: not an APK, a bad or multiple signers, too large, or a blocked
     link. Moderators get an ntfy alert.
3. **Check** (`record_tracker_inspection`), against the listing:

   | Decision | When |
   |---|---|
   | `known_file` | the same file is already on FreeSail (for example, a latest-only link that didn't change) |
   | `wrong_package` | another package. Alert. |
   | `wrong_signer` | another signing certificate. Alert. Key rotation lands here, as planned. |
   | `not_newer` | the version code isn't higher than every non-rejected version |
   | `would_create` | it would be an update, but no tracker account is set (the dry run) |
   | `created` | a version (status `review`, scan `pending`) and an `update` post from the tracker account, with reasons `tracker_update` (+ `tracker_hold:<reason>` when the detect stage held it) |

4. **Scan.** The existing scan job scans the new version. Tracker versions take the tracker's share
   (`take_tracker_scan_quota`, 300 of 400), so user posts keep their 100-request reserve.
   `claim_scan` now skips a version whose pool is used up instead of stopping, so neither pool
   blocks the other. The worker's upload of unseen files is counted the same way
   (`take_scan_quota_for`).
5. **Publish** (cron `freesail-tracker-publish`, every 10 minutes, `publish_tracked_versions`).
   Only with autopublish on. It publishes a tracker update only when **all** of these hold:
   - Its only open reason is `tracker_update`. A held change, `scanner_hits`, `scan_stuck` or
     anything else keeps it for a person.
   - The package matched (at inspection) and the signer still matches the listing.
   - The version code is higher than the live one.
   - `scan_policy` returns `publish`. A file VirusTotal hadn't seen needs two clean results 60
     minutes apart.
   - The app's source is enabled.
   - The app had no automatic publish in the last 24 hours. A newer update waits; the highest
     eligible version is published when it can be.

   Everything else stays in the review queue. A moderator approves or rejects it with the usual
   `approve_post` and `reject_post`.

**First look (2026-12-30):** a latest-only link is inspected on the first look too (`20261230004000_latest_only_links.sql`).
Before, a file that changed between listing and the first look was taken as the starting point, and the change was missed.

## Modes (owner settings, `private.tracker_settings`)
| `tracker_user_id` | `autopublish` | Behaviour |
|---|---|---|
| null (default) | any | **Dry run:** detect, inspect and check, then log `would_create`. No versions or posts. |
| set | false | Every update goes to the review queue from the tracker account. A person approves each one. |
| set | true | As above, plus eligible updates publish themselves (step 5) |

Turning it on, after the owner reviews 3 days of the dry run and confirms VirusTotal's terms (roadmap §10.2):
```sql
-- 1. The "FreeSail Tracker" account: a user created in Auth (dashboard or admin API), then:
update private.tracker_settings set tracker_user_id = '<auth user id>', updated_at = now();
-- 2. Later, automatic publishing:
update private.tracker_settings set autopublish = true, updated_at = now();
```
Off again: `update private.tracker_settings set autopublish = false`. To stop creating versions as
well: `set tracker_user_id = null`.

## Reviewing
```sql
-- Inspection decisions per day
select date_trunc('day', finished_at) day, decision, count(*) from private.tracker_inspections
where status <> 'queued' group by 1, 2 order by 1, 2;
-- What it would create, or created, with the facts the worker read
select i.finished_at, a.name, i.decision, i.reasons, i.facts ->> 'version_name' version, i.apk_url
from private.tracker_inspections i join public.app_sources s on s.id = i.source_id join public.apps a on a.id = s.app_id
where i.decision in ('would_create', 'created') order by i.finished_at desc;
-- Refused, wrong package or signer, and failures
select i.finished_at, a.name, i.decision, i.error, i.apk_url
from private.tracker_inspections i join public.app_sources s on s.id = i.source_id join public.apps a on a.id = s.app_id
where i.decision in ('refused', 'wrong_package', 'wrong_signer', 'failed') order by i.finished_at desc;
-- Automatic publishes
select t.published_at, a.name, v.version_name from private.tracker_publishes t
join public.apps a on a.id = t.app_id join public.versions v on v.id = t.version_id order by t.published_at desc;
```

## Not in this change
- Icons and screenshots aren't updated from tracked files (the listing keeps its own).
- No release notes (`versions.release_notes` is roadmap PR 21).
- Latest-only links keep their link. When a new file is published, older versions at the same link
  stop matching their hash. The TV's friendly mismatch state is roadmap PR 9.
