// Watching the entries for every system except Android (decision 0044): computer files for new versions, and store
// pages and websites for still being there. Android has its own tracker (tracker.ts).

import { releaseLink } from "./builds.ts";
import { compareVersions, knowsSite, newestOnSite, reader, SiteError } from "./sites.ts";
import { continuing, newestRelease } from "./tracker.ts";

/** A row from claim_download_checks. */
export interface Watched {
  download_id: string;
  kind: "file" | "store" | "web";
  url: string;
  version_name: string | null;
  file_size: number | null;
}

/** What record_download_check takes. */
export interface Look {
  /** The newest version the source names, if it names any. */
  seen: string | null;
  /** A newer file to read. */
  url: string | null;
  /** Something a person should look at, though the check itself worked. */
  note: "file_changed" | "file_missing_in_release" | null;
  error: string | null;
}
const look = (l: Partial<Look>): Look => ({ seen: null, url: null, note: null, error: null, ...l });

const AGENT = { "user-agent": "FreeSail-tracker" };
const version = (tag: string) => tag.replace(/^[a-z_-]*(?=\d)/i, "");

/**
 * GitHub's answers, once per address and run: a project's files share a release. Kept as text, because closing one copy
 * of a shared stream waits for the others.
 */
export function remembering(f: typeof fetch): typeof fetch {
  const seen = new Map<string, Promise<{ body: string; status: number; headers: Headers }>>();
  return (async (input: string | URL | Request, init?: RequestInit) => {
    const key = String(input);
    if (!key.startsWith("https://api.github.com/")) return await f(input, init);
    if (!seen.has(key)) seen.set(key, f(input, init).then(async (r) => ({ body: await r.text(), status: r.status, headers: r.headers })));
    const { body, status, headers } = await seen.get(key)!;
    return new Response(body, { status, headers });
  }) as typeof fetch;
}

async function store(w: Watched, f: typeof fetch, signal: AbortSignal): Promise<Look> {
  const u = new URL(w.url);
  const read = async (url: string) => {
    const res = await f(url, { headers: AGENT, signal });
    if (!res.ok) {
      await res.body?.cancel();
      return { status: res.status, body: null };
    }
    return { status: 200, body: await res.json() };
  };
  const apple = u.hostname === "apps.apple.com" && u.pathname.match(/^\/(?:([a-z]{2})\/)?.*\/id(\d+)/);
  if (apple) {
    const r = await read(`https://itunes.apple.com/lookup?id=${apple[2]}&country=${apple[1] ?? "us"}`);
    if (!r.body) return look({ error: `http_${r.status}` });
    return r.body.resultCount > 0 ? look({ seen: r.body.results[0].version ?? null }) : look({ error: "gone_from_store" });
  }
  const firefox = u.hostname === "addons.mozilla.org" && u.pathname.match(/\/addon\/([^/]+)/);
  if (firefox) {
    const r = await read(`https://addons.mozilla.org/api/v5/addons/addon/${firefox[1]}/`);
    return r.body ? look({ seen: r.body.current_version?.version ?? null }) : look({ error: r.status === 404 ? "gone_from_store" : `http_${r.status}` });
  }
  const edge = u.hostname === "microsoftedge.microsoft.com" && u.pathname.match(/\/([a-p]{32})\/?$/);
  if (edge) {
    const r = await read(`https://microsoftedge.microsoft.com/addons/getproductdetailsbycrxid/${edge[1]}`);
    return r.body ? look({ seen: r.body.version ?? null }) : look({ error: r.status === 404 ? "gone_from_store" : `http_${r.status}` });
  }
  const chrome = u.hostname === "chromewebstore.google.com" && u.pathname.match(/\/([a-p]{32})\/?$/);
  if (chrome) {
    // It answers 200 for extensions that don't exist too, and sends them to an address without a name.
    const res = await f(w.url, { headers: AGENT, signal });
    await res.body?.cancel();
    if (!res.ok) return look({ error: `http_${res.status}` });
    return res.url.includes("/detail/empty-title/") ? look({ error: "gone_from_store" }) : look({});
  }
  return await there(w, f, signal);
}

/** Only whether it still answers. Sites that refuse robots are there. */
async function there(w: Watched, f: typeof fetch, signal: AbortSignal): Promise<Look> {
  const res = await f(w.url, { headers: AGENT, redirect: "follow", signal });
  await res.body?.cancel();
  return res.ok || [401, 403, 405, 429].includes(res.status) ? look({}) : look({ error: `http_${res.status}` });
}

async function file(w: Watched, f: typeof fetch, signal: AbortSignal, token?: string): Promise<Look> {
  const link = releaseLink(w.url);
  if (link) {
    const headers = { accept: "application/vnd.github+json", ...AGENT, ...(token ? { authorization: `Bearer ${token}` } : {}) };
    const found = await newestRelease(link.repo, link.tag, (path) => f(`https://api.github.com${path}`, { headers, signal }),
      (r) => continuing(r.assets, r.tag_name, link.file, link.tag) !== null);
    if ("error" in found) return look({ error: found.error });
    if ("notModified" in found) return look({});
    const { release } = found;
    const seen = version(release.tag_name);
    if (release.tag_name === link.tag || compareVersions(release.tag_name, link.tag) <= 0) {
      // Still the newest: is the listed file still attached to it?
      const gone = release.tag_name === link.tag && !release.assets.some((a) => a.name === link.file);
      return look({ seen, note: gone ? "file_missing_in_release" : null });
    }
    const next = continuing(release.assets, release.tag_name, link.file, link.tag);
    const ours = next?.browser_download_url.toLowerCase().startsWith(`https://github.com/${link.repo}/releases/download/`.toLowerCase());
    return next && ours ? look({ seen, url: next.browser_download_url }) : look({ seen, note: "file_missing_in_release" });
  }
  if (knowsSite(w.url)) {
    const found = await newestOnSite(w.url, reader(f, signal, token));
    if (!found) return look({ error: "site_no_version" });
    if (found.url === w.url || (w.version_name && compareVersions(found.version, w.version_name) <= 0)) return look({ seen: found.version });
    const head = await f(found.url, { method: "HEAD", redirect: "follow", headers: AGENT, signal });
    await head.body?.cancel();
    return head.ok ? look({ seen: found.version, url: found.url }) : look({ seen: found.version, note: "file_missing_in_release" });
  }
  const res = await f(w.url, { method: "HEAD", redirect: "follow", headers: AGENT, signal });
  await res.body?.cancel();
  if (!res.ok) return look({ error: `http_${res.status}` });
  const size = Number(res.headers.get("content-length") ?? 0);
  return look({ note: size > 0 && w.file_size && size !== w.file_size ? "file_changed" : null });
}

/** Never throws: trouble comes back as an error to record. */
export async function watch(w: Watched, opts: { fetch?: typeof fetch; githubToken?: string; timeoutMs?: number } = {}): Promise<Look> {
  const f = opts.fetch ?? fetch;
  const signal = AbortSignal.timeout(opts.timeoutMs ?? 20_000);
  try {
    if (w.kind === "file") return await file(w, f, signal, opts.githubToken);
    return w.kind === "store" ? await store(w, f, signal) : await there(w, f, signal);
  } catch (e) {
    if (e instanceof SiteError) return look({ error: e.message });
    if (e instanceof SyntaxError) return look({ error: "bad_answer" });
    return look({ error: e instanceof DOMException && e.name === "TimeoutError" ? "timeout" : "unreachable" });
  }
}
