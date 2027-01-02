import { assertEquals } from "jsr:@std/assert@1";
import { detect, type Source, tagShape } from "./tracker.ts";
import { remembering, watch, type Watched } from "./watch.ts";

const answers = (a: Record<string, { status?: number; body?: unknown; headers?: Record<string, string> }>) => {
  const calls: string[] = [];
  const f = ((u: string | URL | Request, i?: RequestInit) => {
    const key = `${i?.method === "HEAD" ? "HEAD " : ""}${u}`;
    calls.push(key);
    const r = a[key];
    return Promise.resolve(new Response(r?.body === undefined ? null : typeof r.body === "string" ? r.body : JSON.stringify(r.body), { status: r ? r.status ?? 200 : 404, headers: r?.headers }));
  }) as typeof fetch;
  return { f, calls };
};
const w = (d: Partial<Watched>): Watched => ({ download_id: "1", kind: "file", url: "", version_name: null, file_size: null, ...d });
const release = (repo: string, tag: string, names: string[], more = {}) => ({
  tag_name: tag, assets: names.map((name) => ({ name, size: 1, browser_download_url: `https://github.com/${repo}/releases/download/${tag}/${name}` })), ...more,
});
const none = { seen: null, url: null, note: null, error: null };
const gh = (path: string) => `https://api.github.com/repos/${path}`;

Deno.test("a computer file: the same file of the newer release, for the same processor", async () => {
  const { f } = answers({ [gh("o/app/releases/latest")]: { body: release("o/app", "v1.3", ["app-1.3-x86.exe", "app-1.3-x64.exe", "app-1.3.dmg"]) } });
  const url = "https://github.com/o/app/releases/download/v1.2/app-1.2-x64.exe";
  assertEquals(await watch(w({ url }), { fetch: f }), { ...none, seen: "1.3", url: "https://github.com/o/app/releases/download/v1.3/app-1.3-x64.exe" });
});

Deno.test("a release without that file is for a person to look at; another processor's file isn't taken", async () => {
  const { f } = answers({ [gh("o/app/releases/latest")]: { body: release("o/app", "v1.3", ["app-1.3-x86.exe"]) } });
  assertEquals(await watch(w({ url: "https://github.com/o/app/releases/download/v1.2/app-1.2-x64.exe" }), { fetch: f }), { ...none, seen: "1.3", note: "file_missing_in_release" });
});

Deno.test("nothing new, and an older 'latest', change nothing", async () => {
  for (const tag of ["v1.2", "v1.1"]) {
    const { f } = answers({ [gh("o/app/releases/latest")]: { body: release("o/app", tag, ["app.exe"]) } });
    assertEquals(await watch(w({ url: "https://github.com/o/app/releases/download/v1.2/app.exe" }), { fetch: f }), { ...none, seen: tag.slice(1) });
  }
});

Deno.test("one repository, two products: the other one's release isn't an update (Ente)", async () => {
  const site = (newest: string) => answers({
    [gh("ente/ente/releases/latest")]: { body: release("ente/ente", "photos-v5.0.0", ["ente-photos-v5.0.0.apk"]) },
    [gh("ente/ente/releases?per_page=50")]: { body: [release("ente/ente", "photos-v5.0.0", ["ente-photos-v5.0.0.apk"]), release("ente/ente", newest, [`ente-${newest}.apk`, `ente-${newest}.dmg`]), release("ente/ente", "auth-v4.4.9", [])] },
  }).f;
  const url = "https://github.com/ente/ente/releases/download/auth-v4.4.27/ente-auth-v4.4.27.dmg";
  assertEquals(await watch(w({ url }), { fetch: site("auth-v4.4.27") }), { ...none, seen: "4.4.27" });
  assertEquals((await watch(w({ url }), { fetch: site("auth-v4.5.0") })).url, "https://github.com/ente/ente/releases/download/auth-v4.5.0/ente-auth-v4.5.0.dmg");
  const src: Source = { source_id: "1", kind: "github_release", locator: "ente/ente", asset_name: "ente-auth-v4.4.27.apk", last_seen: "auth-v4.4.27", etag: 'W/"old"' };
  const d = await detect(src, { fetch: site("auth-v4.5.0") });
  assertEquals([d.seen, d.detail.asset, d.hold, d.etag], ["auth-v4.5.0", "ente-auth-v4.5.0.apk", null, ""]);
  assertEquals(tagShape("v2026.12.0-bwpm") === tagShape("v2026.12.1-bwa"), false);
  assertEquals(tagShape("THUNDERBIRD_26_1"), tagShape("THUNDERBIRD_27_0"));
});

Deno.test("a project with only pre-releases is followed through them; drafts never", async () => {
  const { f } = answers({ [gh("o/a/releases?per_page=50")]: { body: [release("o/a", "v3-beta", ["a.apk"], { draft: true, prerelease: true }), release("o/a", "v2-beta", ["a.apk"], { prerelease: true })] } });
  const d = await detect({ source_id: "1", kind: "github_release", locator: "o/a", asset_name: "a.apk", last_seen: "v1-beta", etag: null }, { fetch: f });
  assertEquals([d.seen, d.error], ["v2-beta", null]);
});

Deno.test("a developer's site: newer only when the file is there", async () => {
  const url = "https://download.videolan.org/pub/videolan/vlc/3.0.24/win64/vlc-3.0.24-win64.exe";
  const next = url.replaceAll("3.0.24", "3.0.25");
  const index = { "https://download.videolan.org/pub/videolan/vlc/": { body: '<a href="3.0.25/">' } };
  assertEquals((await watch(w({ url, version_name: "3.0.24" }), { fetch: answers({ ...index, [`HEAD ${next}`]: {} }).f })).url, next);
  assertEquals(await watch(w({ url, version_name: "3.0.24" }), { fetch: answers(index).f }), { ...none, seen: "3.0.25", note: "file_missing_in_release" });
});

Deno.test("any other link: another size means the file changed", async () => {
  const at = (n: string) => answers({ "HEAD https://example.org/a.exe": { headers: { "content-length": n } } }).f;
  assertEquals((await watch(w({ url: "https://example.org/a.exe", file_size: 5 }), { fetch: at("5") })).note, null);
  assertEquals((await watch(w({ url: "https://example.org/a.exe", file_size: 5 }), { fetch: at("6") })).note, "file_changed");
});

Deno.test("stores: the version, or gone", async () => {
  const id = "a".repeat(32);
  const { f } = answers({
    "https://itunes.apple.com/lookup?id=5&country=us": { body: { resultCount: 1, results: [{ version: "3.1" }] } },
    "https://itunes.apple.com/lookup?id=6&country=de": { body: { resultCount: 0, results: [] } },
    "https://addons.mozilla.org/api/v5/addons/addon/x/": { body: { current_version: { version: "1.2" } } },
    [`https://microsoftedge.microsoft.com/addons/getproductdetailsbycrxid/${id}`]: { body: { version: "9" } },
  });
  const s = (url: string) => watch(w({ kind: "store", url }), { fetch: f });
  assertEquals(await s("https://apps.apple.com/app/id5"), { ...none, seen: "3.1" });
  assertEquals(await s("https://apps.apple.com/de/app/name/id6"), { ...none, error: "gone_from_store" });
  assertEquals(await s("https://addons.mozilla.org/firefox/addon/x/"), { ...none, seen: "1.2" });
  assertEquals(await s("https://addons.mozilla.org/firefox/addon/y/"), { ...none, error: "gone_from_store" });
  assertEquals(await s(`https://microsoftedge.microsoft.com/addons/detail/${id}`), { ...none, seen: "9" });
  const chrome = (to: string) => (() => Promise.resolve(Object.defineProperty(new Response("x"), "url", { value: to }))) as typeof fetch;
  const ext = `https://chromewebstore.google.com/detail/${id}`;
  assertEquals((await watch(w({ kind: "store", url: ext }), { fetch: chrome(`https://chromewebstore.google.com/detail/name/${id}`) })).error, null);
  assertEquals((await watch(w({ kind: "store", url: ext }), { fetch: chrome(`https://chromewebstore.google.com/detail/empty-title/${id}`) })).error, "gone_from_store");
});

Deno.test("websites: one that turns robots away is there, one that fails isn't", async () => {
  const at = (status: number) => answers({ "https://game.example/": { status } }).f;
  assertEquals((await watch(w({ kind: "web", url: "https://game.example/" }), { fetch: at(403) })).error, null);
  assertEquals((await watch(w({ kind: "web", url: "https://game.example/" }), { fetch: at(500) })).error, "http_500");
  assertEquals((await watch(w({ kind: "web", url: "https://game.example/" }), { fetch: () => Promise.reject(new TypeError()) })).error, "unreachable");
});

Deno.test("files of one release ask GitHub once", async () => {
  const { f, calls } = answers({ [gh("o/app/releases/latest")]: { body: release("o/app", "v1", ["a.exe", "a.dmg"]) } });
  const once = remembering(f);
  await Promise.all(["a.exe", "a.dmg"].map((n) => watch(w({ url: `https://github.com/o/app/releases/download/v1/${n}` }), { fetch: once })));
  assertEquals(calls.length, 1);
});

Deno.test("a large page that is closed unread doesn't hold anything up", async () => {
  const endless = () => new ReadableStream({ pull: (c) => c.enqueue(new Uint8Array(65_536)) });
  const f = (() => Promise.resolve(new Response(endless()))) as typeof fetch;
  const late = new Promise<string>((r) => { const t = setTimeout(() => r("hung"), 1000); Deno.unrefTimer(t); });
  const got = await Promise.race([late, watch(w({ kind: "web", url: "https://game.example/" }), { fetch: remembering(f) })]);
  assertEquals(got, none);
});
