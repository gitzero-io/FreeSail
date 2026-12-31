// Builds the rich share pages: for every live app, a/<code>/index.html (the share
// page with the app's own link-preview tags) and a/<code>/card.jpg (its preview
// picture). Link previews (Discord, WhatsApp, Telegram, Slack...) don't run
// JavaScript, so each app needs a real page with its tags in it.
//
//   node scripts/share/build.mjs <site folder>       (a checkout of gh-pages)
//
// It only writes under <site>/a/: a/<code>/ folders, and a/share-pages.json
// (what each card was made from, so unchanged apps are skipped). Folders of apps
// that are no longer live are removed; their links then fall back, through
// 404.html, to the plain share page, which says the app isn't available.
// Needs Node 22+ and Chrome (CHROME=<path> to choose one).
import { spawn } from "node:child_process";
import { createHash } from "node:crypto";
import { existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { pathToFileURL } from "node:url";

const SITE = resolve(process.argv[2] || "");
const PUBLIC = (process.env.SITE_URL || "https://gitzero-io.github.io/FreeSail/").replace(/\/?$/, "/");
// The public API address and key, as in the store and share pages: the database
// rules only show live apps to anyone.
const API = "https://waepoqkptkvyafctchjr.supabase.co";
const KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6IndhZXBvcWtwdGt2eWFmY3RjaGpyIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY4NTkwNDcsImV4cCI6MjExMjQzNTA0N30.HNk_spyWJHb75QZVvt8aPB-np75CzsuXVmDS0WJXySU";
const CODE = /^\d{5,7}$/;

const template = readFileSync(join(SITE, "a/index.html"), "utf8");
const START = "<!-- share-meta -->", END = "<!-- /share-meta -->";
if (template.split(START).length !== 2 || template.split(END).length !== 2) throw new Error("a/index.html has no share-meta block");
const cardHtml = readFileSync(new URL("card.html", import.meta.url), "utf8").replaceAll("SITE/", pathToFileURL(SITE).href + "/");
// A change to either template remakes every page.
const version = sha(template + cardHtml + readFileSync(new URL(import.meta.url), "utf8")).slice(0, 12);

function sha(s) { return createHash("sha256").update(s).digest("hex"); }
function esc(s) { return String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]); }
function oneLine(s, max) { s = String(s || "").replace(/\s+/g, " ").trim(); return s.length > max ? s.slice(0, max - 1).replace(/\s+\S*$/, "") + "…" : s; }
// Whole sentences where they fit on the card (about three lines), otherwise as much as fits.
function summary(s) {
  let out = "";
  for (const part of oneLine(s, 1000).split(/(?<=[.!?]) (?=[A-Z0-9])/)) { if ((out + " " + part).length > 88) break; out = (out + " " + part).trim(); }
  return out || oneLine(s, 84);
}
// Storage pictures are re-pointed at the API; anything else must be https.
function img(u) {
  if (!u) return "";
  const i = u.indexOf("/storage/v1/object/public/");
  if (i >= 0) return API + u.slice(i);
  return /^https:\/\/[^\s"'<>]+$/.test(u) ? u : "";
}
function count(n) { return n >= 10000 ? Math.round(n / 1000) + "k" : n >= 1000 ? (n / 1000).toFixed(1).replace(/\.0$/, "") + "k" : String(n); }

// Everything on the website, for any system. (The apps table only shows Android apps to visitors.) 18+ apps are left out.
async function liveApps() {
  const r = await fetch(`${API}/rest/v1/rpc/catalog_apps`, { method: "POST", body: JSON.stringify({ p_adult: false }),
    headers: { apikey: KEY, authorization: `Bearer ${KEY}`, "content-type": "application/json" } });
  if (!r.ok) throw new Error(`apps: HTTP ${r.status}`);
  return (await r.json()).filter((a) => CODE.test(a.short_code || "") && a.name && !a.is_adult);
}

const GROUPS = { video: "Video", music: "Music", games: "Game", live_tv: "Live TV", browsers: "Browser", network: "VPN & network", launchers: "Launcher", tools: "Tool", kids: "Kids" };
const BROWSERS = ["chrome", "firefox", "edge", "safari"];   // extensions (decision 0034)
const NAMES = { windows: "Windows", macos: "Mac", linux: "Linux", ios: "iPhone and iPad", web: "the web" };
/** What someone does with it: null for apps with a code for the TV. */
function action(a) {
  const on = a.platforms || ["android"];
  if (on.includes("android")) return a.tv_ready !== false ? null : on.includes("ios") ? "For your phone" : "For your Android phone";
  if (on.includes("web")) return a.category === "games" ? "Play in your browser" : "Open in your browser";
  if (on.every((s) => BROWSERS.includes(s))) return "Add it to your browser";
  const names = on.map((s) => NAMES[s]).filter(Boolean);
  return names.length > 2 ? "For your computer" : "For " + names.join(" and ");
}

function page(a, card, hash) {
  const url = `${PUBLIC}a/${a.code}/`;
  const title = `${a.name} on FreeSail`;
  // As on the card: small numbers are left out.
  const stats = [a.likes >= 5 ? `♥ ${count(a.likes)} favorites` : "", a.rating != null && a.ratings >= 3 ? `★ ${a.rating} (${count(a.ratings)})` : ""].filter(Boolean).join(" · ");
  const how = a.go ? `${a.go}.` : `Install it on your Android TV or Google TV with code ${a.code}.`;
  const desc = oneLine(`${a.description ? oneLine(a.description, 160) + " " : ""}${stats ? stats + ". " : ""}${how}`, 300);
  const meta = [
    `<title>${esc(title)}</title>`,
    `<meta name="description" content="${esc(desc)}">`,
    `<link rel="canonical" href="${esc(url)}">`,
    `<meta name="theme-color" content="#3D9BFF">`,
    `<meta property="og:site_name" content="FreeSail">`,
    `<meta property="og:type" content="website">`,
    `<meta property="og:url" content="${esc(url)}">`,
    `<meta property="og:title" content="${esc(title)}">`,
    `<meta property="og:description" content="${esc(desc)}">`,
    `<meta property="og:image" content="${esc(url + "card.jpg?v=" + hash.slice(0, 10))}">`,
    `<meta property="og:image:width" content="1200">`,
    `<meta property="og:image:height" content="630">`,
    `<meta property="og:image:alt" content="${esc(title)}">`,
    `<meta name="twitter:card" content="summary_large_image">`,
    `<meta name="twitter:title" content="${esc(title)}">`,
    `<meta name="twitter:description" content="${esc(desc)}">`,
    `<meta name="twitter:image" content="${esc(url + "card.jpg?v=" + hash.slice(0, 10))}">`,
    // The page sits one folder down; its links and files are the share page's.
    `<base href="../">`,
  ].join("\n");
  // The share page is about installing on a TV. Anything else goes straight to its page in the store; link previews read the tags.
  if (!a.android) return `<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
${meta.replace(`<base href="../">`, "")}<script>location.replace("../../store/index.html" + (/^\\?ref=[0-9a-f]{10}$/.test(location.search) ? location.search : "") + "#/app/${a.code}");</script>
</head><body><a href="../../store/index.html#/app/${a.code}">${esc(title)}</a></body></html>
`;
  const [head, rest] = template.split(START);
  return head + START + "\n" + meta + "\n" + END + rest.split(END)[1];
}

// Headless Chrome over the DevTools protocol (Node 22's WebSocket; no packages).
async function chrome() {
  const bin = process.env.CHROME || ["/usr/bin/google-chrome", "/usr/bin/chromium", "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"].find(existsSync);
  if (!bin) throw new Error("Chrome not found; set CHROME");
  const dir = mkdtempSync(join(tmpdir(), "fs-cards-"));
  // CHROME_ARGS: extra switches, such as --no-sandbox on a throwaway CI machine.
  const args = ["--headless=new", "--remote-debugging-port=0", `--user-data-dir=${dir}`, "--no-first-run", "--hide-scrollbars", "--force-color-profile=srgb", ...(process.env.CHROME_ARGS || "").split(" ").filter(Boolean), "about:blank"];
  const proc = spawn(bin, args, { stdio: ["ignore", "ignore", "pipe"] });
  const ws = await new Promise((ok, fail) => { let b = ""; proc.stderr.on("data", (d) => { b += d; const m = b.match(/ws:\/\/\S+/); if (m) ok(m[0]); }); proc.on("exit", () => fail(new Error("Chrome exited: " + b.slice(-400)))); });
  const sock = new WebSocket(ws); await new Promise((r) => (sock.onopen = r));
  let id = 0; const wait = {};
  sock.onmessage = (m) => { const d = JSON.parse(m.data); if (d.id && wait[d.id]) wait[d.id](d); };
  const send = (method, params = {}, sessionId) => new Promise((ok, fail) => { const i = ++id; wait[i] = (d) => (d.error ? fail(new Error(method + ": " + d.error.message)) : ok(d.result)); sock.send(JSON.stringify({ id: i, method, params, sessionId })); });
  const { targetId } = await send("Target.createTarget", { url: "about:blank" });
  const { sessionId } = await send("Target.attachToTarget", { targetId, flatten: true });
  await send("Emulation.setDeviceMetricsOverride", { width: 1200, height: 630, deviceScaleFactor: 1, mobile: false }, sessionId);
  const file = join(dir, "card.html"); writeFileSync(file, cardHtml);
  return {
    async shoot(a) {
      await send("Page.navigate", { url: pathToFileURL(file).href }, sessionId);
      const ready = `new Promise(r=>{(function f(){document.readyState==="complete"&&window.render?r():setTimeout(f,50)})()})`;
      await send("Runtime.evaluate", { expression: ready, awaitPromise: true }, sessionId);
      const r = await send("Runtime.evaluate", { expression: `render(${JSON.stringify(a)}).then(()=>1)`, awaitPromise: true, returnByValue: true }, sessionId);
      if (r.exceptionDetails) throw new Error("card: " + r.exceptionDetails.text);
      const shot = await send("Page.captureScreenshot", { format: "jpeg", quality: 86 }, sessionId);
      return Buffer.from(shot.data, "base64");
    },
    close() {
      sock.close(); proc.kill();
      // Chrome may still be writing here as it exits; a leftover temp folder mustn't fail the build.
      try { rmSync(dir, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 }); }
      catch (e) { console.warn(`could not remove ${dir}: ${e.message}`); }
    },
  };
}

const outDir = join(SITE, "a");
const manifestFile = join(outDir, "share-pages.json");
const before = existsSync(manifestFile) ? JSON.parse(readFileSync(manifestFile, "utf8")) : {};
const apps = (await liveApps()).map((r) => ({
  code: r.short_code, name: oneLine(r.name, 80), description: oneLine(r.description, 240), text: summary(r.description),
  kind: GROUPS[r.category_group] || "App", go: action(r), android: (r.platforms || ["android"]).includes("android"),
  icon: img(r.icon_url), cover: img(r.cover_url), likes: r.like_count || 0, rating: r.rating_avg == null ? null : Number(r.rating_avg).toFixed(1), ratings: r.rating_count || 0,
}));
if (!apps.length) throw new Error("no live apps returned; refusing to remove every page");
const after = {};
let made = 0, browser;
try {
  for (const a of apps) {
    // What the preview shows; likes are rounded as shown, so small changes don't remake the card.
    const hash = sha(JSON.stringify([version, a.name, a.description, a.kind, a.go, a.android, a.icon, a.cover, a.likes >= 5 && count(a.likes), a.ratings >= 3 && [a.rating, count(a.ratings)]]));
    after[a.code] = hash;
    const dir = join(outDir, a.code);
    if (before[a.code] === hash && existsSync(join(dir, "card.jpg")) && existsSync(join(dir, "index.html"))) continue;
    browser ||= await chrome();
    mkdirSync(dir, { recursive: true });
    writeFileSync(join(dir, "card.jpg"), await browser.shoot(a));
    writeFileSync(join(dir, "index.html"), page(a, "card.jpg", hash));
    made++;
  }
} finally { browser?.close(); }
let removed = 0;
for (const d of readdirSync(outDir)) if (CODE.test(d) && !after[d]) { rmSync(join(outDir, d), { recursive: true }); removed++; }
writeFileSync(manifestFile, JSON.stringify(after, null, 0) + "\n");
console.log(`share pages: ${apps.length} live, ${made} made, ${removed} removed`);
