// Download one APK and read everything FreeSail needs from it, using
// Google's own tools (aapt2, apksigner) so the answers match what Android
// itself sees.

import { execFile } from "node:child_process";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { downloadTo, type DownloadLimits } from "./download.ts";
import { WorkerError } from "./errors.ts";
import { iconHash, MIME, pngSize, sniffImage } from "./images.ts";
import { hasTvLauncherEntry, parseBadging, parseManifestRefs, parseResourceFiles, parseSignature, pickBitmap } from "./parsers.ts";

export interface Tools {
  aapt2: string;
  apksigner: string;
  unzip: string;
}

export interface ImageOut {
  mime: string;
  base64: string;
  width: number | null;
  height: number | null;
}

export interface InspectResult {
  file_sha256: string;
  file_size: number;
  final_url: string;
  package_name: string;
  version_code: number;
  version_name: string | null;
  min_sdk: number | null;
  target_sdk: number | null;
  label: string | null;
  permissions: string[];
  cert_sha256: string;
  leanback: boolean;
  icon: (ImageOut & { phash: string | null }) | null;
  banner: ImageOut | null;
}

const MAX_IMAGE_BYTES = 4 * 1024 * 1024;

interface RunResult {
  code: number;
  stdout: string;
  stderr: string;
}

// execFile, never a shell: file names from the APK can't inject commands.
function run(cmd: string, args: string[], timeoutMs = 120_000, maxBuffer = 64 * 1024 * 1024): Promise<RunResult> {
  return new Promise((resolve, reject) => {
    execFile(cmd, args, { timeout: timeoutMs, maxBuffer, encoding: "utf8" }, (err, stdout, stderr) => {
      if (err && (err as NodeJS.ErrnoException).code === "ENOENT") {
        return reject(new WorkerError("internal", `${cmd} is not installed`, 500));
      }
      if (err && err.killed) return reject(new WorkerError("timeout", `${path.basename(cmd)} took too long`, 504));
      if (err && /maxBuffer/i.test(err.message)) {
        return reject(new WorkerError("not_an_apk", `${path.basename(cmd)} produced too much output`));
      }
      const code = err ? (typeof err.code === "number" ? err.code : 1) : 0;
      resolve({ code, stdout, stderr });
    });
  });
}

function readEntry(tools: Tools, apk: string, entry: string): Promise<Buffer | null> {
  return new Promise((resolve) => {
    // "--" isn't supported by unzip; entry paths are pre-checked by
    // isSafeEntryPath (no leading "-", no wildcards).
    execFile(tools.unzip, ["-p", apk, entry], { encoding: "buffer", maxBuffer: MAX_IMAGE_BYTES, timeout: 15_000 },
      (err, stdout) => resolve(err || stdout.length === 0 ? null : stdout));
  });
}

async function extractImage(tools: Tools, apk: string, resources: string, id: string | null): Promise<ImageOut | null> {
  if (!id) return null;
  const file = pickBitmap(parseResourceFiles(resources, id));
  if (!file) return null;
  const buf = await readEntry(tools, apk, file.path);
  if (!buf) return null;
  const kind = sniffImage(buf);
  if (!kind) return null;
  const size = pngSize(buf);
  return { mime: MIME[kind], base64: buf.toString("base64"), width: size?.width ?? null, height: size?.height ?? null };
}

export async function inspectApk(url: string, tools: Tools, limits: DownloadLimits): Promise<InspectResult> {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), "apk-"));
  const apk = path.join(dir, "app.apk");
  try {
    const dl = await downloadTo(url, apk, limits);

    const head = Buffer.alloc(4);
    const fh = await fs.open(apk, "r");
    await fh.read(head, 0, 4, 0);
    await fh.close();
    if (!head.equals(Buffer.from("PK\u0003\u0004", "latin1"))) {
      throw new WorkerError("not_an_apk", "The link didn't lead to an APK file (it may be a web page).");
    }

    // aapt2 can exit non-zero yet still print the package info we need.
    const badgingOut = await run(tools.aapt2, ["dump", "badging", apk]);
    const badging = parseBadging(badgingOut.stdout);

    const signerOut = await run(tools.apksigner, ["verify", "--print-certs", apk]);
    if (signerOut.code !== 0) {
      throw new WorkerError("signature_invalid", "The APK's signature doesn't verify; the file may be damaged or tampered with.");
    }
    const signature = parseSignature(signerOut.stdout);

    const manifest = await run(tools.aapt2, ["dump", "xmltree", "--file", "AndroidManifest.xml", apk]);
    const refs = parseManifestRefs(manifest.stdout);
    let icon: InspectResult["icon"] = null;
    let banner: ImageOut | null = null;
    if (refs.iconId || refs.bannerId) {
      const resources = (await run(tools.aapt2, ["dump", "resources", apk], 120_000, 256 * 1024 * 1024)).stdout;
      const iconImg = await extractImage(tools, apk, resources, refs.iconId);
      if (iconImg) icon = { ...iconImg, phash: iconHash(Buffer.from(iconImg.base64, "base64")) };
      banner = await extractImage(tools, apk, resources, refs.bannerId);
    }

    return {
      file_sha256: dl.sha256,
      file_size: dl.size,
      final_url: dl.finalUrl,
      package_name: badging.packageName,
      version_code: badging.versionCode,
      version_name: badging.versionName,
      min_sdk: badging.minSdk,
      target_sdk: badging.targetSdk,
      label: badging.label,
      permissions: badging.permissions,
      cert_sha256: signature.certSha256,
      leanback: badging.leanback || hasTvLauncherEntry(manifest.stdout),
      icon,
      banner,
    };
  } finally {
    await fs.rm(dir, { recursive: true, force: true });
  }
}
