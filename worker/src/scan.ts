// Send a file to VirusTotal. The worker gets a one-time address with its own
// key (virustotal.ts); callers send only the file's link and hash.

import fs from "node:fs";
import fsp from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { downloadTo, type DownloadLimits } from "./download.ts";
import { WorkerError } from "./errors.ts";
import type { VirusTotal } from "./virustotal.ts";

export { virusTotalUrl } from "./virustotal.ts";

export async function sendToVirusTotal(
  job: { url: string; sha256: string; format?: string },
  limits: DownloadLimits,
  vt: VirusTotal,
  download: typeof downloadTo = downloadTo,
): Promise<void> {
  const dir = await fsp.mkdtemp(path.join(os.tmpdir(), "scan-"));
  const apk = path.join(dir, "app.apk");
  try {
    const dl = await download(job.url, apk, limits);
    if (dl.sha256 !== job.sha256) {
      throw new WorkerError("file_changed", "The file at this link is no longer the one that was posted.");
    }
    const uploadUrl = await vt.uploadUrl();
    const form = new FormData();
    form.append("file", await fs.openAsBlob(apk, { type: "application/octet-stream" }), `app.${job.format ?? "apk"}`);
    await vt.submit(uploadUrl, form);
  } finally {
    await fsp.rm(dir, { recursive: true, force: true });
  }
}
