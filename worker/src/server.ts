// FreeSail APK ingest worker.
//
//   POST /inspect   {"url": "https://..."}  -> APK facts (see inspect.ts)
//   POST /scan      {"url", "sha256", "upload_url", "api_key"} -> 202; sends
//                   the APK to VirusTotal in the background (see scan.ts)
//   GET  /healthz                          -> "ok"
//
// Only the ingest Edge Function calls this, with a shared secret in
// "Authorization: Bearer <WORKER_SECRET>". The worker holds no database
// keys: if a malicious APK ever tricked it, there'd be nothing to steal.

import crypto from "node:crypto";
import http from "node:http";
import { DEFAULT_LIMITS } from "./download.ts";
import { WorkerError } from "./errors.ts";
import { inspectApk, type Tools } from "./inspect.ts";
import { sendToVirusTotal, virusTotalUrl } from "./scan.ts";

const secret = process.env.WORKER_SECRET ?? "";
if (secret.length < 32) {
  console.error("WORKER_SECRET must be set to at least 32 characters.");
  process.exit(1);
}
const port = Number(process.env.PORT ?? 8080);
const maxConcurrent = Number(process.env.MAX_CONCURRENT ?? 2);
const limits = {
  ...DEFAULT_LIMITS,
  maxBytes: Number(process.env.MAX_APK_MB ?? 300) * 1024 * 1024,
};
const tools: Tools = {
  aapt2: process.env.AAPT2 ?? "aapt2",
  apksigner: process.env.APKSIGNER ?? "apksigner",
  unzip: process.env.UNZIP ?? "unzip",
};

let running = 0;

function send(res: http.ServerResponse, status: number, body: unknown) {
  const json = JSON.stringify(body);
  res.writeHead(status, { "content-type": "application/json", "content-length": Buffer.byteLength(json) });
  res.end(json);
}

function authorized(req: http.IncomingMessage): boolean {
  const given = Buffer.from(req.headers.authorization ?? "");
  const wanted = Buffer.from(`Bearer ${secret}`);
  // Constant-time comparison, so response timing doesn't leak the secret.
  return given.length === wanted.length && crypto.timingSafeEqual(given, wanted);
}

async function readJson(req: http.IncomingMessage, maxBytes = 32 * 1024): Promise<unknown> {
  let size = 0;
  const chunks: Buffer[] = [];
  for await (const chunk of req) {
    size += (chunk as Buffer).length;
    if (size > maxBytes) throw new WorkerError("bad_request", "Request body too large.", 413);
    chunks.push(chunk as Buffer);
  }
  try {
    return JSON.parse(Buffer.concat(chunks).toString("utf8"));
  } catch {
    throw new WorkerError("bad_request", "Body must be JSON.", 400);
  }
}

const server = http.createServer(async (req, res) => {
  const started = Date.now();
  try {
    if (req.method === "GET" && req.url === "/healthz") return send(res, 200, { ok: true });
    if (req.method !== "POST" || (req.url !== "/inspect" && req.url !== "/scan")) return send(res, 404, { error: "not_found" });
    if (!authorized(req)) return send(res, 401, { error: "unauthorized" });

    const body = (await readJson(req)) as { url?: unknown; sha256?: unknown; upload_url?: unknown; api_key?: unknown };
    if (typeof body?.url !== "string" || body.url.length > 2048) {
      throw new WorkerError("bad_request", 'Send {"url": "https://..."}.', 400);
    }
    const uploadUrl = req.url === "/scan" ? virusTotalUrl(body.upload_url) : null;
    if (uploadUrl && (typeof body.sha256 !== "string" || typeof body.api_key !== "string")) {
      throw new WorkerError("bad_request", "sha256 and api_key are required.", 400);
    }
    if (running >= maxConcurrent) {
      res.setHeader("retry-after", "10");
      return send(res, 503, { error: "busy", message: "The worker is busy; try again shortly." });
    }

    running++;
    if (uploadUrl) {
      sendToVirusTotal({ url: body.url, sha256: body.sha256 as string, uploadUrl, apiKey: body.api_key as string }, limits)
        .then(() => console.log(JSON.stringify({ event: "scan_sent", ms: Date.now() - started })))
        .catch((e) => console.log(JSON.stringify({ event: "scan_failed", code: e instanceof WorkerError ? `${e.code}: ${e.message}` : "internal" })))
        .finally(() => running--);
      return send(res, 202, { ok: true });
    }
    try {
      const result = await inspectApk(body.url, tools, limits);
      console.log(JSON.stringify({ event: "inspected", package: result.package_name, size: result.file_size, ms: Date.now() - started }));
      return send(res, 200, result);
    } finally {
      running--;
    }
  } catch (e) {
    if (e instanceof WorkerError) {
      console.log(JSON.stringify({ event: "rejected", code: e.code, message: e.message, ms: Date.now() - started }));
      return send(res, e.status, { error: e.code, message: e.message });
    }
    console.error(e);
    return send(res, 500, { error: "internal", message: "Something went wrong reading the APK." });
  }
});

server.requestTimeout = 300_000;
server.listen(port, () => console.log(`worker listening on :${port}`));
