import assert from "node:assert/strict";
import { test } from "node:test";
import { downloadTo } from "../src/download.ts";
import { isBlockedAddress, safeLookup, validateUrl } from "../src/netSafety.ts";

test("private, loopback, link-local and reserved IPv4 addresses are blocked", () => {
  for (const ip of [
    "127.0.0.1", "127.8.8.8", "10.0.0.1", "172.16.0.1", "172.31.255.255", "192.168.1.1",
    "169.254.169.254", "100.64.0.1", "0.0.0.0", "224.0.0.1", "255.255.255.255", "198.18.0.1",
  ]) assert.equal(isBlockedAddress(ip), true, ip);
});

test("public IPv4 addresses are allowed", () => {
  for (const ip of ["140.82.112.3", "8.8.8.8", "1.1.1.1", "172.32.0.1", "100.128.0.1"]) {
    assert.equal(isBlockedAddress(ip), false, ip);
  }
});

test("IPv6 loopback, unique-local, link-local and multicast are blocked", () => {
  for (const ip of ["::1", "::", "fc00::1", "fd12:3456::1", "fe80::1", "ff02::1", "2001:db8::1"]) {
    assert.equal(isBlockedAddress(ip), true, ip);
  }
});

test("IPv4 hidden inside IPv6 is checked as IPv4", () => {
  for (const ip of ["::ffff:127.0.0.1", "::ffff:7f00:1", "::ffff:169.254.169.254", "64:ff9b::10.0.0.1", "::10.0.0.1"]) {
    assert.equal(isBlockedAddress(ip), true, ip);
  }
  assert.equal(isBlockedAddress("::ffff:8.8.8.8"), false);
});

test("public IPv6 addresses are allowed", () => {
  assert.equal(isBlockedAddress("2606:4700:4700::1111"), false);
});

test("non-addresses are refused", () => {
  assert.equal(isBlockedAddress("not-an-ip"), true);
});

test("validateUrl: https only, no credentials, standard port, public host", () => {
  assert.equal(validateUrl("https://github.com/a/b/releases/download/v1/app.apk").hostname, "github.com");
  const cases: [string, string][] = [
    ["http://github.com/app.apk", "url_not_https"],
    ["ftp://example.org/app.apk", "url_not_https"],
    ["not a url", "url_invalid"],
    ["https://user:pass@example.org/app.apk", "url_invalid"],
    ["https://example.org:8443/app.apk", "url_blocked"],
    ["https://127.0.0.1/app.apk", "url_blocked"],
    ["https://[::1]/app.apk", "url_blocked"],
    ["https://169.254.169.254/latest/meta-data/", "url_blocked"],
    ["https://localhost/app.apk", "url_blocked"],
    ["https://printer.local/app.apk", "url_blocked"],
    ["https://intranet/app.apk", "url_blocked"],
  ];
  for (const [url, code] of cases) {
    assert.throws(() => validateUrl(url), (e: { code?: string }) => e.code === code, url);
  }
});

test("safeLookup refuses a name that resolves to a private address", async () => {
  // "localhost" resolves to 127.0.0.1 / ::1 without any network access.
  const err = await new Promise<unknown>((resolve) => safeLookup("localhost", {}, (e) => resolve(e)));
  assert.equal((err as { code?: string })?.code, "url_blocked");
});

test("downloadTo never connects to a blocked address", async () => {
  await assert.rejects(downloadTo("https://127.0.0.1/app.apk", "/dev/null"), { code: "url_blocked" });
});
