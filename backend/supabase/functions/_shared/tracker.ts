// Source tracker, detect stage (roadmap PR 6, decision 0004). Looks at one
// source upstream and reports what it sees; the database
// (record_source_check) decides whether that is new and logs it. DRY RUN:
// nothing is downloaded, scanned or published here.
//
//   github_release  GET the latest release (conditional on the last ETag)
//   fdroid          GET F-Droid's package API (suggested version code)
//   url_rolling     what the developer's site says is newest, where sites.ts knows how (decision 0044);
//                   else HEAD the link (ETag, Last-Modified, Content-Length)

import { type Asset, chooseAsset } from "./github.ts";
import { compareVersions, knowsSite, newestOnSite, reader, SiteError } from "./sites.ts";

export type SourceKind = "github_release" | "fdroid" | "url_rolling";

/** A row from claim_sources. */
export interface Source {
  source_id: string;
  kind: SourceKind;
  locator: string;
  asset_name: string | null;
  last_seen: string | null;
  etag: string | null;
}

/** What one check saw, in record_source_check's terms. */
export interface Detection {
  seen: string | null;
  etag: string | null;
  notModified: boolean;
  hold: string | null;
  detail: Record<string, unknown>;
  error: string | null;
}

export interface DetectOptions {
  fetch?: typeof fetch;
  githubToken?: string;
  timeoutMs?: number;
}

const REPO = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;
const PACKAGE = /^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$/;

const result = (d: Partial<Detection>): Detection => ({
  seen: null, etag: null, notModified: false, hold: null, detail: {}, error: null, ...d,
});

function decoded(name: string): string {
  try {
    return decodeURIComponent(name);
  } catch {
    return name;
  }
}

// How a tag can appear in a file name: "v1.2.3" as "1.2.3", "32.80s" as "32.80".
function versionForms(tag: string): string[] {
  const bare = tag.replace(/^v(?=\d)/i, "");
  const numeric = tag.match(/\d+(?:\.\d+)+/)?.[0];
  return numeric && numeric !== bare ? [bare, numeric] : [bare];
}

// Processors, so that their numbers don't count as a version: x64 isn't the next x86.
const CHIP = /x86[-_]?64|x86|x64|amd64|arm64|aarch64|armv7|v7a|v8a|i[36]86|win32|win64/gi;
/** A file name without its numbers: the same for each version of one file. */
const nameShape = (n: string) => n.split(CHIP).map((part) => part.replace(/\d+/g, "#")).join("|") + (n.match(CHIP) ?? []).join("|").toLowerCase();

/** The file of a new release that continues [previousName]; null when none or several could. */
export function continuing(assets: Asset[], tag: string, previousName: string, previousTag: string | null): Asset | null {
  const prev = decoded(previousName);
  const same = assets.find((a) => a.name === prev);
  if (same) return same;
  if (previousTag) {
    const olds = versionForms(decoded(previousTag));
    const news = versionForms(tag);
    for (let i = 0; i < olds.length && i < news.length; i++) {
      if (!olds[i] || !prev.includes(olds[i])) continue;
      // A whole tag is only swapped within one product: ente-auth-v4.apk doesn't continue as ente-photos-v1.apk.
      if (i === 0 && olds.length > 1 && tagShape(tag) !== tagShape(decoded(previousTag))) continue;
      const want = prev.split(olds[i]).join(news[i]);
      const next = assets.find((a) => a.name === want);
      if (next) return next;
    }
  }
  // Build numbers and dates in the name too: the same name with only the
  // numbers changed, if exactly one file has it.
  const alike = assets.filter((a) => nameShape(a.name) === nameShape(prev));
  return alike.length === 1 ? alike[0] : null;
}

/** A tag without its version: "auth-v4.4.27" and "auth-v4.5" are one product, "photos-v1.2" is another. */
export const tagShape = (tag: string) => tag.replace(/^v(?=\d)/i, "").replace(/\d+(?:[._]\d+)*/g, "#").toLowerCase();

export interface Release {
  tag_name: string;
  assets: Asset[];
  published_at?: string;
}

/**
 * The newest release of the product last seen under [lastTag]. "Latest" on GitHub is one per repository, so it can be
 * another product's (Ente, Thunderbird, Bitwarden), and there is none when a project only publishes pre-releases.
 */
export async function newestRelease(
  repo: string, lastTag: string | null, get: (path: string) => Promise<Response>, continues: (r: Release) => boolean,
): Promise<{ release: Release; etag: string | null } | { notModified: true } | { error: string }> {
  // deno-lint-ignore no-explicit-any
  const clean = (r: any): Release | null => typeof r?.tag_name === "string" && r.tag_name
    ? { ...r, assets: Array.isArray(r.assets) ? r.assets.filter((a: Asset) => typeof a?.name === "string" && typeof a?.browser_download_url === "string") : [] }
    : null;
  const res = await get(`/repos/${repo}/releases/latest`);
  if (res.status === 304) {
    await res.body?.cancel();
    return { notModified: true };
  }
  if (!res.ok && res.status !== 404) {
    await res.body?.cancel();
    return { error: `github_http_${res.status}` };
  }
  const latest = res.ok ? clean(await res.json().catch(() => null)) : null;
  if (res.ok && !latest) return { error: "github_bad_answer" };
  if (!res.ok) await res.body?.cancel();
  if (latest && (!lastTag || tagShape(latest.tag_name) === tagShape(decoded(lastTag)) || continues(latest))) {
    return { release: latest, etag: res.headers.get("etag") };
  }
  const list = await get(`/repos/${repo}/releases?per_page=50`);
  if (!list.ok) {
    await list.body?.cancel();
    return { error: list.status === 404 ? "github_no_release" : `github_http_${list.status}` };
  }
  const body = await list.json().catch(() => null);
  const releases = (Array.isArray(body) ? body : []).filter((r) => r && !r.draft && (!latest || !r.prerelease)).map(clean).filter((r) => r !== null);
  const mine = releases.filter((r) => !lastTag || tagShape(r.tag_name) === tagShape(decoded(lastTag)));
  const top = mine.reduce<Release | null>((a, b) => a && compareVersions(a.tag_name, b.tag_name) >= 0 ? a : b, null);
  // No etag: this answer doesn't belong to "latest", which may stay the same while this product moves on.
  if (top) return { release: top, etag: "" };
  return latest ? { release: latest, etag: "" } : { error: "github_no_release" };
}

/**
 * The asset of a new release that continues the one tracked so far: the same
 * file name, the same name with the old version swapped for the new one, or
 * the only file whose name differs from the old one in its numbers alone.
 * Otherwise the ingest's own choice, held for review because the file
 * changed name (it may be a different build); or nothing, held.
 */
export function trackedAsset(
  assets: Asset[], tag: string, previousName: string | null, previousTag: string | null,
): { asset: Asset | null; hold: string | null } {
  const apks = assets.filter((a) => a.name.toLowerCase().endsWith(".apk"));
  if (previousName) {
    const next = continuing(apks, tag, previousName, previousTag);
    if (next) return { asset: next, hold: null };
  }
  const auto = chooseAsset(assets, tag);
  if (!auto.ok) return { asset: null, hold: "asset_ambiguous" };
  return { asset: auto.asset, hold: previousName ? "asset_renamed" : null };
}

async function github(s: Source, f: typeof fetch, token: string | undefined, signal: AbortSignal): Promise<Detection> {
  if (!REPO.test(s.locator)) return result({ error: "bad_locator" });
  const headers: Record<string, string> = {
    accept: "application/vnd.github+json", "user-agent": "FreeSail-tracker", "x-github-api-version": "2022-11-28",
  };
  if (token) headers.authorization = `Bearer ${token}`;
  const found = await newestRelease(
    s.locator, s.last_seen,
    (path) => f(`https://api.github.com${path}`, { headers: s.etag && path.endsWith("/latest") ? { ...headers, "if-none-match": s.etag } : headers, signal }),
    (r) => s.asset_name !== null && continuing(r.assets.filter((a) => /\.apk$/i.test(a.name)), r.tag_name, s.asset_name, s.last_seen) !== null,
  );
  if ("error" in found) return result({ error: found.error });
  if ("notModified" in found) return result({ notModified: true });
  const rel = found.release;
  const pick = trackedAsset(rel.assets, rel.tag_name, s.asset_name, s.last_seen);
  return result({
    seen: rel.tag_name,
    etag: found.etag,
    hold: pick.hold,
    detail: {
      tag: rel.tag_name,
      asset: pick.asset?.name ?? null,
      apk_url: pick.asset?.browser_download_url ?? null,
      size: pick.asset?.size ?? null,
      published_at: typeof rel.published_at === "string" ? rel.published_at : null,
    },
  });
}

async function fdroid(s: Source, f: typeof fetch, signal: AbortSignal): Promise<Detection> {
  if (!PACKAGE.test(s.locator)) return result({ error: "bad_locator" });
  const res = await f(`https://f-droid.org/api/v1/packages/${s.locator}`, {
    headers: { accept: "application/json", "user-agent": "FreeSail-tracker" }, signal,
  });
  if (!res.ok) {
    await res.body?.cancel();
    return result({ error: res.status === 404 ? "fdroid_not_found" : `fdroid_http_${res.status}` });
  }
  // deno-lint-ignore no-explicit-any
  const body: any = await res.json().catch(() => null);
  const code = body?.suggestedVersionCode;
  if (!Number.isSafeInteger(code) || code <= 0) return result({ error: "fdroid_bad_answer" });
  // deno-lint-ignore no-explicit-any
  const name = Array.isArray(body.packages) ? body.packages.find((p: any) => p?.versionCode === code)?.versionName : null;
  const listed = s.last_seen && /^\d+$/.test(s.last_seen) ? Number(s.last_seen) : null;
  return result({
    seen: String(code),
    hold: listed !== null && code < listed ? "lower_version" : null,
    detail: {
      version_code: code,
      version_name: typeof name === "string" ? name : null,
      apk_url: `https://f-droid.org/repo/${s.locator}_${code}.apk`,
    },
  });
}

/** Where the developer's site says what is newest. A version whose file isn't there yet doesn't count. */
async function site(s: Source, f: typeof fetch, signal: AbortSignal, token?: string): Promise<Detection> {
  const found = await newestOnSite(s.locator, reader(f, signal, token));
  if (!found) return result({ error: "site_no_version" });
  const head = await f(found.url, { method: "HEAD", redirect: "follow", headers: { "user-agent": "FreeSail-tracker" }, signal });
  await head.body?.cancel();
  if (!head.ok) return result({ error: `file_http_${head.status}` });
  return result({ seen: found.version, detail: { version: found.version, apk_url: found.url } });
}

async function rolling(s: Source, f: typeof fetch, signal: AbortSignal): Promise<Detection> {
  let url: URL;
  try {
    url = new URL(s.locator);
  } catch {
    return result({ error: "bad_locator" });
  }
  if (url.protocol !== "https:" || url.username || url.password) return result({ error: "bad_locator" });
  const res = await f(url.href, { method: "HEAD", redirect: "follow", headers: { "user-agent": "FreeSail-tracker" }, signal });
  await res.body?.cancel();
  if (!res.ok) return result({ error: `http_${res.status}` });
  const etag = res.headers.get("etag");
  const modified = res.headers.get("last-modified");
  const length = res.headers.get("content-length");
  const parts = [etag, modified, length];
  let finalHost = url.hostname;
  try {
    if (res.url) finalHost = new URL(res.url).hostname;
  } catch { /* keep the original host */ }
  return result({
    // Nothing to compare: the database logs "unknown" (it would need a download and hash).
    seen: parts.some(Boolean) ? parts.map((p) => p ?? "").join(" | ") : null,
    detail: {
      etag, last_modified: modified, content_length: length && /^\d+$/.test(length) ? Number(length) : null,
      content_type: res.headers.get("content-type"), final_host: finalHost,
    },
  });
}

/** Never throws: network failures and timeouts come back as errors to record. */
export async function detect(s: Source, opts: DetectOptions = {}): Promise<Detection> {
  const f = opts.fetch ?? fetch;
  const signal = AbortSignal.timeout(opts.timeoutMs ?? 15_000);
  try {
    switch (s.kind) {
      case "github_release":
        return await github(s, f, opts.githubToken, signal);
      case "fdroid":
        return await fdroid(s, f, signal);
      case "url_rolling":
        return knowsSite(s.locator) ? await site(s, f, signal, opts.githubToken) : await rolling(s, f, signal);
      default:
        return result({ error: "unknown_kind" });
    }
  } catch (e) {
    if (e instanceof SiteError) return result({ error: e.message });
    if (e instanceof SyntaxError) return result({ error: "site_bad_answer" });
    return result({ error: e instanceof DOMException && e.name === "TimeoutError" ? "timeout" : "unreachable" });
  }
}

// ---- Inspect stage (roadmap PR 7, decision 0005) ----

/** The worker's refusals that won't change on a retry: the file itself is the problem. */
const FINAL_WORKER_ERRORS = new Set([
  "not_an_apk", "signature_invalid", "multiple_signers", "too_large", "url_invalid", "url_not_https", "url_blocked",
  "not_a_file", "is_android", "type_mismatch", "unsupported_file", "several_systems",
]);

const FACT_KEYS = [
  "package_name", "version_code", "version_name", "min_sdk", "cert_sha256", "file_sha256", "file_size", "label", "permissions",
] as const;

export interface WorkerVerdict {
  facts: Record<string, unknown> | null;
  error: string | null;
  final: boolean;
}

/**
 * Sorts the worker's /inspect answer into facts for record_tracker_inspection
 * (images left out), an error to retry later, or a final refusal.
 */
export function workerVerdict(status: number, body: unknown): WorkerVerdict {
  // deno-lint-ignore no-explicit-any
  const b: any = body && typeof body === "object" ? body : {};
  if (status === 200 && typeof b.file_sha256 === "string") {
    const facts: Record<string, unknown> = {};
    for (const k of FACT_KEYS) if (b[k] !== undefined) facts[k] = b[k];
    return { facts, error: null, final: false };
  }
  const code = typeof b.error === "string" && /^[a-z_]{1,40}$/.test(b.error) ? b.error : status ? `http_${status}` : "unreachable";
  return { facts: null, error: `worker:${code}`, final: FINAL_WORKER_ERRORS.has(code) };
}
