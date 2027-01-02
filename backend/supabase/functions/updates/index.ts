// New versions of files for Windows, macOS and Linux, and whether store pages and websites are still there (decision 0044).
//   POST /updates  -> 200 {looked, found, read?}   from the database's cron job only (x-freesail-scan-secret)
// Apart from ingest on purpose: it never handles posts or uploads, and can't publish anything.

import { createClient } from "npm:@supabase/supabase-js@2";
import { workerVerdict } from "../_shared/tracker.ts";
import { remembering, watch, type Watched } from "../_shared/watch.ts";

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

async function look(): Promise<{ looked: number; found: number }> {
  const jobs = await call<Watched[]>("claim_download_checks", { p_limit: 20 });
  const once = remembering(fetch);
  const results = await Promise.allSettled(jobs.map(async (j) => {
    const r = await watch(j, { fetch: once, githubToken: env("GITHUB_TOKEN") || undefined });
    return await call<string>("record_download_check", { p_download_id: j.download_id, p_seen: r.seen, p_url: r.url, p_note: r.note, p_error: r.error });
  }));
  for (const r of results) if (r.status === "rejected") console.error("updates", r.reason);
  return { looked: jobs.length, found: results.filter((r) => r.status === "fulfilled" && r.value === "found").length };
}

async function read(): Promise<string | undefined> {
  if (!WORKER_URL || !WORKER_SECRET) return;
  const [job] = await call<{ update_id: string; url: string }[]>("claim_file_read");
  if (!job) return;
  const res = await fetch(`${WORKER_URL}/inspect/file`, {
    method: "POST",
    headers: { "content-type": "application/json", authorization: `Bearer ${WORKER_SECRET}` },
    body: JSON.stringify({ url: job.url }),
    signal: AbortSignal.timeout(130_000),
  }).catch(() => null);
  const body = res ? await res.json().catch(() => null) : null;
  const v = workerVerdict(res?.status ?? 0, body);
  return await call("record_file_read", { p_update_id: job.update_id, p_facts: v.facts && body, p_error: v.error, p_final: v.final });
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json(405, { error: "method" });
  if (!fromCron(req)) return json(401, { error: "unauthorized" });
  // Each step on its own: one that fails is tried again by a later run.
  const [looked, wasRead] = await Promise.allSettled([look(), read()]);
  for (const s of [looked, wasRead]) if (s.status === "rejected") console.error("updates", s.reason);
  return json(200, {
    ...(looked.status === "fulfilled" ? looked.value : { looked: "error" }),
    read: wasRead.status === "fulfilled" ? wasRead.value : "error",
  });
});
