import { assertEquals } from "jsr:@std/assert@1";
import { cleanVersion, githubRepo, publicUrl, validateDownload, validateProject, versionFromUrl } from "./project.ts";
import { releaseFile, repoFacts } from "./github.ts";

const file = { kind: "file", url: "https://github.com/me/app/releases/download/v1.2.0/App-x64.exe" };
const codes = (body: unknown) => validateProject(body).errors.map((e) => `${e.field}:${e.code}`);

Deno.test("a file from GitHub: the project is its repository", () => {
  const { input, errors } = validateProject({ name: "My App", description: "Does things.", tags: ["Tools"], download: file });
  assertEquals(errors, []);
  assertEquals([input!.source_url, input!.tags, input!.separate, input!.app_id], ["https://github.com/me/app", ["tools"], false, undefined]);
  assertEquals(input!.download, { ...file, kind: "file", platform: undefined, arch: undefined, version_name: undefined });
});

Deno.test("all problems at once; adding to a project needs no details", () => {
  assertEquals(codes({ download: { kind: "file", url: "http://x.org/a.exe" } }),
    ["download.url:url_not_https", "name:name_length", "description:description_missing"]);
  assertEquals(codes({ app_id: "5eed0001-0000-4000-8000-000000000001", download: file }), []);
  assertEquals(codes({ app_id: "1 or 1=1", download: file }), ["app_id:project_not_found"]);
  assertEquals(codes(null), ["download.kind:download_kind_invalid", "name:name_length", "description:description_missing"]);
  assertEquals(codes({ name: "A", description: "b", project_url: "javascript:alert(1)", icon_url: "http://x.org/i.png", download: file }),
    ["project_url:url_not_https", "icon_url:icon_url_invalid"]);
});

Deno.test("store pages: only the system's own stores", () => {
  const ok = (platform: string, url: string) => validateDownload({ kind: "store", platform, url }).errors.map((e) => e.code);
  assertEquals(ok("ios", "https://apps.apple.com/us/app/x/id123"), []);
  assertEquals(ok("ios", "https://testflight.apple.com/join/abc"), []);
  assertEquals(ok("linux", "https://flathub.org/apps/org.x.Y"), []);
  assertEquals(ok("ios", "https://apps.apple.com.evil.org/id123"), ["store_not_supported"]);
  assertEquals(ok("windows", "https://apps.apple.com/app/id1"), ["store_not_supported"]);
  assertEquals(ok("web", "https://x.org"), ["platform_invalid"]);
  assertEquals(ok("android", "https://play.google.com/x"), ["platform_invalid"]);
  assertEquals(ok("constructor", "https://x.org"), ["platform_invalid"]);
  // A processor or a system typed for a link or a website is ignored.
  assertEquals(validateDownload({ kind: "web", platform: "ios", arch: "x64", url: "https://x.org" }).download,
    { kind: "web", platform: "web", url: "https://x.org/", arch: undefined, version_name: undefined });
});

Deno.test("only public addresses", () => {
  for (const u of ["https://127.0.0.1/a", "https://[::1]/a", "https://localhost/a", "https://nas.local/a", "https://x.internal/", "https://a:b@x.org/", "https://x.org:8443/", "ftp://x.org/", "https://0x7f.1/", "", 5, `https://x.org/${"a".repeat(2000)}`]) {
    assertEquals(publicUrl(u), null, String(u));
  }
  assertEquals(publicUrl(" https://X.org/a b "), "https://x.org/a%20b");
});

Deno.test("versions", () => {
  assertEquals(versionFromUrl(file.url), "1.2.0");
  assertEquals(versionFromUrl("https://github.com/me/app/releases/download/nightly/a.exe"), null);
  assertEquals(versionFromUrl("https://x.org/v1/a.exe"), null);
  assertEquals(versionFromUrl("https://github.com/me/app/releases/download/%zz/a.exe"), null);
  assertEquals([cleanVersion("v2026.1-beta.2"), cleanVersion("1 best app"), cleanVersion("<b>1"), cleanVersion("version")], ["2026.1-beta.2", null, null, null]);
});

Deno.test("GitHub repositories in links", () => {
  assertEquals(githubRepo("https://github.com/Me/App.git"), "Me/App");
  assertEquals(githubRepo("https://github.com/me"), null);
  assertEquals(githubRepo("https://github.com.evil.org/me/app"), null);
  assertEquals(githubRepo("https://evil.org/https://github.com/me/app"), null);
});

const reply = (status: number, body: unknown) => (() => Promise.resolve(new Response(JSON.stringify(body), { status }))) as typeof fetch;

Deno.test("a 'latest' link is pinned to its release, by exact name", async () => {
  const rel = { tag_name: "v2", assets: [{ name: "App.exe", browser_download_url: "https://github.com/me/app/releases/download/v2/App.exe", size: 1 }] };
  assertEquals(await releaseFile("me/app", "App.exe", undefined, reply(200, rel)), rel.assets[0].browser_download_url);
  assertEquals(await releaseFile("me/app", "Other.exe", undefined, reply(200, rel)), null);
  assertEquals(await releaseFile("me/app", "App.exe", undefined, reply(404, {})), null);
});

Deno.test("forks are told apart; no answer is not 'fine'", async () => {
  assertEquals(await repoFacts("me/app", undefined, reply(200, { fork: true })), "forked_repository");
  assertEquals(await repoFacts("me/app", undefined, reply(200, { fork: false })), null);
  assertEquals(await repoFacts("me/app", undefined, reply(403, {})), "repository_unchecked");
  assertEquals(await repoFacts("me/app", undefined, reply(200, {})), "repository_unchecked");
  assertEquals(await repoFacts("me/app", undefined, (() => Promise.reject(new Error("x"))) as typeof fetch), "repository_unchecked");
});
