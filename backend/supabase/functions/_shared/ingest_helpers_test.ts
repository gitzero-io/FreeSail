import { assertEquals } from "jsr:@std/assert@1";
import { chooseAsset, parseRepo } from "./github.ts";
import { validatePost } from "./validate.ts";

const a = (name: string) => ({ name, browser_download_url: `https://github.com/x/y/releases/download/v1/${name}`, size: 1 });

Deno.test("GitHub: picks the release build over the debug build (Jellyfin)", () => {
  const r = chooseAsset([a("jellyfin-androidtv-v0.20.2-debug.apk"), a("jellyfin-androidtv-v0.20.2-release.apk")], "v0.20.2");
  assertEquals(r.ok && r.asset.name, "jellyfin-androidtv-v0.20.2-release.apk");
});

Deno.test("GitHub: picks the universal APK among per-CPU builds (Nova)", () => {
  const r = chooseAsset(
    ["arm64-v8a", "armeabi-v7a", "universal", "x86", "x86_64"].map((abi) => a(`nova-6.6.12-${abi}-release.apk`)),
    "v6.6.12",
  );
  assertEquals(r.ok && r.asset.name, "nova-6.6.12-universal-release.apk");
});

Deno.test("GitHub: picks the only build not tied to a CPU (TV Bro)", () => {
  const r = chooseAsset([
    a("tvbro-3.1.1-generic-geckoExcluded.apk"),
    a("tvbro-3.1.1-generic-geckoIncluded-arm64-v8a.apk"),
    a("tvbro-3.1.1-generic-geckoIncluded-armeabi-v7a.apk"),
  ], "v3.1.1");
  assertEquals(r.ok && r.asset.name, "tvbro-3.1.1-generic-geckoExcluded.apk");
});

Deno.test("GitHub: asks the poster when it can't tell (Moonlight root/nonRoot)", () => {
  const r = chooseAsset([a("app-nonRoot-release.apk"), a("app-root-release.apk")], "v12.2");
  assertEquals(r.ok, false);
  assertEquals(!r.ok && r.options, ["app-nonRoot-release.apk", "app-root-release.apk"]);
  const picked = chooseAsset([a("app-nonRoot-release.apk"), a("app-root-release.apk")], "v12.2", "app-nonRoot-release.apk");
  assertEquals(picked.ok && picked.asset.name, "app-nonRoot-release.apk");
});

Deno.test("GitHub: no APK attached", () => {
  const r = chooseAsset([{ ...a("source.zip") }], "v1");
  assertEquals(!r.ok && r.code, "github_no_apk");
});

Deno.test("GitHub: repo formats", () => {
  assertEquals(parseRepo("jellyfin/jellyfin-androidtv"), "jellyfin/jellyfin-androidtv");
  assertEquals(parseRepo("https://github.com/jellyfin/jellyfin-androidtv"), "jellyfin/jellyfin-androidtv");
  assertEquals(parseRepo("https://github.com/jellyfin/jellyfin-androidtv/releases"), "jellyfin/jellyfin-androidtv");
  assertEquals(parseRepo("not a repo"), null);
});

const good = {
  source: { type: "apk_url", url: "https://example.org/app.apk" },
  name: "My App", description: "Does things.", tags: ["Tools", "tools", "media"], preview_urls: [],
};

Deno.test("validate: a good post passes and tags are de-duplicated", () => {
  const r = validatePost(good);
  assertEquals(r.errors, []);
  assertEquals(r.input?.tags, ["tools", "media"]);
});

Deno.test("validate: an empty name is allowed (the APK label fills it in)", () => {
  const r = validatePost({ source: { type: "apk_url", url: "https://example.org/app.apk" }, name: "", tags: [] });
  assertEquals(r.errors, []);
});

Deno.test("validate: every limit from the spec is enforced, all reported at once", () => {
  const r = validatePost({
    source: { type: "apk_url", url: "http://example.org/app.apk" },
    name: "n".repeat(81),
    description: "x".repeat(301),
    tags: ["a", "b", "c", "d"],
    cover_url: "javascript:alert(1)",
    preview_urls: Array(7).fill("https://example.org/p.png"),
    requested_code: "1234",
  });
  assertEquals(r.errors.map((e) => e.code).sort(), [
    "code_invalid", "cover_url_invalid", "description_length", "name_length", "too_many_previews", "too_many_tags",
    "url_not_https",
  ]);
});
