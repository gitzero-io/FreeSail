import { assertEquals, assertRejects } from "jsr:@std/assert@1";
import { compareVersions, knowsSite, newestOnSite, reader, SiteError } from "./sites.ts";

const pages = (p: Record<string, string>) => (url: string) => url in p ? Promise.resolve(p[url]) : Promise.reject(new Error(`unexpected ${url}`));

Deno.test("versions compare by their numbers", () => {
  const less: [string, string][] = [["1.9.9", "1.22.2"], ["3.0.9.2", "3.0.24"], ["2_0", "2_0_2"], ["4-46-00", "4-53-08"], ["2609b", "2612"]];
  for (const [a, b] of less) {
    assertEquals(compareVersions(a, b) < 0, true, `${a} < ${b}`);
    assertEquals(compareVersions(b, a) > 0, true, `${b} > ${a}`);
  }
  assertEquals(compareVersions("v2.0", "2.0.0"), 0);
});

// The listed link, what the site answers (shortened from 2027-01-01), and the newest link.
const CASES: [name: string, listed: string, site: Record<string, string>, version: string, url: string][] = [
  ["Firefox: every version in the link", "https://ftp.mozilla.org/pub/firefox/releases/161.0/mac/en-US/Firefox%20161.0.dmg",
    { "https://product-details.mozilla.org/1.0/firefox_versions.json": '{"FIREFOX_NIGHTLY":"164.0a1","LATEST_FIREFOX_VERSION":"162.0.2"}' },
    "162.0.2", "https://ftp.mozilla.org/pub/firefox/releases/162.0.2/mac/en-US/Firefox%20162.0.2.dmg"],
  ["VLC: the highest folder, not the last in the alphabet", "https://download.videolan.org/pub/videolan/vlc/3.0.9.2/win64/vlc-3.0.9.2-win64.exe",
    { "https://download.videolan.org/pub/videolan/vlc/": '<a href="3.0.24/">a</a><a href="3.0.9.2/">b</a><a href="last/">c</a>' },
    "3.0.24", "https://download.videolan.org/pub/videolan/vlc/3.0.24/win64/vlc-3.0.24-win64.exe"],
  ["RetroArch: folders with a full path", "https://buildbot.libretro.com/stable/1.21.0/android/RetroArch_ra32.apk",
    { "https://buildbot.libretro.com/stable/": '<a href="/stable/1.9.9/">x</a><a href="/stable/1.22.2/">x</a>' },
    "1.22.2", "https://buildbot.libretro.com/stable/1.22.2/android/RetroArch_ra32.apk"],
  ["Kodi: test versions don't count", "https://mirrors.kodi.tv/releases/android/arm/kodi-21.2-Omega-armeabi-v7a.apk",
    { "https://mirrors.kodi.tv/releases/android/arm/": "kodi-21.3-Omega-armeabi-v7a.apk kodi-22.0-Piers_rc2-armeabi-v7a.apk" },
    "21.3-Omega", "https://mirrors.kodi.tv/releases/android/arm/kodi-21.3-Omega-armeabi-v7a.apk"],
  ["ScummVM: folder and file differ, the processor stays", "https://downloads.scummvm.org/frs/scummvm/2026.3.0/scummvm-2026.3.0-android-armeabi-v7a.apk",
    {
      "https://downloads.scummvm.org/frs/scummvm/": '<a href="2.9.1/"></a><a href="2026.4.0/"></a>',
      "https://downloads.scummvm.org/frs/scummvm/2026.4.0/": '<a href="scummvm-2026.4.1-android-arm64-v8a.apk"></a><a href="scummvm-2026.4.0-android-armeabi-v7a.apk"></a><a href="scummvm-2026.4.1-android-armeabi-v7a.apk"></a>',
    }, "2026.4.1", "https://downloads.scummvm.org/frs/scummvm/2026.4.0/scummvm-2026.4.1-android-armeabi-v7a.apk"],
  ["Stremio: the page's link, for the same processor", "https://dl.strem.io/android/v1.9.0-androidTV/com.stremio.one-1.9.0-1-arm64-v8a.apk",
    { "https://www.stremio.com/downloads": "https://dl.strem.io/android/v1.10.0-rc.18-androidTV/com.stremio.one-1.10.0-rc.18-23-arm64-v8a.apk https://dl.strem.io/android/v1.10.4-androidTV/com.stremio.one-1.10.4-32-x86.apk https://dl.strem.io/android/v1.10.4-androidTV/com.stremio.one-1.10.4-33-arm64-v8a.apk" },
    "1.10.4", "https://dl.strem.io/android/v1.10.4-androidTV/com.stremio.one-1.10.4-33-arm64-v8a.apk"],
  ["GitLab packages: failed ones don't count", "https://gitlab.com/api/v4/projects/a%2Fb/packages/generic/app/0.10.0/App-0.10.0.apk",
    { "https://gitlab.com/api/v4/projects/a%2Fb/packages?package_name=app&order_by=created_at&sort=desc&per_page=20": '[{"name":"app","version":"0.11.0","status":"error"},{"name":"app","version":"0.10.1","status":"default"}]' },
    "0.10.1", "https://gitlab.com/api/v4/projects/a%2Fb/packages/generic/app/0.10.1/App-0.10.1.apk"],
  ["a file on a branch: its newest commit", `https://raw.githubusercontent.com/o/r/${"a".repeat(40)}/tv/app.apk`,
    { "https://api.github.com/repos/o/r/commits?path=tv/app.apk&per_page=1": `[{"sha":"${"b".repeat(40)}"}]` },
    "b".repeat(40), `https://raw.githubusercontent.com/o/r/${"b".repeat(40)}/tv/app.apk`],
];
for (const [name, listed, site, version, url] of CASES) {
  Deno.test(name, async () => {
    assertEquals(knowsSite(listed), true);
    assertEquals(await newestOnSite(listed, pages(site)), { version, url });
  });
}

Deno.test("a page that says nothing, or something odd, gives no version", async () => {
  const vlc = "https://download.videolan.org/pub/videolan/vlc/3.0.24/win64/vlc-3.0.24-win64.exe";
  assertEquals(await newestOnSite(vlc, () => Promise.resolve("<html>maintenance</html>")), null);
  const firefox = "https://ftp.mozilla.org/pub/firefox/releases/162.0/win64/en-US/a.exe";
  assertEquals(await newestOnSite(firefox, () => Promise.resolve('{"LATEST_FIREFOX_VERSION":"../../evil"}')), null);
  assertEquals(knowsSite("https://pixeldrain.com/api/filesystem/jWaeB8aA"), false);
});

Deno.test("the GitHub token only goes to GitHub, and a page that fails is an error", async () => {
  const sent: Record<string, string | null> = {};
  const f = ((u: string, i: RequestInit) => {
    sent[new URL(u).hostname] = new Headers(i.headers).get("authorization");
    return Promise.resolve(new Response("x", { status: u.includes("bad") ? 500 : 200 }));
  }) as typeof fetch;
  const get = reader(f, AbortSignal.timeout(1000), "secret");
  await get("https://api.github.com/x");
  await get("https://example.org/x");
  assertEquals(sent, { "api.github.com": "Bearer secret", "example.org": null });
  await assertRejects(() => get("https://example.org/bad"), SiteError, "site_http_500");
});
