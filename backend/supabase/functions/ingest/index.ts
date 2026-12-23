// Posting endpoint (M2, M4). The poster is either the signed-in user (JWT)
// or, from the phone page, the TV account a pairing belongs to: the page
// sends the anon key as its JWT plus x-freesail-pair-token (from the QR link)
// or x-freesail-pair-code (typed in).
//
//   POST /ingest           new post   -> 200 {draft} | 4xx {errors:[...]}
//   POST /ingest/confirm   {post_id}  -> 200 {status, short_code, ...} | 4xx {errors}
//   POST /ingest/discard   {post_id}  -> 200 {} (phone "Edit": drop the draft)
//   POST /ingest/pair                 -> 200 {token?} (check a pairing; code
//                                        entry returns the token to use next)
//
// Notes on "Is it working?" reports, from the phone (a note pairing only):
//   POST /ingest/note/pair            -> 200 {token?, app_name, kind, device_model, note}
//   POST /ingest/note      {note}     -> 200 {note} (filtered; "" clears it)
// The same two write the text of a review when the pairing is for one: then
// /pair answers {token?, app_name, kind: "review", stars, note}.
//
// Malware scans and the source tracker, from the database's cron jobs only
// (x-freesail-scan-secret):
//   POST /ingest/scan                 -> 200 {checked}
//   POST /ingest/track                -> 200 {checked, outcomes} (cron)
//   POST /ingest/track/inspect        -> 200 {inspected, decision?} (cron)
//
// Pipeline (SPEC M2): validate -> resolve source -> worker (download, hash,
// manifest, cert) -> duplicate/fraud rules -> content filter -> image check
// -> malware lookup -> store icon -> create draft. The code is assigned on
// confirm.

import { createClient, type SupabaseClient } from "npm:@supabase/supabase-js@2";
import {
  BLOCK_MESSAGES, checkContent, checkNote, checkReview, checkReviewName, compileTerms, FIELD_LABELS, type FilterTerm,
} from "../_shared/contentFilter.ts";
import { latestReleaseAsset, parseLatestDownload, parseRepo } from "../_shared/github.ts";
import { message } from "../_shared/messages.ts";
import {
  type ImageModerator, type MalwareScanner, stubImageModerator, stubMalwareScanner, workerVirusTotalScanner,
} from "../_shared/moderation.ts";
import { detect, type Source, workerVerdict } from "../_shared/tracker.ts";
import { type FieldError, type PostInput, validatePost } from "../_shared/validate.ts";

const env = (k: string) => Deno.env.get(k) ?? "";
const WORKER_URL = env("WORKER_URL");
const WORKER_SECRET = env("WORKER_SECRET");
const GITHUB_TOKEN = env("GITHUB_TOKEN") || undefined;

const images: ImageModerator = stubImageModerator;
// VirusTotal requests go through the worker, which holds the API key (decision 0003).
const SCANS_ON = Boolean(WORKER_URL && WORKER_SECRET);
const SCAN_SECRET = env("SCAN_SECRET");
const scanner: MalwareScanner = SCANS_ON ? workerVirusTotalScanner(WORKER_URL, WORKER_SECRET) : stubMalwareScanner;

const db: SupabaseClient = createClient(env("SUPABASE_URL"), env("SUPABASE_SERVICE_ROLE_KEY"), {
  auth: { persistSession: false },
});

class Fail extends Error {
  status: number;
  errors: FieldError[];
  extra?: Record<string, unknown>;
  constructor(status: number, code: string, opts: { field?: string; detail?: string; extra?: Record<string, unknown> } = {}) {
    super(code);
    this.status = status;
    this.errors = [{ code, field: opts.field ?? "", message: opts.detail ?? message(code) }];
    this.extra = opts.extra;
  }
}

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });

// The phone page is served from another site, so browsers need CORS headers.
const ALLOWED_ORIGINS = (env("ALLOWED_ORIGINS") ||
  "https://gitzero-io.github.io,http://localhost:8000,http://127.0.0.1:8000").split(",").map((o) => o.trim());
function withCors(req: Request, res: Response): Response {
  const origin = req.headers.get("origin");
  if (origin && ALLOWED_ORIGINS.includes(origin)) {
    res.headers.set("access-control-allow-origin", origin);
    res.headers.set("vary", "origin");
    res.headers.set("access-control-allow-headers",
      "authorization, apikey, content-type, x-client-info, x-freesail-pair-token, x-freesail-pair-code");
    res.headers.set("access-control-allow-methods", "POST, OPTIONS");
    res.headers.set("access-control-max-age", "600");
  }
  return res;
}

// Database rules raise P0001 with the code as message; DETAIL may be JSON.
function dbFail(error: { message: string; details?: string | null; code?: string; hint?: string | null }): Fail {
  const code = error.message;
  let extra: Record<string, unknown> | undefined;
  try {
    extra = error.details ? JSON.parse(error.details) : undefined;
  } catch { /* plain-text detail */ }
  let detail = message(code, error.details ?? undefined);
  if (code === "identical_file" && extra?.existing_code) {
    detail = `This exact file is already on FreeSail as code ${extra.existing_code}.`;
  }
  if (code === "duplicate_version" && extra?.existing_code) {
    detail = `This version is already on FreeSail (code ${extra.existing_code}). Post a newer version as an update.`;
  }
  const known = message(code, "") !== "";
  // Unexpected database errors reach the user as "internal": keep the real one in the logs.
  if (!known) console.error("db error", error.code, error.message, error.details ?? "", error.hint ?? "");
  return new Fail(known ? 422 : 500, known ? code : "internal", { detail: known ? detail : undefined, extra });
}

type Poster = { user: string; pairingId?: string; newToken?: string; reportId?: string; reviewAppId?: string };

// A pairing is for posting, or for one report's note or the review of one app (both
// "note" here); each endpoint takes only its own kind.
async function poster(req: Request, kind: "post" | "note" = "post"): Promise<Poster> {
  const token = req.headers.get("x-freesail-pair-token") ?? "";
  const code = req.headers.get("x-freesail-pair-code") ?? "";
  if (token || code) {
    const ip = (req.headers.get("x-forwarded-for") ?? "").split(",")[0].trim();
    const { data, error } = await db.rpc("resolve_post_pairing", {
      p_token: token || null, p_code: code || null, p_ip: ip,
    });
    if (error) throw dbFail(error);
    const row = Array.isArray(data) ? data[0] : null;
    if (!row || (kind === "note") !== (row.report_id != null || row.review_app_id != null)) throw new Fail(401, "pairing_invalid");
    return {
      user: row.user_id, pairingId: row.pairing_id, newToken: row.new_token ?? undefined,
      reportId: row.report_id ?? undefined, reviewAppId: row.review_app_id ?? undefined,
    };
  }
  if (kind === "note") throw new Fail(401, "pairing_invalid");
  const jwt = req.headers.get("authorization")?.replace(/^Bearer /, "") ?? "";
  const { data, error } = await db.auth.getUser(jwt);
  if (error || !data.user) throw new Fail(401, "unauthorized");
  return { user: data.user.id };
}

async function userId(req: Request): Promise<string> {
  return (await poster(req)).user;
}

async function resolveApkUrl(input: PostInput, user: string): Promise<{ url: string; sourceUrl: string }> {
  const s = input.source;
  if (s.type === "apk_url") {
    // A "latest release" link would serve a different file after the next
    // release; pin it to the release it points at today.
    const latest = parseLatestDownload(s.url!);
    if (!latest) return { url: s.url!, sourceUrl: s.url! };
    return await pinnedReleaseAsset(latest.repo, latest.asset, "source.url");
  }
  if (s.type === "upload") {
    // Uploads go to the public "apks" bucket under the poster's own folder
    // (storage policy in migration 08), so the TV gets a permanent link.
    if (!s.path!.startsWith(`${user}/`)) {
      throw new Fail(422, "post_not_found", { field: "source.path", detail: "The uploaded file wasn't found." });
    }
    const url = db.storage.from("apks").getPublicUrl(s.path!).data.publicUrl;
    return { url, sourceUrl: url };
  }
  const repo = parseRepo(s.repo!);
  if (!repo) throw new Fail(422, "github_no_apk", { field: "source.repo" });
  return await pinnedReleaseAsset(repo, s.asset, "source.repo");
}

// The APK on the repo's latest release, as that release's own (fixed) download link.
async function pinnedReleaseAsset(repo: string, asset: string | undefined, field: string): Promise<{ url: string; sourceUrl: string }> {
  let choice;
  try {
    choice = await latestReleaseAsset(repo, asset, GITHUB_TOKEN);
  } catch {
    throw new Fail(502, "github_unavailable");
  }
  if (!choice.ok) {
    throw new Fail(422, choice.code, { field, detail: choice.message, extra: { options: choice.options } });
  }
  return { url: choice.asset.browser_download_url, sourceUrl: `https://github.com/${repo}` };
}

// deno-lint-ignore no-explicit-any
async function callWorker(url: string): Promise<any> {
  const res = await fetch(`${WORKER_URL}/inspect`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: `Bearer ${WORKER_SECRET}` },
    body: JSON.stringify({ url }),
  }).catch(() => null);
  if (!res) throw new Fail(503, "busy", { detail: "The APK reader is offline. Try again shortly." });
  const body = await res.json().catch(() => ({}));
  if (!res.ok) throw new Fail(res.status >= 500 ? 502 : 422, body.error ?? "internal", { field: "source" });
  return body;
}

async function storeImage(path: string, img: { mime: string; base64: string } | null): Promise<string | null> {
  if (!img) return null;
  const bytes = Uint8Array.from(atob(img.base64), (c) => c.charCodeAt(0));
  const { error } = await db.storage.from("app-images").upload(path, bytes, { contentType: img.mime, upsert: true });
  if (error) return null; // best effort: a listing without an icon still works
  return db.storage.from("app-images").getPublicUrl(path).data.publicUrl;
}

async function rejectAudit(user: string, reasons: string[]) {
  await db.rpc("record_rejected_post", { p_user_id: user, p_reasons: reasons });
}

async function submit(req: Request): Promise<Response> {
  const user = await userId(req);
  const { input, errors } = validatePost(await req.json().catch(() => null));
  if (!input) return json(400, { errors });

  const { url, sourceUrl } = await resolveApkUrl(input, user);
  const apk = await callWorker(url);

  // No name typed: use the APK's own label (it still goes through the filter).
  if (!input.name) input.name = (apk.label ?? "").trim().slice(0, 80);
  if (!input.name) throw new Fail(422, "name_missing", { field: "name" });

  // Fail fast on duplicates before the slower checks.
  const cls = await db.rpc("classify_submission", {
    p_package: apk.package_name, p_cert: apk.cert_sha256, p_file_sha256: apk.file_sha256,
    p_version_code: apk.version_code, p_user_id: user,
  });
  if (cls.error) throw dbFail(cls.error);
  if (cls.data.outcome === "reject") {
    throw dbFail({ message: cls.data.reason, details: JSON.stringify(cls.data) });
  }

  // Content filter on everything the TV will show, including the APK's own label.
  const terms = await db.from("filter_terms").select("term,category,match_type,reason");
  if (terms.error) throw new Fail(500, "internal");
  const compiled = compileTerms(terms.data as FilterTerm[]);
  if (compiled.skipped.length) console.warn("filter terms skipped", compiled.skipped);
  const filter = checkContent({
    name: input.name, description: input.description, tags: input.tags,
    developer_name: input.developer_name, apk_label: apk.label ?? "",
  }, compiled);
  if (filter.decision === "block") {
    await rejectAudit(user, filter.blocked.map((b) => `filter:${b.reason}:${b.term}`));
    const errs = filter.blocked.map((b) => ({
      code: `blocked_${b.reason}`, field: b.field, message: `${BLOCK_MESSAGES[b.reason]} (Found in the ${FIELD_LABELS[b.field]}.)`,
    }));
    return json(422, { errors: errs });
  }

  // A person looks at every post, however trusted the poster and clean the scan.
  const reviewReasons = [...filter.reviewReasons, "human_review"];

  const photos = [input.cover_url, ...input.preview_urls].filter(Boolean) as string[];
  if (photos.length) {
    const verdicts = await images.check(photos);
    if (verdicts.some((v) => v.verdict === "nudity")) {
      await rejectAudit(user, ["image_nudity"]);
      throw new Fail(422, "image_nudity", { field: "preview_urls" });
    }
    if (verdicts.some((v) => v.verdict === "unchecked")) reviewReasons.push("images_unchecked");
  }

  const scan = await (await scanQuota(1) ? scanner : stubMalwareScanner).lookup(apk.file_sha256);
  if (scan.verdict === "unknown") reviewReasons.push(`scanner_hits:${scan.hits}`);
  if (scan.verdict === "flagged") {
    await rejectAudit(user, ["malware_flagged"]);
    throw new Fail(422, "malware_flagged");
  }

  const iconUrl = await storeImage(`icons/${apk.file_sha256}`, apk.icon);
  const bannerUrl = await storeImage(`banners/${apk.file_sha256}`, apk.banner);

  const draft = await db.rpc("create_draft", {
    p_user_id: user,
    p: {
      package_name: apk.package_name, cert_sha256: apk.cert_sha256, file_sha256: apk.file_sha256,
      file_size: apk.file_size, version_code: apk.version_code, version_name: apk.version_name,
      min_sdk: apk.min_sdk, apk_url: url, apk_label: apk.label,
      permissions: apk.permissions, scan_status: scan.verdict,
      name: input.name, description: input.description, tags: input.tags,
      developer_name: input.developer_name, cover_url: input.cover_url ?? bannerUrl,
      preview_urls: input.preview_urls, icon_url: iconUrl, icon_phash: apk.icon?.phash ?? null,
      is_adult: filter.isAdult, source_type: input.source.type, source_url: sourceUrl,
      requested_code: input.requested_code, review_reasons: reviewReasons,
    },
  });
  if (draft.error) throw dbFail(draft.error);

  return json(200, {
    draft: {
      ...draft.data,
      listing: {
        name: input.name, description: input.description, tags: input.tags,
        developer_name: input.developer_name, icon_url: iconUrl, cover_url: input.cover_url ?? bannerUrl,
        preview_urls: input.preview_urls, is_adult: filter.isAdult,
      },
      apk: {
        package_name: apk.package_name, version_name: apk.version_name, version_code: apk.version_code,
        min_sdk: apk.min_sdk, file_size: apk.file_size, file_sha256: apk.file_sha256,
        cert_sha256: apk.cert_sha256, permissions: apk.permissions, tv_ready: apk.leanback, scan: scan.verdict,
      },
      warnings: apk.leanback ? [] : ["This app has no Android TV launcher entry; it may not appear on the TV home screen."],
    },
  });
}

async function confirm(req: Request): Promise<Response> {
  const p = await poster(req);
  const body = await req.json().catch(() => ({}));
  if (typeof body?.post_id !== "string") return json(400, { errors: [{ code: "bad_request", field: "post_id", message: "post_id is required." }] });
  const { data, error } = await db.rpc("confirm_post", { p_post_id: body.post_id, p_user_id: p.user });
  if (error) throw dbFail(error);
  // Let the TV that started the pairing show the result.
  if (p.pairingId) await db.rpc("record_pairing_post", { p_pairing_id: p.pairingId, p_post_id: body.post_id });
  return json(200, data);
}

async function discard(req: Request): Promise<Response> {
  const user = await userId(req);
  const body = await req.json().catch(() => ({}));
  if (typeof body?.post_id !== "string") return json(400, { errors: [{ code: "bad_request", field: "post_id", message: "post_id is required." }] });
  const { error } = await db.rpc("discard_own_draft", { p_post_id: body.post_id, p_user_id: user });
  if (error) throw dbFail(error);
  return json(200, {});
}

async function pair(req: Request): Promise<Response> {
  const p = await poster(req);
  if (!p.pairingId) return json(400, { errors: [{ code: "bad_request", field: "", message: "Send a pairing token or code." }] });
  return json(200, p.newToken ? { token: p.newToken } : {});
}

async function notePair(req: Request): Promise<Response> {
  const p = await poster(req, "note");
  const { data, error } = p.reviewAppId
    ? await db.rpc("review_target", { p_user_id: p.user, p_app_id: p.reviewAppId })
    : await db.rpc("note_target", { p_report_id: p.reportId });
  if (error) throw dbFail(error);
  const row = Array.isArray(data) ? data[0] : null;
  if (!row) throw new Fail(401, "pairing_invalid");
  const t = p.reviewAppId ? { ...row, kind: "review" } : row;
  return json(200, { ...(p.newToken ? { token: p.newToken } : {}), ...t });
}

async function saveNote(req: Request): Promise<Response> {
  const p = await poster(req, "note");
  const body = await req.json().catch(() => ({}));
  if (typeof body?.note !== "string") return json(400, { errors: [{ code: "bad_request", field: "note", message: "note is required." }] });
  const terms = await db.from("filter_terms").select("term,category,match_type,reason");
  if (terms.error) throw new Fail(500, "internal");
  const compiled = compileTerms(terms.data as FilterTerm[]);
  if (p.reviewAppId) {
    if (!Number.isInteger(body.stars) || body.stars < 1 || body.stars > 5) throw new Fail(422, "invalid_stars", { field: "stars" });
    const checked = checkReview(body.note, compiled);
    if (!checked.ok) throw new Fail(422, checked.code, { field: "note", detail: checked.message });
    // A phone page from before names sends none: the name there is stays.
    const name = typeof body.name === "string" ? checkReviewName(body.name, compiled) : null;
    if (name && !name.ok) throw new Fail(422, name.code, { field: "name", detail: name.message });
    const saved = await db.rpc("save_review", {
      p_user_id: p.user, p_app_id: p.reviewAppId, p_stars: body.stars, p_body: checked.review ?? "",
      ...(name ? { p_author: name.name } : {}),
    });
    if (saved.error) throw dbFail(saved.error);
    return json(200, saved.data[0]);
  }
  const r = checkNote(body.note, compiled);
  if (!r.ok) throw new Fail(422, r.code, { field: "note", detail: r.message });
  const { data, error } = await db.rpc("set_report_note", { p_report_id: p.reportId, p_note: r.note ?? "" });
  if (error) throw dbFail(error);
  return json(200, { note: data });
}

// Whether today's VirusTotal cap has room for n more requests; counts them if so.
async function scanQuota(n: number): Promise<boolean> {
  if (!SCANS_ON) return false;
  const { data, error } = await db.rpc("take_scan_quota", { p_n: n });
  if (error) console.error("scan quota", error.message);
  return !error && data === true;
}

// Only the database's cron jobs call /ingest/scan and /ingest/track.
function requireCronSecret(req: Request) {
  const given = new TextEncoder().encode(req.headers.get("x-freesail-scan-secret") ?? "");
  const wanted = new TextEncoder().encode(SCAN_SECRET);
  // Constant-time comparison, so response timing doesn't leak the secret.
  let diff = given.length ^ wanted.length;
  for (let i = 0; i < wanted.length; i++) diff |= wanted[i] ^ (given[i] ?? 0);
  if (wanted.length < 32 || diff !== 0) throw new Fail(401, "unauthorized");
}

// The same, for one version: tracker versions take the tracker's share (decision 0005).
async function versionScanQuota(versionId: string, n: number): Promise<boolean> {
  if (!SCANS_ON) return false;
  const { data, error } = await db.rpc("take_scan_quota_for", { p_version_id: versionId, p_n: n });
  if (error) console.error("scan quota", error.message);
  return !error && data === true;
}

// Check files waiting for a malware scan; have the worker upload unseen ones.
async function scanPending(req: Request): Promise<Response> {
  requireCronSecret(req);
  if (!SCANS_ON) return json(200, { checked: 0 });

  // One file per run (at most 3 requests): VirusTotal allows 4 a minute.
  const { data, error } = await db.rpc("claim_scan");
  if (error) throw dbFail(error);
  for (const v of data as { version_id: string; file_sha256: string; apk_url: string }[]) {
    const r = await scanner.lookup(v.file_sha256);
    if (r.verdict !== "pending") {
      const saved = await db.rpc("record_scan", { p_version_id: v.version_id, p_status: r.verdict, p_hits: r.hits });
      if (saved.error) throw dbFail(saved.error);
    } else if (r.missing) {
      // VirusTotal has never seen this file: it needs a second clean check later (decision 0003).
      const noted = await db.rpc("note_scan_unseen", { p_version_id: v.version_id });
      if (noted.error) console.error("scan unseen not noted", v.version_id, noted.error.message);
    }
    if (r.verdict === "pending" && r.missing && await versionScanQuota(v.version_id, 2)) { // the worker gets an address, then sends the file
      const sent = await fetch(`${WORKER_URL}/scan`, {
        method: "POST",
        headers: { "content-type": "application/json", authorization: `Bearer ${WORKER_SECRET}` },
        body: JSON.stringify({ url: v.apk_url, sha256: v.file_sha256 }),
      }).catch(() => null);
      if (!sent || !sent.ok) console.error("scan upload not started", v.version_id, sent ? sent.status : "no answer");
    }
  }
  return json(200, { checked: data.length });
}

// Look at tracked apps' upstream sources (decision 0004). Only release
// metadata and headers are read; the database logs what changed and queues
// new files for inspection.
async function trackSources(req: Request): Promise<Response> {
  requireCronSecret(req);
  const { data, error } = await db.rpc("claim_sources", { p_limit: 10 });
  if (error) throw dbFail(error);
  const sources = data as Source[];
  const outcomes = await Promise.all(sources.map(async (s) => {
    const d = await detect(s, { githubToken: GITHUB_TOKEN });
    const saved = await db.rpc("record_source_check", {
      p_source_id: s.source_id, p_seen: d.seen, p_etag: d.etag, p_not_modified: d.notModified,
      p_hold: d.hold, p_detail: d.detail, p_error: d.error,
    });
    if (saved.error) console.error("source check not recorded", s.source_id, saved.error.message);
    return saved.error ? "unrecorded" : String(saved.data);
  }));
  const counts: Record<string, number> = {};
  for (const o of outcomes) counts[o] = (counts[o] ?? 0) + 1;
  return json(200, { checked: sources.length, outcomes: counts });
}

// Inspect one queued tracker file with the worker (decision 0005). The
// database checks it against the listing and decides: logged only (no
// tracker account yet), or a version in review from the tracker account.
async function inspectTracked(req: Request): Promise<Response> {
  requireCronSecret(req);
  if (!WORKER_URL || !WORKER_SECRET) return json(200, { inspected: 0 });
  const { data, error } = await db.rpc("claim_tracker_inspection");
  if (error) throw dbFail(error);
  const rows = data as { inspection_id: number; app_id: string; apk_url: string }[];
  if (rows.length === 0) return json(200, { inspected: 0 });
  const job = rows[0];
  const res = await fetch(`${WORKER_URL}/inspect`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: `Bearer ${WORKER_SECRET}` },
    body: JSON.stringify({ url: job.apk_url }),
    signal: AbortSignal.timeout(140_000),
  }).catch(() => null);
  const v = workerVerdict(res?.status ?? 0, res ? await res.json().catch(() => null) : null);
  const saved = await db.rpc("record_tracker_inspection", {
    p_inspection_id: job.inspection_id, p_facts: v.facts, p_error: v.error, p_final: v.final,
  });
  if (saved.error) throw dbFail(saved.error);
  return json(200, { inspected: 1, decision: saved.data });
}

async function route(req: Request): Promise<Response> {
  try {
    if (req.method === "OPTIONS") return new Response(null, { status: 204 });
    if (req.method !== "POST") return json(405, { errors: [{ code: "method", field: "", message: "Use POST." }] });
    const path = new URL(req.url).pathname.replace(/\/+$/, "");
    if (path.endsWith("/ingest/note/pair")) return await notePair(req);
    if (path.endsWith("/ingest/note")) return await saveNote(req);
    if (path.endsWith("/ingest/confirm")) return await confirm(req);
    if (path.endsWith("/ingest/discard")) return await discard(req);
    if (path.endsWith("/ingest/scan")) return await scanPending(req);
    if (path.endsWith("/ingest/track/inspect")) return await inspectTracked(req);
    if (path.endsWith("/ingest/track")) return await trackSources(req);
    if (path.endsWith("/ingest/pair")) return await pair(req);
    if (path.endsWith("/ingest")) return await submit(req);
    return json(404, { errors: [{ code: "not_found", field: "", message: "Not found." }] });
  } catch (e) {
    if (e instanceof Fail) return json(e.status, { errors: e.errors, ...(e.extra ? { details: e.extra } : {}) });
    console.error(e);
    return json(500, { errors: [{ code: "internal", field: "", message: message("internal") }] });
  }
}

Deno.serve(async (req) => withCors(req, await route(req)));
