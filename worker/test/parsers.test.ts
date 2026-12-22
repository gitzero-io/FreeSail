// Parsers tested against real aapt2/apksigner output saved from the
// Moonlight 12.2 and Jellyfin 0.20.2 release APKs (test/fixtures). The
// expected values match what was recorded in backend/supabase/seed.sql.

import assert from "node:assert/strict";
import fs from "node:fs";
import { test } from "node:test";
import {
  hasTvLauncherEntry, isSafeEntryPath, parseBadging, parseManifestRefs, parseResourceFiles, parseSignature, pickBitmap,
} from "../src/parsers.ts";

const fixture = (name: string) => fs.readFileSync(new URL(`./fixtures/${name}`, import.meta.url), "utf8");

test("badging: Moonlight", () => {
  const b = parseBadging(fixture("moonlight.badging.txt"));
  assert.equal(b.packageName, "com.limelight");
  assert.equal(b.versionCode, 315);
  assert.equal(b.versionName, "12.2");
  assert.equal(b.minSdk, 21);
  assert.equal(b.targetSdk, 36);
  assert.equal(b.label, "Moonlight");
  assert.equal(b.leanback, true);
  assert.equal(b.permissions.length, 9);
  assert.ok(b.permissions.includes("android.permission.INTERNET"));
  assert.ok(b.permissions.includes("android.permission.CHANGE_WIFI_MULTICAST_STATE"));
});

test("badging: Jellyfin", () => {
  const b = parseBadging(fixture("jellyfin.badging.txt"));
  assert.equal(b.packageName, "org.jellyfin.androidtv");
  assert.equal(b.versionCode, 200299);
  assert.equal(b.versionName, "0.20.2");
  assert.equal(b.minSdk, 23);
  assert.equal(b.label, "Jellyfin");
  assert.equal(b.permissions.length, 11);
});

test("badging: garbage is not an APK", () => {
  assert.throws(() => parseBadging("hello"), { code: "not_an_apk" });
  assert.throws(() => parseBadging("package: name='a.b' versionCode='0' versionName='x'"), { code: "not_an_apk" });
});

test("signature: Moonlight and Jellyfin certificate fingerprints", () => {
  assert.equal(parseSignature(fixture("moonlight.apksigner.txt")).certSha256,
    "d6ce3a4df15060fe488fe52441a549dee4ba199b36e2cb1ed9085cca8bfa1aca");
  assert.equal(parseSignature(fixture("jellyfin.apksigner.txt")).certSha256,
    "d881796ed2a67ff6ef9f676828723c6b1fa18e09388962cba4abc4a594a69131");
});

test("signature: the same cert reported by several schemes counts once", () => {
  const d = "a".repeat(64);
  const text = `V1 Signer: certificate SHA-256 digest: ${d}\nV2 Signer: certificate SHA-256 digest: ${d}\n`;
  assert.equal(parseSignature(text).certSha256, d);
});

test("signature: unsigned or multiple signers are refused", () => {
  assert.throws(() => parseSignature("Verifies\n"), { code: "signature_invalid" });
  const text = `Signer #1 certificate SHA-256 digest: ${"a".repeat(64)}\nSigner #2 certificate SHA-256 digest: ${"b".repeat(64)}\n`;
  assert.throws(() => parseSignature(text), { code: "multiple_signers" });
});

test("manifest: icon and banner resource ids", () => {
  assert.deepEqual(parseManifestRefs(fixture("moonlight.manifest.txt")), { iconId: "0x7f080000", bannerId: "0x7f050001" });
  assert.deepEqual(parseManifestRefs(fixture("jellyfin.manifest.txt")), { iconId: "0x7f0f0001", bannerId: "0x7f0f0000" });
  assert.deepEqual(parseManifestRefs("N: android=...\n  E: manifest\n"), { iconId: null, bannerId: null });
});

test("manifest: TV launcher entry on an activity", () => {
  assert.equal(hasTvLauncherEntry(fixture("moonlight.manifest.txt")), true);
  assert.equal(hasTvLauncherEntry(fixture("jellyfin.manifest.txt")), true);
  assert.equal(hasTvLauncherEntry("N: android=...\n  E: manifest\n"), false);
});

test("manifest: TV launcher entry only on an activity-alias", () => {
  // Bolli YouTube 0.1.404: one alias per logo, only org.bolli.logo.red enabled.
  // aapt2's badging output doesn't mention aliases.
  const manifest = fixture("bolli.manifest.txt");
  assert.equal(parseBadging(fixture("bolli.badging.txt")).leanback, false);
  assert.equal(hasTvLauncherEntry(manifest), true);
  // With every alias disabled there is no entry.
  assert.equal(hasTvLauncherEntry(manifest.replaceAll("(0x0101000e)=true", "(0x0101000e)=false")), false);
  // A phone-only launcher entry doesn't count.
  assert.equal(hasTvLauncherEntry(manifest.replaceAll("LEANBACK_LAUNCHER", "LAUNCHER")), false);
});

test("resources: the highest-density bitmap wins, XML is skipped", () => {
  const files = parseResourceFiles(fixture("moonlight.resources.txt"), "0x7f080000");
  assert.equal(files.length, 6);
  assert.deepEqual(pickBitmap(files), { config: "xxxhdpi", path: "res/o-.png", type: "PNG" });

  const banner = pickBitmap(parseResourceFiles(fixture("jellyfin.resources.txt"), "0x7f0f0000"));
  assert.equal(banner?.config, "xxxhdpi");
  assert.equal(banner?.path, "res/BP.png");
});

test("resources: WebP variants (aapt2 prints no type for them) are found", () => {
  // Nova Video Player 6.6.12: icon and banner are WebP only.
  const icon = pickBitmap(parseResourceFiles(fixture("nova.resources.txt"), "0x7f0f0000"));
  assert.deepEqual(icon, { config: "xxxhdpi", path: "res/sK.webp", type: "" });
  const banner = pickBitmap(parseResourceFiles(fixture("nova.resources.txt"), "0x7f08024d"));
  assert.equal(banner?.path, "res/_q.webp");
});

test("resources: only XML variants -> no bitmap", () => {
  assert.equal(pickBitmap([{ config: "anydpi-v26", path: "res/a.xml", type: "XML" }]), null);
});

test("entry paths that could be read as unzip options or wildcards are refused", () => {
  assert.equal(isSafeEntryPath("res/o-.png"), true);
  for (const p of ["-x.png", "res/../../etc/passwd", "res/*.png", "res/[a].png", "/etc/passwd", "res/a b.png"]) {
    assert.equal(isSafeEntryPath(p), false, p);
  }
  assert.equal(pickBitmap([{ config: "xxxhdpi", path: "res/*.png", type: "PNG" }]), null);
});
