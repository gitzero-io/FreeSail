# FreeSail APK ingest worker

A small HTTP service that downloads an APK **safely** and reads its facts with
Google's own `aapt2` and `apksigner`. The ingest Edge Function calls it; it
holds no database keys.

```
POST /inspect   Authorization: Bearer $WORKER_SECRET   {"url": "https://..."}
POST /scan      Authorization: Bearer $WORKER_SECRET   {"url", "sha256", "upload_url", "api_key"}
GET  /healthz
```

`/scan` sends the APK to VirusTotal in the background and answers 202.
`/inspect` returns `file_sha256`, `file_size`, `package_name`, `version_code`,
`version_name`, `min_sdk`, `target_sdk`, `label`, `permissions[]`,
`cert_sha256`, `leanback` (has a TV launcher entry), `icon`
(`{mime, base64, width, height, phash}`) and `banner`, or
`{"error": <code>, "message": ...}`.

Error codes: `url_invalid`, `url_not_https`, `url_blocked`, `download_failed`,
`timeout`, `too_large`, `not_an_apk`, `signature_invalid`, `multiple_signers`,
`busy`, `unauthorized`, `bad_request`, `internal`.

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
