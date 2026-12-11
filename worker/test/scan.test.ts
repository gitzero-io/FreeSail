import assert from "node:assert/strict";
import { test } from "node:test";
import { virusTotalUrl } from "../src/scan.ts";

test("only VirusTotal upload addresses are accepted, always over https", () => {
  assert.equal(virusTotalUrl("http://www.virustotal.com/_ah/upload/x/").href, "https://www.virustotal.com/_ah/upload/x/");
  assert.equal(virusTotalUrl("https://bigfiles.virustotal.com/up?x=1").hostname, "bigfiles.virustotal.com");
  for (const bad of [
    "https://notvirustotal.com/", "https://virustotal.com.evil.example/",
    "https://evil.example/", "https://www.virustotal.com.evil.example/", "https://www.virustotal.com@evil.example/",
    "https://www.virustotal.com:8443/", "http://www.virustotal.com:8080/", "ftp://www.virustotal.com/", "", undefined, null,
  ]) assert.throws(() => virusTotalUrl(bad), String(bad));
});
