import assert from "node:assert/strict";
import crypto from "node:crypto";
import fs from "node:fs/promises";
import http from "node:http";
import type { AddressInfo } from "node:net";
import os from "node:os";
import path from "node:path";
import { after, before, test } from "node:test";
import zlib from "node:zlib";
import { createApp } from "../src/app.ts";
import { archFromName, candidates, fileName, identify, inspectFile, nameMatches } from "../src/desktop.ts";
import { DEFAULT_LIMITS } from "../src/download.ts";
import { sendToVirusTotal } from "../src/scan.ts";
import { VirusTotal } from "../src/virustotal.ts";

let dir = "";
before(async () => { dir = await fs.mkdtemp(path.join(os.tmpdir(), "desktop-test-")); });
after(async () => { await fs.rm(dir, { recursive: true, force: true }); });

async function look(bytes: Buffer, name: string | null = null) {
  const p = path.join(dir, crypto.randomUUID());
  await fs.writeFile(p, bytes);
  return await identify(p, name);
}
const refused = (bytes: Buffer, code: string, name: string | null = null) =>
  assert.rejects(look(bytes, name), (e: { code?: string }) => { assert.equal(e.code, code); return true; });

// ---- Samples, just enough of each format -------------------------------------
function pe(machine: number, o: { signed?: boolean; dll?: boolean; plus?: boolean } = {}) {
  const b = Buffer.alloc(1024);
  b.write("MZ", 0); b.writeUInt32LE(0x80, 0x3c); b.write("PE\0\0", 0x80, "latin1");
  b.writeUInt16LE(machine, 0x84); b.writeUInt16LE(o.plus === false ? 224 : 240, 0x94);
  b.writeUInt16LE(0x0002 | (o.dll ? 0x2000 : 0), 0x96);
  b.writeUInt16LE(o.plus === false ? 0x10b : 0x20b, 0x98);
  const dirs = 0x98 + (o.plus === false ? 96 : 112);
  b.writeUInt32LE(16, dirs - 4);
  if (o.signed) { b.writeUInt32LE(900, dirs + 32); b.writeUInt32LE(100, dirs + 36); }
  return b;
}
function elf(machine: number, o: { type?: number; appimage?: boolean; os?: number } = {}) {
  const b = Buffer.alloc(256);
  b.writeUInt32BE(0x7f454c46, 0); b[4] = 2; b[5] = 1; b[7] = o.os ?? 0;
  if (o.appimage) { b[8] = 0x41; b[9] = 0x49; b[10] = 2; }
  b.writeUInt16LE(o.type ?? 3, 16); b.writeUInt16LE(machine, 18);
  return b;
}
function mach(cpu: number, type = 2) {
  const b = Buffer.alloc(256);
  b.writeUInt32BE(0xcffaedfe, 0); b.writeUInt32LE(cpu, 4); b.writeUInt32LE(type, 12);
  return b;
}
const X64 = 0x01000007, ARM = 0x0100000c;
function fat(...cpus: number[]) {
  const b = Buffer.alloc(256);
  b.writeUInt32BE(0xcafebabe, 0); b.writeUInt32BE(cpus.length, 4);
  cpus.forEach((c, i) => b.writeUInt32BE(c, 8 + i * 20));
  return b;
}
type Entries = [string, Buffer][];
function zip(entries: Entries) {
  const parts: Buffer[] = [], central: Buffer[] = [];
  let at = 0;
  for (const [name, data] of entries) {
    const n = Buffer.from(name), body = zlib.deflateRawSync(data), crc = zlib.crc32(data);
    const l = Buffer.alloc(30);
    l.write("PK\x03\x04", 0, "latin1"); l.writeUInt16LE(20, 4); l.writeUInt16LE(8, 8); l.writeUInt32LE(crc, 14);
    l.writeUInt32LE(body.length, 18); l.writeUInt32LE(data.length, 22); l.writeUInt16LE(n.length, 26);
    const c = Buffer.alloc(46);
    c.write("PK\x01\x02", 0, "latin1"); c.writeUInt16LE(20, 4); c.writeUInt16LE(20, 6); c.writeUInt16LE(8, 10); c.writeUInt32LE(crc, 16);
    c.writeUInt32LE(body.length, 20); c.writeUInt32LE(data.length, 24); c.writeUInt16LE(n.length, 28); c.writeUInt32LE(at, 42);
    parts.push(l, n, body); central.push(c, n); at += 30 + n.length + body.length;
  }
  const dirs = Buffer.concat(central), end = Buffer.alloc(22);
  end.write("PK\x05\x06", 0, "latin1"); end.writeUInt16LE(entries.length, 8); end.writeUInt16LE(entries.length, 10);
  end.writeUInt32LE(dirs.length, 12); end.writeUInt32LE(at, 16);
  return Buffer.concat([...parts, dirs, end]);
}
function tar(entries: Entries, finish = true) {
  const parts: Buffer[] = [];
  for (const [name, data] of entries) {
    const h = Buffer.alloc(512);
    h.write(name, 0, 100); h.write(data.length.toString(8).padStart(11, "0"), 124); h.write("0", 156); h.write("ustar\x0000", 257, "latin1");
    parts.push(h, data, Buffer.alloc((512 - (data.length % 512)) % 512));
  }
  return Buffer.concat(finish ? [...parts, Buffer.alloc(1024)] : parts);
}
function msi(cls = "84100c0000000000c000000000000046") {
  const b = Buffer.alloc(4096);
  Buffer.from("d0cf11e0a1b11ae1", "hex").copy(b); b.writeUInt16LE(9, 30); b.writeUInt32LE(2, 48);
  Buffer.from(cls, "hex").copy(b, 3 * 512 + 80);
  return b;
}
const starts = (s: string, n = 1024) => { const b = Buffer.alloc(n); b.write(s, 0, "latin1"); return b; };
function dmg() { const b = Buffer.alloc(4096, 1); b.write("koly", 4096 - 512); return b; }

// ---- What each file is -----------------------------------------------------------
test("Windows programs: processor and signature", async () => {
  assert.deepEqual(await look(pe(0x8664), "App.exe"), { platform: "windows", format: "exe", arch: "x64", arch_from: "file", signature: "none" });
  assert.deepEqual(await look(pe(0xaa64, { signed: true })), { platform: "windows", format: "exe", arch: "arm64", arch_from: "file", signature: "unverified" });
  assert.equal((await look(pe(0x14c, { plus: false, signed: true }))).signature, "unverified");
});

test("a 32-bit installer named for 64-bit is listed as the name says; a 64-bit file is not renamed", async () => {
  assert.deepEqual(await look(pe(0x14c, { plus: false }), "App-Setup-x64.exe"), { platform: "windows", format: "exe", arch: "x64", arch_from: "name", signature: "none" });
  assert.equal((await look(pe(0x14c, { plus: false }), "App-Setup.exe")).arch, "x86");
  assert.deepEqual([(await look(pe(0x8664), "App-arm64.exe"))].map((f) => [f.arch, f.arch_from]), [["x64", "file"]]);
});

test("installers and packages", async () => {
  const kinds: [Buffer, string, string, string, string | null][] = [
    [msi(), "App-x64.msi", "windows", "msi", "x64"],
    [zip([["AppxManifest.xml", Buffer.from("<x/>")], ["AppxSignature.p7x", Buffer.from("x")]]), "App.msix", "windows", "msix", null],
    [zip([["AppxMetadata/AppxBundleManifest.xml", Buffer.from("<x/>")]]), "App.msixbundle", "windows", "msixbundle", null],
    [dmg(), "App-universal.dmg", "macos", "dmg", "universal"],
    [starts("xar!"), "App.pkg", "macos", "pkg", null],
    [elf(62, { appimage: true }), "App.AppImage", "linux", "appimage", "x64"],
    [elf(183), null as never, "linux", "bin", "arm64"],
    [starts("!<arch>\ndebian-binary   "), "app_1.0_amd64.deb", "linux", "deb", "x64"],
    [starts("\xed\xab\xee\xdb"), "app-1.0.aarch64.rpm", "linux", "rpm", "arm64"],
    [starts("flatpak\0"), "App.flatpak", "linux", "flatpak", null],
    [mach(ARM), "tool", "macos", "bin", "arm64"],
    [fat(X64, ARM), "tool", "macos", "bin", "universal"],
  ];
  for (const [bytes, name, platform, format, arch] of kinds) {
    const f = await look(bytes, name);
    assert.deepEqual([f.platform, f.format, f.arch], [platform, format, arch], name);
    assert.match(f.format, /^[a-z0-9.]{2,12}$/); // the database's rule for downloads.format
  }
});

test("a signature is never reported as valid, and unknown is not 'none'", async () => {
  assert.equal((await look(dmg())).signature, null);
  assert.equal((await look(msi())).signature, null);
});

test("zip files: the program inside decides", async () => {
  const mac = await look(zip([["My App.app/Contents/Info.plist", Buffer.from("x")], ["My App.app/Contents/MacOS/My App", fat(X64, ARM)], ["__MACOSX/My App.app/._x", Buffer.from("x")]]), "MyApp.zip");
  assert.deepEqual([mac.platform, mac.format, mac.arch, mac.arch_from], ["macos", "zip", "universal", "file"]);
  const win = await look(zip([["README.md", Buffer.from("hi")], ["app/app.exe", pe(0x8664)], ["app/lib.dll", pe(0x8664, { dll: true })]]));
  assert.deepEqual([win.platform, win.arch], ["windows", "x64"]);
  assert.equal((await look(zip([["tool-1.0/tool", elf(62)]]))).platform, "linux");
  await refused(zip([["a.exe", pe(0x8664)], ["b", elf(62)]]), "several_systems");
  await refused(zip([["src/main.py", Buffer.from("print()")]]), "unsupported_file");
  await refused(zip([["app.exe", Buffer.from("not a program")]]), "unsupported_file");
  await refused(zip([["AndroidManifest.xml", Buffer.from("x")]]), "is_android");
  await refused(zip([["Payload/App.app/Info.plist", Buffer.from("x")]]), "unsupported_file");
  await refused(zip([["META-INF/MANIFEST.MF", Buffer.from("x")]]), "unsupported_file");
  await refused(Buffer.concat([Buffer.from("PK\x03\x04", "latin1"), Buffer.alloc(300)]), "unsupported_file");
});

test("a zip bomb is only opened as far as its first bytes", async () => {
  const big = Buffer.concat([pe(0x8664), Buffer.alloc(200 * 1024 * 1024)]);
  const started = Date.now();
  assert.equal((await look(zip([["app.exe", big]]))).platform, "windows");
  assert.ok(Date.now() - started < 10_000);
});

test("tar archives", async () => {
  const files: Entries = [["tool-1.0/README", Buffer.from("hi")], ["tool-1.0/data.bin", Buffer.alloc(300_000, 7)], ["tool-1.0/tool", elf(62)]];
  const gz = await look(zlib.gzipSync(tar(files)), "tool-linux.tar.gz");
  assert.deepEqual([gz.platform, gz.format, gz.arch], ["linux", "tar.gz", "x64"]);
  assert.equal((await look(zlib.zstdCompressSync(tar(files)), "tool.tar.zst")).format, "tar.zst");
  assert.equal((await look(zlib.gzipSync(tar(files, false)))).platform, "linux"); // no end marker
  assert.equal((await look(zlib.gzipSync(tar([["App.app/Contents/MacOS/App", mach(ARM)]])))).platform, "macos");
  await refused(zlib.gzipSync(Buffer.from("just text")), "unsupported_file");
  await refused(zlib.gzipSync(starts("just text", 2000)), "unsupported_file");
  await refused(zlib.gzipSync(tar([["src/a.py", Buffer.from("x")]])), "unsupported_file");
  await refused(zlib.gzipSync(tar(files)).subarray(0, 200), "unsupported_file"); // cut off
});

test("an archive that unpacks to far too much is refused", async () => {
  const head = Buffer.alloc(512);
  head.write("x", 0); head.write((2 ** 32).toString(8), 124); head.write("0", 156); head.write("ustar\x0000", 257, "latin1");
  const zeros = zlib.gzipSync(Buffer.alloc(64 * 1024 * 1024)); // gzip files may be joined end to end
  await refused(Buffer.concat([zlib.gzipSync(head), ...Array(17).fill(zeros)]), "unsupported_file");
});

test("not an app: web pages, documents, libraries, other systems", async () => {
  await refused(Buffer.from("\n<!DOCTYPE html><html></html>"), "not_a_file");
  await refused(Buffer.from("hello"), "unsupported_file");
  await refused(Buffer.alloc(0), "unsupported_file");
  await refused(msi("0609020000000000c000000000000046"), "unsupported_file"); // a Word document
  await refused(pe(0x8664, { dll: true }), "unsupported_file");
  await refused(elf(62, { type: 1 }), "unsupported_file");
  await refused(elf(62, { os: 9 }), "unsupported_file"); // FreeBSD
  await refused(mach(ARM, 6), "unsupported_file"); // a library
  const java = Buffer.alloc(200); java.writeUInt32BE(0xcafebabe, 0); java.writeUInt32BE(61, 4);
  await refused(java, "unsupported_file");
});

test("a file that pretends to be something else is refused", async () => {
  await refused(pe(0x8664), "type_mismatch", "App.dmg");
  await refused(pe(0x8664), "type_mismatch", "holiday.jpg");
  await refused(elf(62), "type_mismatch", "App.exe");
  assert.ok(nameMatches("App", "exe") && nameMatches(null, "dmg") && nameMatches("App-1.2", "bin"));
});

test("damaged headers never crash the reader", async () => {
  const samples = [pe(0x8664, { signed: true }), elf(62), fat(X64, ARM), msi(), dmg(), zip([["a.exe", pe(0x8664)]]), zlib.gzipSync(tar([["a", elf(62)]]))];
  for (const s of samples) {
    for (let i = 0; i < 40; i++) {
      const b = Buffer.from(s.subarray(0, i % 2 ? s.length : Math.ceil((s.length * i) / 40)));
      if (b.length) b[(i * 37) % Math.min(b.length, 256)] ^= 0xff;
      try { await look(b); } catch (e) { assert.ok((e as { code?: string }).code, String(e)); assert.notEqual((e as { code: string }).code.slice(0, 4), "ERR_", String(e)); }
    }
  }
});

test("processor from a file name", () => {
  const cases: [string, string | null][] = [
    ["App-1.0-win32-x64.zip", "x64"], ["App_x86_64.AppImage", "x64"], ["App-x86.exe", "x86"], ["App-win32.exe", "x86"], ["app_i386.deb", "x86"],
    ["App-darwin-arm64.dmg", "arm64"], ["App-Apple-Silicon.dmg", "arm64"], ["App-universal2.dmg", "universal"], ["App-x64-arm64.dmg", "universal"],
    ["Charm.exe", null], ["App.exe", null], ["max64.exe", null],
  ];
  for (const [n, a] of cases) assert.equal(archFromName(n), a, n);
  assert.equal(archFromName(null), null);
});

test("file names from links", () => {
  assert.equal(fileName("https://x.example/a/My%20App.dmg?x=1"), "My App.dmg");
  for (const u of ["https://x.example/", "https://x.example/download", "https://x.example/a%2Fb.exe", "https://x.example/%00.exe", "https://x.example/%zz.exe", "nope"]) assert.equal(fileName(u), null, u);
});

test("programs nearest the top of an archive are looked at first, and only a few", () => {
  assert.deepEqual(candidates(["a/b/c.exe", "z.exe", "LICENSE", "x.txt", "d/", "__MACOSX/q.exe"]), ["z.exe", "a/b/c.exe"]);
  assert.equal(candidates(Array.from({ length: 100 }, (_, i) => `f${i}.exe`)).length, 12);
});

// ---- The route ---------------------------------------------------------------------
test("POST /inspect/file needs the secret, answers the facts, and leaves nothing behind", async () => {
  const secret = "s".repeat(40), temp = async () => (await fs.readdir(os.tmpdir())).filter((n) => n.startsWith("file-")).length;
  const before = await temp();
  const bytes = pe(0x8664);
  const download = async (url: string, dest: string) => { await fs.writeFile(dest, url.includes("page") ? "<html>" : bytes); return { sha256: "a".repeat(64), size: bytes.length, finalUrl: url }; };
  const server = http.createServer(createApp({
    secret, maxConcurrent: 1, limits: DEFAULT_LIMITS, tools: { aapt2: "-", apksigner: "-", unzip: "unzip" }, vt: new VirusTotal({ apiKey: "" }), log: () => {},
    inspectFile: (u, t, l) => inspectFile(u, t, l, download),
  }));
  await new Promise<void>((r) => server.listen(0, "127.0.0.1", r));
  const post = async (url: string, auth = `Bearer ${secret}`) => {
    const r = await fetch(`http://127.0.0.1:${(server.address() as AddressInfo).port}/inspect/file`, { method: "POST", headers: { authorization: auth }, body: JSON.stringify({ url }) });
    return [r.status, await r.json()];
  };
  try {
    assert.equal((await post("https://x.example/App.exe", "Bearer no"))[0], 401);
    assert.deepEqual(await post("https://x.example/App.exe"), [200, {
      file_sha256: "a".repeat(64), file_size: 1024, final_url: "https://x.example/App.exe", file_name: "App.exe",
      platform: "windows", format: "exe", arch: "x64", arch_from: "file", signature: "none",
    }]);
    const [status, body] = await post("https://x.example/page");
    assert.deepEqual([status, body.error], [422, "not_a_file"]);
    assert.equal(await temp(), before);
  } finally {
    server.close();
  }
});

test("a file is sent for scanning under its own type", async () => {
  for (const [format, name] of [["exe", "app.exe"], ["tar.gz", "app.tar.gz"], [undefined, "app.apk"]] as const) {
    let sent = "";
    const vt = { uploadUrl: async () => new URL("https://www.virustotal.com/up"), submit: async (_: URL, f: FormData) => { sent = (f.get("file") as File).name; } };
    const download = async (_: string, dest: string) => { await fs.writeFile(dest, "x"); return { sha256: "b".repeat(64), size: 1, finalUrl: "" }; };
    await sendToVirusTotal({ url: "https://x.example/a", sha256: "b".repeat(64), format }, DEFAULT_LIMITS, vt as unknown as VirusTotal, download);
    assert.equal(sent, name);
  }
});

test("POST /scan refuses a file type that isn't one", async () => {
  const secret = "s".repeat(40), jobs: unknown[] = [];
  const server = http.createServer(createApp({
    secret, maxConcurrent: 9, limits: DEFAULT_LIMITS, tools: { aapt2: "-", apksigner: "-", unzip: "-" }, vt: new VirusTotal({ apiKey: "k" }), log: () => {},
    scan: async (job) => { jobs.push(job); },
  }));
  await new Promise<void>((r) => server.listen(0, "127.0.0.1", r));
  const post = async (format?: unknown) => (await fetch(`http://127.0.0.1:${(server.address() as AddressInfo).port}/scan`, {
    method: "POST", headers: { authorization: `Bearer ${secret}` }, body: JSON.stringify({ url: "https://x.example/a", sha256: "a".repeat(64), format }),
  })).status;
  try {
    for (const bad of ["../x", "exe\n", "", 5, "a.b.c", null]) assert.equal(await post(bad), 400, String(bad));
    assert.deepEqual([await post("tar.gz"), await post()], [202, 202]);
    assert.deepEqual(jobs.map((j) => "format" in (j as object)), [true, false]);
  } finally {
    server.close();
  }
});
