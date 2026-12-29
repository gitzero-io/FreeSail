// The worker's HTTP handler (server.ts reads the environment and listens).
//
//   POST /inspect    {"url": "https://..."}      -> APK facts (see inspect.ts)
//   POST /inspect/file {"url": "https://..."}    -> facts of a Windows, macOS or
//                                                   Linux file (see desktop.ts)
//   POST /scan       {"url", "sha256", "format"?} -> 202; sends the file to
//                                                   VirusTotal in the background
//   POST /vt/lookup  {"sha256"}                  -> {"status", "stats"?}: VirusTotal's
//                                                   HTTP status and engine counts
//   GET  /healthz                                -> {"ok": true}
//
// Only the ingest Edge Function calls this, with a shared secret in
// "Authorization: Bearer <WORKER_SECRET>", after taking VirusTotal quota from
// the database for every request (decision 0003). The worker holds no
// database keys: if a malicious APK ever tricked it, there'd be nothing to
// steal but its own VirusTotal key, which it never logs or returns.

import crypto from "node:crypto";
import http from "node:http";
import type { DownloadLimits } from "./download.ts";
import { inspectFile } from "./desktop.ts";
import { WorkerError } from "./errors.ts";
import { inspectApk, type Tools } from "./inspect.ts";
import { sendToVirusTotal } from "./scan.ts";
import { sha256Param, type VirusTotal } from "./virustotal.ts";

export interface AppConfig {
  secret: string;
  maxConcurrent: number;
  limits: DownloadLimits;
  tools: Tools;
  vt: VirusTotal;
  log?: (line: string) => void;
  inspect?: typeof inspectApk;
  inspectFile?: typeof inspectFile;
  scan?: typeof sendToVirusTotal;
}

const ROUTES = new Set(["/inspect", "/inspect/file", "/scan", "/vt/lookup"]);

export function createApp(cfg: AppConfig): http.RequestListener {
  const log = cfg.log ?? ((line: string) => console.log(line));
  const inspect = cfg.inspect ?? inspectApk;
  const inspectOther = cfg.inspectFile ?? inspectFile;
  const scan = cfg.scan ?? sendToVirusTotal;
  let running = 0;

  function send(res: http.ServerResponse, status: number, body: unknown) {
    const json = JSON.stringify(body);
    res.writeHead(status, { "content-type": "application/json", "content-length": Buffer.byteLength(json) });
    res.end(json);
  }

  function authorized(req: http.IncomingMessage): boolean {
    const given = Buffer.from(req.headers.authorization ?? "");
    const wanted = Buffer.from(`Bearer ${cfg.secret}`);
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

  function urlParam(raw: unknown): string {
    if (typeof raw !== "string" || raw.length > 2048) throw new WorkerError("bad_request", 'Send {"url": "https://..."}.', 400);
    return raw;
  }

  // The file type, only used to name the file for VirusTotal. An APK unless it says otherwise.
  function formatParam(raw: unknown): string | undefined {
    if (raw === undefined) return undefined;
    if (typeof raw !== "string" || !/^[a-z0-9]{2,12}(\.[a-z0-9]{2,4})?$/.test(raw)) throw new WorkerError("bad_request", "format must be a file type, like exe.", 400);
    return raw;
  }

  return async (req, res) => {
    const started = Date.now();
    try {
      if (req.method === "GET" && req.url === "/healthz") return send(res, 200, { ok: true });
      if (req.method !== "POST" || !ROUTES.has(req.url ?? "")) return send(res, 404, { error: "not_found" });
      if (!authorized(req)) return send(res, 401, { error: "unauthorized" });

      const body = (await readJson(req)) as Record<string, unknown> | null;

      if (req.url === "/vt/lookup") {
        const result = await cfg.vt.lookup(sha256Param(body?.sha256));
        log(JSON.stringify({ event: "vt_lookup", status: result.status, ms: Date.now() - started }));
        return send(res, 200, result);
      }

      const url = urlParam(body?.url);
      const sha256 = req.url === "/scan" ? sha256Param(body?.sha256) : null;
      const format = sha256 ? formatParam(body?.format) : undefined;
      if (sha256 && !cfg.vt.configured) throw new WorkerError("virustotal_not_configured", "VirusTotal is not configured on the worker.", 503);
      if (running >= cfg.maxConcurrent) {
        res.setHeader("retry-after", "10");
        return send(res, 503, { error: "busy", message: "The worker is busy; try again shortly." });
      }

      running++;
      if (sha256) {
        scan({ url, sha256, ...(format && { format }) }, cfg.limits, cfg.vt)
          .then(() => log(JSON.stringify({ event: "scan_sent", ms: Date.now() - started })))
          .catch((e) => log(JSON.stringify({ event: "scan_failed", code: e instanceof WorkerError ? `${e.code}: ${e.message}` : "internal" })))
          .finally(() => running--);
        return send(res, 202, { ok: true });
      }
      try {
        if (req.url === "/inspect/file") {
          const file = await inspectOther(url, cfg.tools, cfg.limits);
          log(JSON.stringify({ event: "inspected_file", platform: file.platform, format: file.format, size: file.file_size, ms: Date.now() - started }));
          return send(res, 200, file);
        }
        const result = await inspect(url, cfg.tools, cfg.limits);
        log(JSON.stringify({ event: "inspected", package: result.package_name, size: result.file_size, ms: Date.now() - started }));
        return send(res, 200, result);
      } finally {
        running--;
      }
    } catch (e) {
      if (e instanceof WorkerError) {
        log(JSON.stringify({ event: "rejected", code: e.code, message: e.message, ms: Date.now() - started }));
        return send(res, e.status, { error: e.code, message: e.message });
      }
      console.error(e);
      return send(res, 500, { error: "internal", message: "Something went wrong reading the file." });
    }
  };
}
