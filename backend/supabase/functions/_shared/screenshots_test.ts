import { assertEquals } from "jsr:@std/assert@1";
import { findScreenshots, imageSize, looksLikeScreen, readmePictures, storeSet } from "./screenshots.ts";

function png(w: number, h: number) {
  const b = new Uint8Array(40), v = new DataView(b.buffer);
  v.setUint32(0, 0x89504e47); v.setUint32(4, 0x0d0a1a0a); v.setUint32(16, w); v.setUint32(20, h);
  return b;
}

Deno.test("reads the size of PNG, JPEG and WebP", () => {
  assertEquals(imageSize(png(1920, 1080)), { w: 1920, h: 1080 });
  assertEquals(imageSize(new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 4, 1, 2, 0xff, 0xc2, 0, 17, 8, 4, 56, 7, 128, 3, 0, 0, 0])), { w: 1920, h: 1080 });
  const webp = new Uint8Array(30); webp.set(new TextEncoder().encode("RIFF")); webp.set(new TextEncoder().encode("WEBPVP8X"), 8);
  webp.set([0x7f, 7, 0, 0x37, 4, 0], 24);
  assertEquals(imageSize(webp), { w: 1920, h: 1080 });
  assertEquals(imageSize(new TextEncoder().encode("<svg xmlns=...>  not a picture we use   ")), null);
  assertEquals(imageSize(new Uint8Array()), null);
});

Deno.test("a screen's shape", () => {
  assertEquals(looksLikeScreen({ w: 1080, h: 2400 }, true), true);
  assertEquals(looksLikeScreen({ w: 512, h: 512 }, true), false);
  assertEquals(looksLikeScreen({ w: 1280, h: 200 }, true), false);
  assertEquals(looksLikeScreen({ w: 800, h: 450 }, false), false);
  assertEquals(looksLikeScreen({ w: 1920, h: 1080 }, false), true);
});

Deno.test("store pictures: TV first, one language, in order", () => {
  const f = "fastlane/metadata/android";
  assertEquals(storeSet([`${f}/de-DE/images/phoneScreenshots/1.png`, `${f}/en-US/images/phoneScreenshots/10.png`, `${f}/en-US/images/phoneScreenshots/2.png`, `${f}/en-US/images/icon.png`]),
    [`${f}/en-US/images/phoneScreenshots/2.png`, `${f}/en-US/images/phoneScreenshots/10.png`]);
  assertEquals(storeSet([`${f}/en-US/images/phoneScreenshots/1.png`, `${f}/en-US/images/tvScreenshots/1.png`]), [`${f}/en-US/images/tvScreenshots/1.png`]);
});

Deno.test("README pictures: this repository's, and no logos", () => {
  const md = `<img src="docs/logo.png">\n![badge](https://img.shields.io/x.png)\n## Screenshots\n![Home](docs/a%20b.png)\n<img alt="x" src="https://github.com/me/app/raw/main/docs/c.png">
![other](https://raw.githubusercontent.com/someone/else/main/docs/c.png)\n![up](../../docs/c.png)\n<img src="https://github.com/user-attachments/assets/01234567-89ab-cdef-0123-456789abcdef">\n![js](javascript:alert(1))`;
  assertEquals(readmePictures(md, "Me/App", "README.md", new Set(["docs/logo.png", "docs/a b.png", "docs/c.png"])), [
    { path: "docs/a b.png", named: true }, { path: "docs/c.png", named: true },
    { url: "https://github.com/user-attachments/assets/01234567-89ab-cdef-0123-456789abcdef", named: true }]);
});

const SHA = "a".repeat(40);
function github(files: string[], o: { fork?: boolean; readme?: string; status?: number } = {}) {
  const asked: { url: string; auth: string | null }[] = [];
  const f = ((url: string, init?: RequestInit) => {
    asked.push({ url, auth: new Headers(init?.headers).get("authorization") });
    const j = (x: unknown) => Promise.resolve(new Response(JSON.stringify(x), { status: o.status ?? 200 }));
    if (url.endsWith("/repos/me/app")) return j({ full_name: "me/app", fork: !!o.fork });
    if (url.endsWith("/commits/HEAD")) return j({ sha: SHA });
    if (url.includes("/git/trees/")) return j({ tree: files.map((path) => ({ path, type: "blob", size: 1000 })) });
    if (url.endsWith("README.md")) return Promise.resolve(new Response(o.readme ?? ""));
    return Promise.resolve(new Response(png(1920, 1080)));
  }) as typeof fetch;
  return { f, asked };
}

Deno.test("finds them, tied to a commit; the token stays with GitHub's API", async () => {
  const g = github(["README.md", ...Array.from({ length: 9 }, (_, i) => `screenshots/${i}.png`)]);
  const r = await findScreenshots("me/app", "secret", g.f);
  assertEquals([r.outcome, r.urls.length, r.urls[0]], ["found", 6, `https://raw.githubusercontent.com/me/app/${SHA}/screenshots/0.png`]);
  assertEquals(g.asked.every((a) => (a.auth !== null) === a.url.startsWith("https://api.github.com/")), true);
});

Deno.test("a library's drawing, a fork, and a missing repository give nothing", async () => {
  assertEquals(await findScreenshots("me/app", undefined, github(["android_webview/docs/images/webview_full_screen.png"]).f), { outcome: "none", urls: [] });
  assertEquals(await findScreenshots("me/app", undefined, github(["screenshots/1.png"], { fork: true }).f), { outcome: "fork", urls: [] });
  assertEquals(await findScreenshots("me/app", undefined, github([], { status: 404 }).f), { outcome: "gone", urls: [] });
});
