// Download an APK to a file, computing SHA-256 on the way, with hard limits.
// See netSafety.ts for why every hop is validated.

import crypto from "node:crypto";
import fs from "node:fs";
import https from "node:https";
import { WorkerError } from "./errors.ts";
import { safeLookup, validateUrl } from "./netSafety.ts";

export interface DownloadLimits {
  maxBytes: number;
  maxRedirects: number;
  idleTimeoutMs: number; // no data for this long -> give up
  totalTimeoutMs: number; // whole download, all redirects included
}

export const DEFAULT_LIMITS: DownloadLimits = {
  maxBytes: 300 * 1024 * 1024,
  maxRedirects: 5,
  idleTimeoutMs: 30_000,
  totalTimeoutMs: 180_000,
};

export interface DownloadResult {
  sha256: string;
  size: number;
  finalUrl: string;
}

const agent = new https.Agent({ lookup: safeLookup as never, keepAlive: false });

function mb(n: number): string {
  return `${Math.round(n / 1024 / 1024)} MB`;
}

export async function downloadTo(rawUrl: string, dest: string, limits = DEFAULT_LIMITS): Promise<DownloadResult> {
  const deadline = Date.now() + limits.totalTimeoutMs;
  let url = validateUrl(rawUrl);

  for (let hop = 0; hop <= limits.maxRedirects; hop++) {
    const res = await request(url, limits, deadline);
    const status = res.statusCode ?? 0;

    if ([301, 302, 303, 307, 308].includes(status)) {
      res.resume();
      const location = res.headers.location;
      if (!location) throw new WorkerError("download_failed", "The server sent a redirect without a target.", 502);
      url = validateUrl(new URL(location, url).toString());
      continue;
    }
    if (status !== 200) {
      res.resume();
      throw new WorkerError("download_failed", `The server answered HTTP ${status}.`, 502);
    }

    const declared = Number(res.headers["content-length"] ?? NaN);
    if (Number.isFinite(declared) && declared > limits.maxBytes) {
      res.destroy();
      throw new WorkerError("too_large", `The APK is ${mb(declared)}; the limit is ${mb(limits.maxBytes)}.`, 413);
    }
    return await saveBody(res, dest, url.toString(), limits, deadline);
  }
  throw new WorkerError("download_failed", "Too many redirects.", 502);
}

function request(url: URL, limits: DownloadLimits, deadline: number) {
  return new Promise<import("node:http").IncomingMessage>((resolve, reject) => {
    const req = https.get(url, {
      agent,
      headers: { "user-agent": "FreeSail-ingest/1.0", accept: "*/*" },
      timeout: Math.min(limits.idleTimeoutMs, Math.max(1, deadline - Date.now())),
    });
    req.on("response", resolve);
    req.on("timeout", () => req.destroy(new WorkerError("timeout", "The download timed out.", 504)));
    req.on("error", (e) =>
      reject(e instanceof WorkerError ? e : new WorkerError("download_failed", `Couldn't download the APK: ${e.message}`, 502)),
    );
  });
}

function saveBody(
  res: import("node:http").IncomingMessage,
  dest: string,
  finalUrl: string,
  limits: DownloadLimits,
  deadline: number,
): Promise<DownloadResult> {
  return new Promise((resolve, reject) => {
    const hash = crypto.createHash("sha256");
    const out = fs.createWriteStream(dest, { flags: "wx" });
    let size = 0;
    let failed = false;

    const fail = (e: WorkerError) => {
      if (failed) return;
      failed = true;
      clearTimeout(timer);
      res.destroy();
      out.destroy();
      reject(e);
    };
    const timer = setTimeout(
      () => fail(new WorkerError("timeout", "The download took too long.", 504)),
      Math.max(1, deadline - Date.now()),
    );
    res.setTimeout(limits.idleTimeoutMs, () => fail(new WorkerError("timeout", "The download stalled.", 504)));

    res.on("data", (chunk: Buffer) => {
      size += chunk.length;
      if (size > limits.maxBytes) {
        return fail(new WorkerError("too_large", `The APK is over the ${mb(limits.maxBytes)} limit.`, 413));
      }
      hash.update(chunk);
      if (!out.write(chunk)) {
        res.pause();
        out.once("drain", () => res.resume());
      }
    });
    res.on("error", (e) => fail(new WorkerError("download_failed", `The download broke off: ${e.message}`, 502)));
    out.on("error", (e) => fail(new WorkerError("internal", `Couldn't save the download: ${e.message}`, 500)));
    res.on("end", () => {
      if (failed) return;
      out.end(() => {
        clearTimeout(timer);
        resolve({ sha256: hash.digest("hex"), size, finalUrl });
      });
    });
  });
}
