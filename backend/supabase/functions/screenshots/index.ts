// Screenshots for apps that have none, from the app's own GitHub repository (decision 0037).
//   POST /screenshots  -> 200 {checked, outcomes}   from the database's cron job only (x-freesail-scan-secret)
// Apart from ingest on purpose: this one never handles files or posts, it only stores links.

import { createClient } from "npm:@supabase/supabase-js@2";
import { findScreenshots } from "../_shared/screenshots.ts";

const env = (k: string) => Deno.env.get(k) ?? "";
const db = createClient(env("SUPABASE_URL"), env("SUPABASE_SERVICE_ROLE_KEY"), { auth: { persistSession: false } });
const json = (status: number, body: unknown) => new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });

function fromCron(req: Request): boolean {
  const given = new TextEncoder().encode(req.headers.get("x-freesail-scan-secret") ?? "");
  const wanted = new TextEncoder().encode(env("SCAN_SECRET"));
  let diff = given.length ^ wanted.length;   // constant time, so the answer's timing says nothing
  for (let i = 0; i < wanted.length; i++) diff |= wanted[i] ^ (given[i] ?? 0);
  return wanted.length >= 32 && diff === 0;
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json(405, { error: "method" });
  if (!fromCron(req)) return json(401, { error: "unauthorized" });
  const { data, error } = await db.rpc("claim_screenshots", { p_limit: 4 });
  if (error) { console.error("claim_screenshots", error.message); return json(500, { error: "claim" }); }
  const outcomes: Record<string, number> = {};
  for (const job of data as { app_id: string; repo: string }[]) {
    let outcome = "error", urls: string[] = [];
    try { ({ outcome, urls } = await findScreenshots(job.repo, env("GITHUB_TOKEN") || undefined)); }
    catch (e) { console.error("screenshots", job.repo, (e as Error).message); }
    const saved = await db.rpc("record_screenshots", { p_app_id: job.app_id, p_repo: job.repo, p_outcome: outcome, p_urls: urls });
    if (saved.error) { console.error("record_screenshots", job.repo, saved.error.message); outcome = "error"; }
    outcomes[outcome] = (outcomes[outcome] ?? 0) + 1;
  }
  return json(200, { checked: (data as unknown[]).length, outcomes });
});
