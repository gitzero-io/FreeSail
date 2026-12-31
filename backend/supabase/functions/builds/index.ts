// The other builds of listed versions, one APK per processor (decision 0039).
//   POST /builds  -> 200 {looked, read?, scan?}   from the database's cron job only (x-freesail-scan-secret)
// Apart from ingest on purpose: it never handles posts or uploads, and can't publish a version.

import { createClient } from "npm:@supabase/supabase-js@2";
import { lookForBuilds } from "../_shared/builds.ts";
import { workerVirusTotalScanner } from "../_shared/moderation.ts";
import { workerVerdict } from "../_shared/tracker.ts";

const env = (k: string) => Deno.env.get(k) ?? "";
const WORKER_URL = env("WORKER_URL");
const WORKER_SECRET = env("WORKER_SECRET");
const db = createClient(env("SUPABASE_URL"), env("SUPABASE_SERVICE_ROLE_KEY"), { auth: { persistSession: false } });
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });

function fromCron(req: Request): boolean {
  const given = new TextEncoder().encode(req.headers.get("x-freesail-scan-secret") ?? "");
  const wanted = new TextEncoder().encode(env("SCAN_SECRET"));
  let diff = given.length ^ wanted.length;   // constant time, so the answer's timing says nothing
  for (let i = 0; i < wanted.length; i++) diff |= wanted[i] ^ (given[i] ?? 0);
  return wanted.length >= 32 && diff === 0;
}

async function call<T>(name: string, args: Record<string, unknown> = {}): Promise<T> {
  const { data, error } = await db.rpc(name, args);
  if (error) throw new Error(`${name}: ${error.message}`);
  return data as T;
}

const worker = (route: string, body: unknown, timeoutMs: number) =>
  fetch(`${WORKER_URL}${route}`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: `Bearer ${WORKER_SECRET}` },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(timeoutMs),
  }).catch(() => null);

async function look(): Promise<number> {
  const jobs = await call<{ version_id: string; apk_url: string }[]>("claim_build_looks", { p_limit: 10 });
  await Promise.all(jobs.map(async (j) => {
    let builds: unknown[] = [], error: string | null = null;
    try {
      builds = await lookForBuilds(j.apk_url, env("GITHUB_TOKEN") || undefined);
    } catch (e) {
      error = (e as Error).message;
    }
    await call("record_build_look", { p_version_id: j.version_id, p_builds: builds, p_error: error });
  }));
  return jobs.length;
}

async function scan(): Promise<string | undefined> {
  const [b] = await call<{ build_id: string; file_sha256: string; apk_url: string }[]>("claim_build_scan");
  if (!b) return;
  const r = await workerVirusTotalScanner(WORKER_URL, WORKER_SECRET).lookup(b.file_sha256);
  if (r.verdict !== "pending") return await call("record_build_scan", { p_build_id: b.build_id, p_status: r.verdict, p_hits: r.hits });
  if (!r.missing) return "pending";
  await call("note_build_unseen", { p_build_id: b.build_id });
  if (!await call<boolean>("take_download_scan_quota", { p_n: 2 })) return "no_quota"; // an address to send to, then the file
  const sent = await worker("/scan", { url: b.apk_url, sha256: b.file_sha256 }, 20_000);
  await sent?.body?.cancel();
  return sent?.ok ? "sent" : "not_sent";
}

async function read(): Promise<string | undefined> {
  const [b] = await call<{ build_id: string; apk_url: string }[]>("claim_build_read");
  if (!b) return;
  const res = await worker("/inspect", { url: b.apk_url }, 110_000);
  const v = workerVerdict(res?.status ?? 0, res ? await res.json().catch(() => null) : null);
  return await call("record_build_read", { p_build_id: b.build_id, p_facts: v.facts, p_error: v.error, p_final: v.final });
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json(405, { error: "method" });
  if (!fromCron(req)) return json(401, { error: "unauthorized" });
  if (!WORKER_URL || !WORKER_SECRET) return json(200, { looked: 0 });
  // Each step on its own: one that fails is tried again by a later run.
  const [looked, scanned, wasRead] = await Promise.allSettled([look(), scan(), read()]);
  for (const s of [looked, scanned, wasRead]) if (s.status === "rejected") console.error("builds", s.reason);
  const value = <T>(s: PromiseSettledResult<T>) => s.status === "fulfilled" ? s.value : "error";
  return json(200, { looked: value(looked), scan: value(scanned), read: value(wasRead) });
});
