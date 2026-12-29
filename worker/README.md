# FreeSail ingest worker

A small HTTP service that downloads an APK **safely** and reads its facts with
Google's own `aapt2` and `apksigner`, and makes every VirusTotal request. The
ingest Edge Function calls it; it holds no database keys. The VirusTotal API
key lives only here (decision 0003).

```
POST /inspect   Authorization: Bearer $WORKER_SECRET   {"url": "https://..."}
POST /inspect/file  (same)                             {"url": "https://..."}
POST /scan      Authorization: Bearer $WORKER_SECRET   {"url", "sha256", "format"?}
POST /vt/lookup Authorization: Bearer $WORKER_SECRET   {"sha256"}
GET  /healthz
```

`/scan` checks the file still has that hash, gets a one-time VirusTotal address
and sends the file, in the background; it answers 202. `format` (like `exe`) only names
the file for VirusTotal; without it the file is an APK.
`/vt/lookup` answers `{"status", "stats"?}`: VirusTotal's HTTP status for the
file (404 = never seen) and, with 200, its engine counts (`malicious`,
`suspicious`, `harmless`, `undetected`). Nothing else from VirusTotal is passed on.
`/inspect` returns `file_sha256`, `file_size`, `package_name`, `version_code`,
`version_name`, `min_sdk`, `target_sdk`, `label`, `permissions[]`,
`cert_sha256`, `leanback` (has a TV launcher entry), `icon`
(`{mime, base64, width, height, phash}`) and `banner`, or
`{"error": <code>, "message": ...}`.

`/inspect/file` is for Windows, macOS and Linux (decision 0021). It returns `file_sha256`,
`file_size`, `final_url`, `file_name`, `platform`, `format`, `arch` with `arch_from`
(`file`, or `name` when only the name says), and `signature`: `none`, `unverified` (there is
one, but nobody checked it: never show it as a signer) or null (not looked for in this type).
The file is only read, never run. Its own errors: `not_a_file` (a web page), `unsupported_file`,
`type_mismatch` (named like something else), `several_systems`, `is_android`.

Error codes: `url_invalid`, `url_not_https`, `url_blocked`, `download_failed`,
`timeout`, `too_large`, `not_an_apk`, `signature_invalid`, `multiple_signers`,
`busy`, `unauthorized`, `bad_request`, `internal`, and for VirusTotal
`virustotal_not_configured` (503), `virustotal_quota` (429),
`virustotal_unreachable` (502), `scan_upload_failed` (502), `file_changed`.

## Settings
| Variable | |
|---|---|
| `WORKER_SECRET` | Required, 32+ characters, same value as the ingest Edge Function's. |
| `VIRUSTOTAL_API_KEY` | VirusTotal API key. Without it, VirusTotal requests answer 503 and files stay "pending" (to review). Never logged or returned; startup logs only whether it is set. |
| `VT_DAILY_CAP` | Optional backstop, default 400 VirusTotal requests per UTC day per process. The real limit is the database's (`take_scan_quota`, `take_tracker_scan_quota`), taken by the Edge Function before every call. |
| `MAX_CONCURRENT`, `MAX_APK_MB`, `PORT` | As above. |

### Moving the key from the Edge Function (roadmap PR 5)
1. Render → freesail-worker → Environment: add `VIRUSTOTAL_API_KEY` (the same key the
   Edge Function has today) and redeploy the worker. Check the log line
   `{"event":"config","virustotal":"configured"}`.
2. Deploy the ingest Edge Function (it now asks the worker and no longer reads the key).
3. Remove the Edge Function secret: `supabase secrets unset VIRUSTOTAL_API_KEY`.

In this order nothing stops scanning: the new worker ignores the key an older Edge
Function still sends, and uses its own.

## Safety
- https only, standard port, no credentials in the URL.
- Every host (and every redirect hop) must resolve only to public addresses,
  checked at connect time so DNS can't switch to a private address after the
  check. Blocks cloud metadata (169.254.169.254), localhost, private ranges.
- Size cap (`MAX_APK_MB`, default 300), idle and total timeouts, at most
  `MAX_CONCURRENT` (default 2) jobs at once.
- Tools run with `execFile` (no shell); paths from inside the APK are
  validated before use; PNG dimensions are checked before decoding.
- Runs as a non-root user; each job uses its own temp folder, deleted after.

## Run locally
```
docker build --platform linux/amd64 -t freesail-worker:dev .
docker run -d --name freesail-worker -p 127.0.0.1:8090:8080 \
  -e WORKER_SECRET=$(openssl rand -hex 32) freesail-worker:dev
```
The image is x86-64 because Google publishes Linux build tools only for
x86-64; Docker Desktop on Apple Silicon emulates it.

## Tests
```
npm test                                  # unit tests (no network, no Docker)
WORKER_URL=http://127.0.0.1:8090 WORKER_SECRET=... node --test test/e2e.test.ts
deno check src/*.ts test/*.ts             # type check (needs Deno)
```

## Known limits (phase 1)
- Icons: the highest-density PNG/WebP/JPEG variant is returned. Apps with only
  vector/adaptive XML icons get no icon (it would need Android's renderer).
- Icon perceptual hash (`phash`) is computed for PNG icons only.
- APKs with more than one signing certificate, or a rotated signing key, are
  refused (`multiple_signers`).
