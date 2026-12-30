# 0027: No Android file goes live without a finished scan

**Decided:** 2026-12-30, from the owner's action list. Migration: `20261230006000_scan_gate.sql`.

## What was wrong
- `create_draft()` threw away the VirusTotal result it was given when an app was posted: only the
  verdict was kept, not the hits, time or report link. TubPlayer and FCTV33 looked unscanned; they had
  been scanned, with 1 and 2 hits.
- 105 versions were scanned before report links were kept (decision 0003), and 7 more met the bug above.
- Every publishing function checked the scan itself, and publish migrations could skip it. Glass
  Launcher went live after one clean result instead of two.

## What holds now
- **A trigger on `versions`** refuses any version that becomes live unless `scan_policy()` says
  `publish` or `review` **and** the hits, time and report link are recorded. It covers posts, tracker
  updates, moderators and migrations alike. Errors: `scan_not_finished`, `malware_flagged`.
- `review` (one or two engines object) is let through, as in decision 0013.
- A live version can still be scanned again; it isn't taken down while that runs.
- Links and web apps (Play Tabcade, Rapid Tide) have no file, so there is nothing to scan. Files for
  other systems are checked by `publish_project()`.
- **Publish migrations** must let `record_scan` fill in the result; setting `scan_status = 'clean'` by hand is refused.

## Reviewed on 2026-12-30
| App | Hits | Finding |
|---|---|---|
| Fladder, FLauncher, SmartTV Client for Twitch, TubPlayer | 1 each | Only BitDefenderFalx, the same generic label each time (`Android.Riskware.Repack.*`). Probably a false alarm; they stay. |
| FCTV33 3.0.324 (listed) | 2 | AhnLab-V3 and Sophos: unwanted program |
| FCTV33 3.0.325 (what its link now serves) | 3 | Trellix too: flagged, so never published |

**FCTV33 is hidden**, because the website's download button opens the flagged file. Its status is
`review`, not `removed`, so its code (69542) is kept.
