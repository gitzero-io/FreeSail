// End-to-end: talks to a RUNNING worker (normally the Docker image), which
// downloads real APKs from GitHub. Expected values are the ones recorded in
// backend/supabase/seed.sql.
//
//   docker run -d --name freesail-worker -p 8090:8080 -e WORKER_SECRET=... freesail-worker:dev
//   WORKER_URL=http://127.0.0.1:8090 WORKER_SECRET=... node --test test/e2e.test.ts
//
// Skipped unless WORKER_URL and WORKER_SECRET are set.

import assert from "node:assert/strict";
import { test } from "node:test";

const base = process.env.WORKER_URL;
const secret = process.env.WORKER_SECRET;
const skip = !base || !secret ? "set WORKER_URL and WORKER_SECRET to run" : false;

async function inspect(url: string, auth = `Bearer ${secret}`) {
  const res = await fetch(`${base}/inspect`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: auth },
    body: JSON.stringify({ url }),
  });
  return { status: res.status, body: await res.json() };
}

test("Moonlight 12.2 from GitHub matches the seed values", { skip, timeout: 300_000 }, async () => {
  const { status, body } = await inspect(
    "https://github.com/moonlight-stream/moonlight-android/releases/download/v12.2/app-nonRoot-release.apk",
  );
  assert.equal(status, 200, JSON.stringify(body));
  assert.equal(body.file_sha256, "a871f6190365386ef3ac5722a016d4da015ee1555631ec257f6e5dc3f4a45fe0");
  assert.equal(body.file_size, 11137885);
  assert.equal(body.package_name, "com.limelight");
  assert.equal(body.version_code, 315);
  assert.equal(body.version_name, "12.2");
  assert.equal(body.min_sdk, 21);
  assert.equal(body.label, "Moonlight");
  assert.equal(body.cert_sha256, "d6ce3a4df15060fe488fe52441a549dee4ba199b36e2cb1ed9085cca8bfa1aca");
  assert.equal(body.leanback, true);
  assert.equal(body.permissions.length, 9);
  assert.equal(body.icon?.mime, "image/png");
  assert.match(body.icon?.phash ?? "", /^-?\d+$/);
  assert.equal(body.banner?.mime, "image/png");
});

test("TV Bro 3.1.1 (APK Signature Scheme v2 only) matches the seed values", { skip, timeout: 300_000 }, async () => {
  const { status, body } = await inspect(
    "https://github.com/truefedex/tv-bro/releases/download/v3.1.1/tvbro-3.1.1-generic-geckoExcluded.apk",
  );
  assert.equal(status, 200, JSON.stringify(body));
  assert.equal(body.file_sha256, "da9e0b34d67251604b6430b51647601141905450396a0acb75a986550cf31f12");
  assert.equal(body.package_name, "com.phlox.tvwebbrowser");
  assert.equal(body.cert_sha256, "1e5124be7e7fcb7a6462b47a42a8567863c6fccc6fe7708cd278be4f43047c75");
});

test("a web page instead of an APK is refused", { skip, timeout: 60_000 }, async () => {
  const { status, body } = await inspect("https://github.com/moonlight-stream/moonlight-android");
  assert.equal(status, 422);
  assert.equal(body.error, "not_an_apk");
});

test("a missing file is a download failure", { skip, timeout: 60_000 }, async () => {
  const { body } = await inspect("https://github.com/moonlight-stream/moonlight-android/releases/download/v0.0/none.apk");
  assert.equal(body.error, "download_failed");
});

test("private and plain-http addresses are refused before any download", { skip }, async () => {
  for (const [url, code] of [
    ["https://169.254.169.254/latest/meta-data/", "url_blocked"],
    ["https://127.0.0.1/app.apk", "url_blocked"],
    ["https://localhost/app.apk", "url_blocked"],
    ["http://github.com/app.apk", "url_not_https"],
  ]) {
    const { status, body } = await inspect(url);
    assert.equal(status, 400, url);
    assert.equal(body.error, code, url);
  }
});

test("requests without the shared secret are refused", { skip }, async () => {
  const { status } = await inspect("https://github.com/x.apk", "Bearer wrong-secret");
  assert.equal(status, 401);
});
