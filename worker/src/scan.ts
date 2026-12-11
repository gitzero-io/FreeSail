// Send an APK to VirusTotal. The caller passes a one-time upload address and
// its API key; the worker stores neither.

import fs from "node:fs";
import fsp from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { downloadTo, type DownloadLimits } from "./download.ts";
import { WorkerError } from "./errors.ts";

// The key is sent along, so only ever to VirusTotal itself, over https.
export function virusTotalUrl(raw: unknown): URL {
  let url: URL | null = null;
  try {
    url = new URL(String(raw));
  } catch { /* handled below */ }
  // VirusTotal's own examples are http://, so upgrade.
  if (url?.protocol === "http:" && !url.port) url.protocol = "https:";
  if (!url || url.protocol !== "https:" || !(url.hostname === "virustotal.com" || url.hostname.endsWith(".virustotal.com")) || url.port || url.username || url.password) {
    throw new WorkerError("bad_request", `Not a VirusTotal upload address: ${url ? `${url.protocol}//${url.host}` : "unreadable"}`, 400);
  }
  return url;
}

export async function sendToVirusTotal(
  job: { url: string; sha256: string; uploadUrl: URL; apiKey: string },
  limits: DownloadLimits,
): Promise<void> {
  const dir = await fsp.mkdtemp(path.join(os.tmpdir(), "scan-"));
  const apk = path.join(dir, "app.apk");
  try {
    const dl = await downloadTo(job.url, apk, limits);
    if (dl.sha256 !== job.sha256) {
      throw new WorkerError("file_changed", "The file at this link is no longer the one that was posted.");
    }
    const form = new FormData();
    form.append("file", await fs.openAsBlob(apk, { type: "application/octet-stream" }), "app.apk");
    const res = await fetch(job.uploadUrl, {
      method: "POST", body: form, headers: { "x-apikey": job.apiKey },
      redirect: "error", signal: AbortSignal.timeout(280_000),
    });
    await res.body?.cancel();
    if (!res.ok) throw new WorkerError("scan_upload_failed", `VirusTotal answered HTTP ${res.status}.`, 502);
  } finally {
    await fsp.rm(dir, { recursive: true, force: true });
  }
}
