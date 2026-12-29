// What a Windows, macOS or Linux download really is, from its own bytes: the
// system, file type, processor, and whether it carries a signature. Nothing is
// run or installed, and nothing in the file is trusted: a name is only a hint.
//
// A signature is reported as present, never as valid: anyone can attach one
// with any name in it. Until it is verified it must not be shown as a signer.

import { execFile, spawn } from "node:child_process";
import fs from "node:fs/promises";
import { createReadStream } from "node:fs";
import os from "node:os";
import path from "node:path";
import zlib from "node:zlib";
import { downloadTo, type DownloadLimits } from "./download.ts";
import { WorkerError } from "./errors.ts";

export type Platform = "windows" | "macos" | "linux";
export type Arch = "universal" | "x64" | "arm64" | "x86";

export interface FileFacts {
  platform: Platform;
  format: string; // exe, msi, msix, msixbundle, dmg, pkg, zip, appimage, deb, rpm, flatpak, bin, tar.gz, tar.zst
  /** Null when neither the file nor its name says; the poster has to choose. */
  arch: Arch | null;
  arch_from: "file" | "name" | null;
  /** Null: this file type isn't checked for one yet. */
  signature: "none" | "unverified" | null;
}

export interface FileResult extends FileFacts {
  file_sha256: string;
  file_size: number;
  final_url: string;
  file_name: string | null;
}

const HEAD = 64 * 1024;
const ENTRY_HEAD = 8 * 1024;
const MAX_ENTRIES = 50_000;
const MAX_UNPACKED = 1024 * 1024 * 1024; // how far into a compressed archive we look
const MAX_CANDIDATES = 12;

const unsupported = (message: string) => new WorkerError("unsupported_file", message);

// ---- Names -----------------------------------------------------------------

/** The file's name from the link the poster gave, or null if the link has none. */
export function fileName(rawUrl: string): string | null {
  try {
    const last = decodeURIComponent(new URL(rawUrl).pathname.split("/").pop() ?? "");
    return /^[^\u0000-\u001f/\\]{1,200}$/.test(last) && /\.[a-z0-9]{1,12}$/i.test(last) ? last : null;
  } catch {
    return null;
  }
}

export function archFromName(name: string | null): Arch | null {
  const n = (name ?? "").toLowerCase();
  if (/universal/.test(n)) return "universal";
  const arm = /(^|[^a-z0-9])(arm64|aarch64|apple[-_. ]?silicon)([^a-z0-9]|$)/.test(n);
  const x64 = /(^|[^a-z0-9])(x86[-_]64|amd64|x64|win64|linux64)([^a-z0-9]|$)/.test(n);
  if (arm && x64) return "universal";
  if (arm) return "arm64";
  if (x64) return "x64";
  if (/(^|[^a-z0-9])(i[3-6]86|x86|ia32|win32)([^a-z0-9]|$)/.test(n)) return "x86";
  return null;
}

// What each file ending may turn out to be. A known ending on other contents is refused.
const ENDINGS: [RegExp, string[]][] = [
  [/\.exe$/i, ["exe"]],
  [/\.msi$/i, ["msi"]],
  [/\.(msix|appx)$/i, ["msix"]],
  [/\.(msixbundle|appxbundle)$/i, ["msixbundle"]],
  [/\.dmg$/i, ["dmg"]],
  [/\.pkg$/i, ["pkg"]],
  [/\.appimage$/i, ["appimage"]],
  [/\.deb$/i, ["deb"]],
  [/\.rpm$/i, ["rpm"]],
  [/\.flatpak$/i, ["flatpak"]],
  [/\.zip$/i, ["zip"]],
  [/\.(tar\.gz|tgz)$/i, ["tar.gz"]],
  [/\.(tar\.zst|tzst)$/i, ["tar.zst"]],
];

export function nameMatches(name: string | null, format: string): boolean {
  const known = ENDINGS.find(([re]) => re.test(name ?? ""));
  if (known) return known[1].includes(format);
  // Pictures, documents and the like never contain a program.
  return !/\.(png|jpe?g|gif|webp|svg|ico|pdf|docx?|xlsx?|pptx?|txt|md|html?|json|mp[34]|mov|mkv|avi|wav|ttf|woff2?)$/i.test(name ?? "");
}

// ---- Programs ----------------------------------------------------------------

interface Binary { platform: Platform; format: "exe" | "macho" | "bin" | "appimage"; arch: Arch | null; signature: FileFacts["signature"] }

/** A Windows, Linux or macOS program, from its first bytes; null if it isn't one. */
export function readBinary(b: Buffer): Binary | null {
  return readPe(b) ?? readElf(b) ?? readMachO(b);
}

function readPe(b: Buffer): Binary | null {
  if (b.length < 64 || b.toString("latin1", 0, 2) !== "MZ") return null;
  const pe = b.readUInt32LE(0x3c);
  if (pe > b.length - 26 || b.toString("latin1", pe, pe + 4) !== "PE\0\0") return null;
  const flags = b.readUInt16LE(pe + 22);
  if (!(flags & 0x0002) || flags & 0x2000) return null; // not runnable, or a DLL
  const machine = b.readUInt16LE(pe + 4);
  const arch = ({ 0x8664: "x64", 0xaa64: "arm64", 0x14c: "x86" } as Record<number, Arch>)[machine] ?? null;
  // The certificate table is entry 4 of the data directory; its offset depends on PE32 or PE32+.
  const magic = b.readUInt16LE(pe + 24);
  const optional = b.readUInt16LE(pe + 20);
  const dir = magic === 0x20b ? 112 : magic === 0x10b ? 96 : 0;
  if (!dir) return null;
  const cert = pe + 24 + dir + 4 * 8;
  let signature: Binary["signature"] = "none";
  if (optional >= dir + 5 * 8 && cert + 8 <= b.length) {
    const count = b.readUInt32LE(pe + 24 + dir - 4);
    if (count > 4 && b.readUInt32LE(cert) > 0 && b.readUInt32LE(cert + 4) > 0) signature = "unverified";
  }
  return { platform: "windows", format: "exe", arch, signature };
}

function readElf(b: Buffer): Binary | null {
  if (b.length < 20 || b.readUInt32BE(0) !== 0x7f454c46) return null;
  if (b[5] !== 1) return null; // big-endian: no system we list
  const type = b.readUInt16LE(16);
  if (type !== 2 && type !== 3) return null; // neither a program nor position-independent
  const os = b[7];
  if (os === 9 || os === 12) return null; // FreeBSD, OpenBSD
  const arch = ({ 62: "x64", 183: "arm64", 3: "x86" } as Record<number, Arch>)[b.readUInt16LE(18)] ?? null;
  const appimage = b[8] === 0x41 && b[9] === 0x49 && (b[10] === 1 || b[10] === 2);
  return { platform: "linux", format: appimage ? "appimage" : "bin", arch, signature: null };
}

function readMachO(b: Buffer): Binary | null {
  if (b.length < 32) return null;
  const cpu = (n: number): Arch | null => (n === 0x01000007 ? "x64" : n === 0x0100000c ? "arm64" : n === 7 ? "x86" : null);
  const magic = b.readUInt32BE(0);
  if (magic === 0xcffaedfe || magic === 0xcefaedfe) {
    if (b.readUInt32LE(12) !== 2) return null; // not a program (a library, for example)
    return { platform: "macos", format: "macho", arch: cpu(b.readUInt32LE(4)), signature: null };
  }
  if (magic === 0xcafebabe) { // also a Java class, whose next number is its version (45 or more)
    const n = b.readUInt32BE(4);
    if (n < 1 || n > 8 || b.length < 8 + n * 20) return null;
    const all = Array.from({ length: n }, (_, i) => cpu(b.readUInt32BE(8 + i * 20)));
    const arch = all.includes("x64") && all.includes("arm64") ? "universal" : all.find((a) => a) ?? null;
    return { platform: "macos", format: "macho", arch, signature: null };
  }
  return null;
}

// ---- Archives ------------------------------------------------------------------

const junk = (p: string) => /(^|\/)(__MACOSX|\.git)(\/|$)/.test(p);
const depth = (p: string) => p.split("/").length;

/** The files in an archive worth opening, most likely program first. */
export function candidates(names: string[]): string[] {
  return names
    .filter((n) => !n.endsWith("/") && !junk(n))
    .filter((n) => /\.app\/Contents\/MacOS\/[^/]+$/.test(n) || /\.(exe|appimage)$/i.test(n) || !/\.[a-z0-9]{1,8}$/i.test(path.posix.basename(n)))
    .filter((n) => !/(^|\/)(licen[cs]e|readme|copying|changelog|notice|authors|makefile|dockerfile)$/i.test(n))
    .sort((a, b) => depth(a) - depth(b) || a.length - b.length || (a < b ? -1 : 1))
    .slice(0, MAX_CANDIDATES);
}

function combine(found: Binary[], format: string): Omit<FileFacts, "arch_from"> {
  const systems = [...new Set(found.map((f) => f.platform))];
  if (!systems.length) throw unsupported("The archive has no Windows, macOS or Linux program in it.");
  if (systems.length > 1) throw new WorkerError("several_systems", `The archive has programs for ${systems.join(" and ")}; post one file per system.`);
  const archs = [...new Set(found.map((f) => f.arch).filter((a) => a !== null))];
  const arch = archs.length === 1 ? archs[0] : archs.includes("x64") && archs.includes("arm64") ? "universal" : null;
  // Signatures inside an archive are the programs' own; not looked at yet.
  return { platform: systems[0], format, arch, signature: null };
}

function zipNames(unzip: string, file: string): Promise<string[]> {
  return new Promise((resolve, reject) => {
    execFile(unzip, ["-Z1", file], { timeout: 30_000, maxBuffer: 16 * 1024 * 1024, encoding: "utf8" }, (err, stdout) => {
      if (err && (err as NodeJS.ErrnoException).code === "ENOENT") return reject(new WorkerError("internal", `${unzip} is not installed`, 500));
      // unzip answers 1 for a warning, with a complete list.
      if (err && (err as { code?: unknown }).code !== 1) return reject(unsupported("The zip file can't be read."));
      const names = stdout.split("\n").filter(Boolean);
      if (names.length > MAX_ENTRIES) return reject(unsupported("The zip file has too many files in it."));
      resolve(names);
    });
  });
}

/** The first bytes of one file in a zip. Stops there, so a zip bomb never unpacks. */
function zipHead(unzip: string, file: string, entry: string): Promise<Buffer> {
  // unzip reads these as patterns, and a leading "-" as an option.
  if (/[*?[\]\\]/.test(entry) || entry.startsWith("-")) return Promise.resolve(Buffer.alloc(0));
  return new Promise((resolve) => {
    const child = spawn(unzip, ["-p", "-P", "", file, entry], { stdio: ["ignore", "pipe", "ignore"], timeout: 15_000 });
    const parts: Buffer[] = [];
    let size = 0;
    const done = () => resolve(Buffer.concat(parts).subarray(0, ENTRY_HEAD));
    child.stdout.on("data", (c: Buffer) => {
      parts.push(c);
      size += c.length;
      if (size >= ENTRY_HEAD) child.kill("SIGKILL");
    });
    child.on("error", done);
    child.on("close", done);
  });
}

async function readZip(unzip: string, file: string): Promise<Omit<FileFacts, "arch_from">> {
  const names = await zipNames(unzip, file);
  const has = (n: string) => names.includes(n);
  if (has("AndroidManifest.xml")) throw new WorkerError("is_android", "This is an Android app; use /inspect.");
  if (has("AppxMetadata/AppxBundleManifest.xml")) return { platform: "windows", format: "msixbundle", arch: null, signature: has("AppxSignature.p7x") ? "unverified" : "none" };
  if (has("AppxManifest.xml")) return { platform: "windows", format: "msix", arch: null, signature: has("AppxSignature.p7x") ? "unverified" : "none" };
  if (names.some((n) => /^Payload\/[^/]+\.app\//.test(n))) throw unsupported("iPhone and iPad apps are listed with an App Store or TestFlight link.");
  if (has("META-INF/MANIFEST.MF")) throw unsupported("Java files aren't supported yet.");
  const found: Binary[] = [];
  for (const n of candidates(names)) {
    const b = readBinary(await zipHead(unzip, file, n));
    if (b) found.push(b);
  }
  return combine(found, "zip");
}

/** Reads a .tar.gz or .tar.zst as a stream: names and first bytes only, nothing is written. */
export async function readTar(file: string, format: "tar.gz" | "tar.zst"): Promise<Omit<FileFacts, "arch_from">> {
  const source = createReadStream(file);
  const unpack = format === "tar.gz" ? zlib.createGunzip() : zlib.createZstdDecompress();
  source.on("error", (e) => unpack.destroy(e));
  const found = new Map<string, Binary>();
  let buf: Buffer = Buffer.alloc(0), skip = 0, total = 0, entries = 0, first = true, ended = false;
  try {
    outer: for await (const chunk of source.pipe(unpack)) {
      total += (chunk as Buffer).length;
      if (total > MAX_UNPACKED) throw unsupported("The archive is too large when unpacked.");
      let c = chunk as Buffer;
      if (skip) {
        const n = Math.min(skip, c.length);
        skip -= n;
        c = c.subarray(n);
        if (!c.length) continue;
      }
      buf = buf.length ? Buffer.concat([buf, c]) : c;
      while (buf.length >= 512) {
        if (buf[0] === 0) { ended = true; break outer; }
        if (first && buf.toString("latin1", 257, 262) !== "ustar") throw unsupported("The compressed file isn't an archive of files.");
        const size = tarSize(buf);
        const head = Math.min(size, ENTRY_HEAD);
        if (buf.length < 512 + head) break;
        first = false;
        if (++entries > MAX_ENTRIES) throw unsupported("The archive has too many files in it.");
        const text = (from: number, to: number) => buf.toString("utf8", from, to).replace(/\0[\s\S]*$/, "");
        const prefix = text(345, 500);
        const name = (prefix ? `${prefix}/` : "") + text(0, 100);
        const type = buf[156];
        if ((type === 0x30 || type === 0) && !junk(name) && !/\.(so|dylib|dll|o|node)(\.|$)/i.test(name)) {
          const b = readBinary(buf.subarray(512, 512 + head));
          if (b && found.size < 1000) found.set(name, b);
        }
        const whole = 512 + Math.ceil(size / 512) * 512;
        if (buf.length >= whole) buf = buf.subarray(whole);
        else { skip = whole - buf.length; buf = Buffer.alloc(0); }
      }
    }
  } catch (e) {
    throw e instanceof WorkerError ? e : unsupported("The archive is damaged.");
  } finally {
    source.destroy();
    unpack.destroy();
  }
  if (first || (!ended && (buf.length || skip))) throw unsupported("The archive is damaged or empty.");
  // The shallowest programs decide; helpers for other processors often sit deeper.
  const level = Math.min(...[...found.keys()].map(depth));
  return combine([...found].filter(([n]) => depth(n) === level).map(([, b]) => b), format);
}

function tarSize(b: Buffer): number {
  const raw = b.toString("latin1", 124, 136).replace(/\0[\s\S]*$/, "").trim();
  const size = /^[0-7]+$/.test(raw) ? parseInt(raw, 8) : raw === "" ? 0 : NaN;
  if (!Number.isSafeInteger(size)) throw unsupported("The archive is damaged.");
  return size;
}

// ---- One file --------------------------------------------------------------------

async function readAt(fh: fs.FileHandle, position: number, length: number): Promise<Buffer> {
  const b = Buffer.alloc(length);
  const { bytesRead } = await fh.read(b, 0, length, position);
  return b.subarray(0, bytesRead);
}

// Word documents use the same container as .msi files; the root entry's class tells them apart.
const MSI_CLASS = Buffer.from("84100c0000000000c000000000000046", "hex");
async function isMsi(fh: fs.FileHandle, head: Buffer): Promise<boolean> {
  const shift = head.readUInt16LE(30);
  if (shift !== 9 && shift !== 12) return false;
  const root = await readAt(fh, (head.readUInt32LE(48) + 1) * 2 ** shift, 128);
  return root.length === 128 && root.subarray(80, 96).equals(MSI_CLASS);
}

export async function identify(file: string, name: string | null, unzip = "unzip"): Promise<FileFacts> {
  const fh = await fs.open(file, "r");
  let facts: Omit<FileFacts, "arch_from"> | null = null;
  try {
    const { size } = await fh.stat();
    const head = await readAt(fh, 0, HEAD);
    const at = (s: string, i = 0) => head.length >= i + s.length && head.toString("latin1", i, i + s.length) === s;
    const plain = (platform: Platform, format: string, signature: FileFacts["signature"] = null) => ({ platform, format, arch: null, signature });
    const bin = readBinary(head);
    if (bin) facts = { platform: bin.platform, format: bin.format === "macho" ? "bin" : bin.format, arch: bin.arch, signature: bin.signature };
    else if (at("\xd0\xcf\x11\xe0\xa1\xb1\x1a\xe1") && head.length >= 512 && await isMsi(fh, head)) facts = plain("windows", "msi");
    else if (at("!<arch>\ndebian-binary")) facts = plain("linux", "deb");
    else if (at("\xed\xab\xee\xdb")) facts = plain("linux", "rpm");
    else if (at("flatpak\0")) facts = plain("linux", "flatpak");
    else if (at("xar!")) facts = plain("macos", "pkg");
    else if (at("PK\x03\x04")) facts = await readZip(unzip, file);
    else if (at("\x1f\x8b")) facts = await readTar(file, "tar.gz");
    else if (at("\x28\xb5\x2f\xfd")) facts = await readTar(file, "tar.zst");
    else if (size > 512 && (await readAt(fh, size - 512, 4)).toString("latin1") === "koly") facts = plain("macos", "dmg");
    else if (/^\s*(<!doctype html|<html|<\?xml|<head|<body)/i.test(head.toString("latin1", 0, 512))) {
      throw new WorkerError("not_a_file", "The link leads to a web page, not a file.");
    }
  } finally {
    await fh.close();
  }
  if (!facts) throw unsupported("This isn't a Windows, macOS or Linux app file FreeSail knows.");
  if (!nameMatches(name, facts.format)) throw new WorkerError("type_mismatch", `The file is named like something else, but it is ${facts.format}.`);

  // Many Windows installers are 32-bit programs that install a 64-bit app, so there the name says more.
  const named = archFromName(name);
  const fromName = named !== null && (facts.arch === null || (facts.format === "exe" && facts.arch === "x86"));
  const arch = fromName ? named : facts.arch;
  return { ...facts, arch, arch_from: arch === null ? null : fromName && named !== facts.arch ? "name" : "file" };
}

export async function inspectFile(url: string, tools: { unzip: string }, limits: DownloadLimits, download: typeof downloadTo = downloadTo): Promise<FileResult> {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), "file-"));
  const file = path.join(dir, "download");
  try {
    const dl = await download(url, file, limits);
    const name = fileName(url) ?? fileName(dl.finalUrl);
    const facts = await identify(file, name, tools.unzip);
    return { file_sha256: dl.sha256, file_size: dl.size, final_url: dl.finalUrl, file_name: name, ...facts };
  } finally {
    await fs.rm(dir, { recursive: true, force: true });
  }
}
