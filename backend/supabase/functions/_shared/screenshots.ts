// Finds an app's screenshots in its own GitHub repository (decision 0037). Only reads; the database decides what to do with them.

const IMAGE = /\.(png|jpe?g|webp)$/i;
/** Not a picture of the app: logos, badges, store graphics, drawings, and the app's own resources. */
const NOT_A_SHOT = /logo|icon|badge|banner|feature.?graphic|launcher|donat|sponsor|coffee|paypal|patreon|qr.?code|diagram|architect|flow.?chart|avatar|rtl|social.?preview|og.?image|cover|header|splash|before|wireframe|mock.?up|(^|\/)(res|assets\/(fonts|images\/icons)|node_modules|test|tests|testdata|docs\/dev|\.idea)\//i;
const SHOT = /screen.?shots?|(^|[\/ ])(screens|previews?|gallery|showcase)([\/ ]|[-_.]?\d)/i;
/** Pictures F-Droid and Google Play tools keep in the repository, best first: this is a store for TVs. */
const STORE_SETS = ["tvScreenshots", "phoneScreenshots", "tenInchScreenshots", "sevenInchScreenshots"];
const MAX = 6;
const MAX_BYTES = 6_000_000;
const MAX_LOOKS = 24;

export type Found = { outcome: "found" | "none" | "fork" | "gone"; urls: string[] };
type Candidate = { url: string; sure: boolean };

/** Width and height from the first bytes of a PNG, JPEG or WebP file; null if they aren't there. */
export function imageSize(b: Uint8Array): { w: number; h: number } | null {
  const v = new DataView(b.buffer, b.byteOffset, b.byteLength);
  const text = (at: number, n: number) => String.fromCharCode(...b.subarray(at, at + n));
  if (b.length >= 24 && v.getUint32(0) === 0x89504e47) return { w: v.getUint32(16), h: v.getUint32(20) };
  if (b.length >= 30 && text(0, 4) === "RIFF" && text(8, 4) === "WEBP") {
    const kind = text(12, 4);
    if (kind === "VP8 ") return { w: v.getUint16(26, true) & 0x3fff, h: v.getUint16(28, true) & 0x3fff };
    if (kind === "VP8L") { const n = v.getUint32(21, true); return { w: (n & 0x3fff) + 1, h: ((n >> 14) & 0x3fff) + 1 }; }
    if (kind === "VP8X") return { w: (v.getUint32(24, true) & 0xffffff) + 1, h: ((v.getUint16(27, true) | (b[29] << 16)) & 0xffffff) + 1 };
    return null;
  }
  if (b.length < 4 || b[0] !== 0xff || b[1] !== 0xd8) return null;
  for (let i = 2; i + 9 < b.length;) {
    if (b[i] !== 0xff) return null;
    const m = b[i + 1];
    if (m === 0xff) { i++; continue; }
    if (m >= 0xc0 && m <= 0xcf && m !== 0xc4 && m !== 0xc8 && m !== 0xcc) return { w: v.getUint16(i + 7), h: v.getUint16(i + 5) };
    i += 2 + v.getUint16(i + 2);
  }
  return null;
}

/** Shaped and sized like a screen. Without a name that says screenshot, it has to be a big one with a usual shape. */
export function looksLikeScreen({ w, h }: { w: number; h: number }, sure: boolean): boolean {
  const long = Math.max(w, h), ratio = long / Math.min(w, h);
  return sure ? long >= 640 && Math.min(w, h) >= 320 && ratio >= 1.2 && ratio <= 2.5 : long >= 1000 && ratio >= 1.5 && ratio <= 2.3;
}

const byName = (a: string, b: string) => a.localeCompare(b, "en", { numeric: true });

/** The store pictures of one language and one kind of device. */
export function storeSet(paths: string[]): string[] {
  for (const kind of STORE_SETS) {
    const all = paths.filter((p) => IMAGE.test(p) && p.includes(`/${kind}/`));
    if (!all.length) continue;
    const folders = [...new Set(all.map((p) => p.slice(0, p.lastIndexOf("/") + 1)))];
    const best = folders.find((f) => /\/en-US\//.test(f)) ?? folders.find((f) => /\/en[-/]/.test(f)) ?? folders.sort(byName)[0];
    return all.filter((p) => p.startsWith(best)).sort(byName);
  }
  return [];
}

/** The pictures a README shows, in its order: files of this repository, or ones attached on GitHub. */
export function readmePictures(md: string, repo: string, readmePath: string, paths: Set<string>): { path?: string; url?: string; named: boolean }[] {
  const out: { path?: string; url?: string; named: boolean }[] = [], seen = new Set<string>();
  // Which heading and words a picture stands under says more than an attachment's random name.
  let under = "";
  for (const line of md.split("\n")) {
    const heading = line.match(/^#{1,6}\s+(.*)|<h[1-6][^>]*>(.*?)<\/h/i);
    if (heading) under = heading[1] ?? heading[2] ?? "";
    for (const m of line.matchAll(/!\[([^\]]*)\]\(\s*<?([^)\s>]+)|<img\b[^>]*?\bsrc\s*=\s*["']?([^"'\s>]+)[^>]*/gi)) {
      const alt = m[1] ?? m[0].match(/\balt\s*=\s*["']([^"']*)/i)?.[1] ?? "";
      let link = (m[2] ?? m[3]).replace(/&amp;/g, "&");
      const named = SHOT.test(under + " ") || /screen.?shot/i.test(under + " " + alt);
      if (NOT_A_SHOT.test(alt)) continue;
      const own = link.match(/^https:\/\/(?:raw\.githubusercontent\.com\/([^/]+\/[^/]+)\/|github\.com\/([^/]+\/[^/]+)\/(?:raw|blob)\/)(?:refs\/heads\/)?[^/]+\/([^?#]+)/i);
      if (own) {
        if ((own[1] ?? own[2]).toLowerCase() !== repo.toLowerCase()) continue;
        link = "/" + own[3];
      } else if (/^https:\/\/(github\.com\/user-attachments\/assets\/[0-9a-f-]{36}|user-images\.githubusercontent\.com\/\d+\/[\w.-]+)$/i.test(link)) {
        if (!seen.has(link)) { seen.add(link); out.push({ url: link, named }); }
        continue;
      } else if (/^[a-z][a-z0-9+.-]*:|^\/\//i.test(link)) continue;
      let path: string;
      try {
        path = decodeURIComponent(new URL(link.split(/[?#]/)[0], `https://x/${link.startsWith("/") ? "" : readmePath}`).pathname.slice(1));
      } catch { continue; }
      if (!paths.has(path) || !IMAGE.test(path) || seen.has(path) || NOT_A_SHOT.test(path)) continue;
      seen.add(path);
      out.push({ path, named: named || SHOT.test(path) });
    }
  }
  return out;
}

export async function findScreenshots(repo: string, token?: string, fetchImpl: typeof fetch = fetch): Promise<Found> {
  // The token goes to GitHub's API only, never along with a picture.
  const api = async (path: string) => {
    const r = await fetchImpl(`https://api.github.com/repos/${repo}${path}`, {
      headers: { accept: "application/vnd.github+json", "user-agent": "FreeSail-screenshots", ...(token ? { authorization: `Bearer ${token}` } : {}) },
      signal: AbortSignal.timeout(15_000),
    });
    if (r.status === 404 || r.status === 409 || r.status === 451) return null;
    if (!r.ok) throw new Error(`GitHub API HTTP ${r.status}`);
    return await r.json();
  };
  const about = await api("");
  if (!about || about.private) return { outcome: "gone", urls: [] };
  // A fork's pictures are usually of the app it was made from.
  if (about.fork) return { outcome: "fork", urls: [] };
  const head = await api("/commits/HEAD");
  if (!/^[0-9a-f]{40}$/.test(head?.sha ?? "")) return { outcome: "none", urls: [] };
  const tree = await api(`/git/trees/${head.sha}?recursive=1`) as { tree?: { path: string; type: string; size?: number }[] } | null;
  const files = new Map((tree?.tree ?? []).filter((f) => f.type === "blob").map((f) => [f.path, f.size ?? 0]));
  const paths = [...files.keys()];
  // Tied to this commit, so the picture behind a link can't be swapped later.
  const raw = (p: string) => `https://raw.githubusercontent.com/${about.full_name}/${head.sha}/${p.split("/").map(encodeURIComponent).join("/")}`;

  const tried = new Set<string>();
  const check = async (list: Candidate[]) => {
    const good: string[] = [];
    for (const c of list) {
      if (good.length === MAX || tried.size >= MAX_LOOKS) break;
      if (tried.has(c.url)) continue;
      tried.add(c.url);
      const size = await headOf(c.url, fetchImpl);
      if (size && looksLikeScreen(size, c.sure)) good.push(c.url);
    }
    return good;
  };
  const small = (p: string) => files.get(p)! <= MAX_BYTES;

  let urls = await check(storeSet(paths).filter(small).map((p) => ({ url: raw(p), sure: true })));
  if (!urls.length) {
    const readme = paths.filter((p) => /^(\.github\/|docs\/)?readme(\.md|\.markdown)?$/i.test(p)).sort((a, b) => a.length - b.length)[0];
    if (readme) {
      const r = await fetchImpl(raw(readme), { signal: AbortSignal.timeout(15_000) });
      const shown = r.ok ? readmePictures((await r.text()).slice(0, 400_000), about.full_name, readme, new Set(paths)) : [];
      const list = shown.filter((x) => !x.path || small(x.path)).map((x) => ({ url: x.url ?? raw(x.path!), sure: x.named }));
      // If some are called screenshots, only those.
      const named = list.filter((x) => x.sure);
      urls = await check(named);
      if (!urls.length) urls = await check(list);
    }
  }
  // Shown nowhere: only what's called a screenshot, and not deep inside, where a library's own pictures are.
  if (!urls.length) {
    urls = await check(paths.filter((p) => IMAGE.test(p) && /screen.?shots?/i.test(p) && p.split("/").length <= 4 && !NOT_A_SHOT.test(p) && small(p)).sort(byName).map((p) => ({ url: raw(p), sure: true })));
  }
  return { outcome: urls.length ? "found" : "none", urls };
}

async function headOf(url: string, fetchImpl: typeof fetch): Promise<{ w: number; h: number } | null> {
  try {
    const r = await fetchImpl(url, { headers: { range: "bytes=0-262143" }, signal: AbortSignal.timeout(15_000) });
    const total = Number(r.headers.get("content-range")?.split("/")[1] ?? r.headers.get("content-length") ?? 0);
    if (!r.ok || !r.body || total > MAX_BYTES) { await r.body?.cancel(); return null; }
    // A server that ignores the range could send anything: stop at the part that was asked for.
    const parts = new Uint8Array(262_144); let n = 0;
    const reader = r.body.getReader();
    while (n < parts.length) {
      const { done, value } = await reader.read();
      if (done) break;
      const piece = value.subarray(0, parts.length - n); parts.set(piece, n); n += piece.length;
    }
    await reader.cancel().catch(() => {});
    return imageSize(parts.subarray(0, n));
  } catch { return null; }
}
