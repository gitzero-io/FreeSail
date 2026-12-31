import { assertEquals, assertRejects } from "jsr:@std/assert@1";
import { lookForBuilds, otherBuilds, releaseLink, splitAbi } from "./builds.ts";

const a = (name: string) => ({ name, browser_download_url: `https://github.com/x/y/releases/download/v1/${name}`, size: 1 });
const abis = (names: string[], listed: string) => otherBuilds(names.map(a), listed).map((b) => b.abi).sort();

Deno.test("builds: the processor in a file name", () => {
  const of = (n: string) => splitAbi(n).abi;
  assertEquals(of("nova-6.6.12-arm64-v8a-release.apk"), "arm64-v8a");
  assertEquals(of("cobalt-arm64.apk"), "arm64-v8a");
  assertEquals(of("cobalt-arm.apk"), "armeabi-v7a");
  assertEquals(of("VLC-Android-3.7.1-armeabi-v7a.apk"), "armeabi-v7a");
  assertEquals(of("LocalSend-1.19.1-android-arm32v7.apk"), "armeabi-v7a");
  assertEquals(of("LocalSend-1.19.1-android-arm64v8.apk"), "arm64-v8a");
  assertEquals(of("app_x86_64.apk"), "x86_64");
  assertEquals(of("app-x86.apk"), "x86");
  assertEquals(of("Bravearm64Universal.apk"), "universal");
  assertEquals(of("Alarm-Charm.apk"), null);
});

Deno.test("builds: every processor beside the listed file (SmartTube)", () => {
  const files = ["arm64-v8a", "armeabi-v7a", "universal", "x86"].map((x) => `SmartTube_stable_32.97_${x}.apk`);
  assertEquals(abis(files, files[2]), ["arm64-v8a", "armeabi-v7a", "x86"]);
  assertEquals(abis(files, files[0]), ["armeabi-v7a", "universal", "x86"]);
});

Deno.test("builds: a file without a processor in its name runs on all of them", () => {
  assertEquals(abis(["app.apk", "app-arm64.apk"], "app-arm64.apk"), ["universal"]);
  assertEquals(abis(["app.apk", "app-arm64.apk"], "app.apk"), ["arm64-v8a"]);
});

Deno.test("builds: another flavour, version or kind of file is not a build of this one", () => {
  assertEquals(abis(["v2rayNG_2.3.15_arm64-v8a.apk", "v2rayNG_2.3.15-fdroid_armeabi-v7a.apk"], "v2rayNG_2.3.15_arm64-v8a.apk"), []);
  assertEquals(abis(["app-arm64.apk", "app-debug-x86.apk", "app-x86.zip"], "app-arm64.apk"), []);
});

Deno.test("builds: two files for one processor count as none", () => {
  assertEquals(abis(["app-x86.apk", "app-arm64.apk", "app_arm64-v8a.apk"], "app-x86.apk"), []);
});

Deno.test("builds: release links", () => {
  assertEquals(releaseLink("https://github.com/x/y/releases/download/v1%2B2/a%2Bb.apk"), { repo: "x/y", tag: "v1+2", file: "a+b.apk" });
  assertEquals(releaseLink("https://example.org/a.apk"), null);
});

Deno.test("builds: asks GitHub for that release, and keeps only files from it", async () => {
  let asked = "";
  const answer = (status: number, body: unknown = {}) => ((u: string) => {
    asked = u;
    return Promise.resolve(new Response(JSON.stringify(body), { status }));
  }) as unknown as typeof fetch;
  const assets = [a("app-x86.apk"), { ...a("app-arm64.apk") }, { name: "app-universal.apk", browser_download_url: "https://evil.example/app.apk", size: 1 }];
  const url = "https://github.com/x/y/releases/download/v1%2B2/app-x86.apk";
  assertEquals(await lookForBuilds(url, undefined, answer(200, { assets })), [{ abi: "arm64-v8a", url: "https://github.com/x/y/releases/download/v1/app-arm64.apk" }]);
  assertEquals(asked, "https://api.github.com/repos/x/y/releases/tags/v1%2B2");
  assertEquals(await lookForBuilds(url, undefined, answer(404)), []);
  await assertRejects(() => lookForBuilds(url, undefined, answer(403)), Error, "github_http_403");
});
