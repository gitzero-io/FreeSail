// Parsers for the text output of Google's aapt2 and apksigner. Kept free of
// I/O so they can be tested against saved real output (test/fixtures).

import { WorkerError } from "./errors.ts";

export interface Badging {
  packageName: string;
  versionCode: number;
  versionName: string | null;
  minSdk: number | null;
  targetSdk: number | null;
  label: string | null;
  permissions: string[];
  leanback: boolean; // has a TV launcher entry on an <activity>; see also hasTvLauncherEntry
}

// `aapt2 dump badging app.apk`
export function parseBadging(text: string): Badging {
  const pkg = text.match(/^package: name='([^']+)' versionCode='(\d+)'(?: versionName='([^']*)')?/m);
  if (!pkg) throw new WorkerError("not_an_apk", "The file isn't a valid Android app (no package information).");
  const versionCode = Number(pkg[2]);
  if (!Number.isSafeInteger(versionCode) || versionCode <= 0) {
    throw new WorkerError("not_an_apk", "The app has an invalid version code.");
  }
  const sdk = (key: string) => {
    const m = text.match(new RegExp(`^${key}:'(\\d+)'`, "m"));
    return m ? Number(m[1]) : null;
  };
  const label = text.match(/^application-label:'(.*)'$/m)?.[1] ?? null;
  const permissions = [...text.matchAll(/^uses-permission: name='([^']+)'/gm)].map((m) => m[1]);
  return {
    packageName: pkg[1],
    versionCode,
    versionName: pkg[3] ?? null,
    minSdk: sdk("minSdkVersion") ?? sdk("sdkVersion"),
    targetSdk: sdk("targetSdkVersion"),
    label: label === "" ? null : label,
    permissions: [...new Set(permissions)],
    leanback: /^leanback-launchable-activity:/m.test(text),
  };
}

export interface Signature {
  certSha256: string;
}

// `apksigner verify --print-certs app.apk` (exit code already checked: 0).
// Every signer line looks like "<scheme> Signer: certificate SHA-256 digest: <hex>"
// or "Signer #N certificate SHA-256 digest: <hex>". One distinct certificate
// is required: an app identity on FreeSail is (package, one cert).
export function parseSignature(text: string): Signature {
  const digests = new Set(
    [...text.matchAll(/certificate SHA-256 digest: ([0-9a-f]{64})/g)].map((m) => m[1]),
  );
  if (digests.size === 0) {
    throw new WorkerError("signature_invalid", "The APK isn't signed.");
  }
  if (digests.size > 1) {
    throw new WorkerError(
      "multiple_signers",
      "The APK has more than one signing certificate (or a rotated key). FreeSail doesn't support that yet.",
    );
  }
  return { certSha256: [...digests][0] };
}

// `aapt2 dump xmltree --file AndroidManifest.xml app.apk`: resource ids of
// the <application> icon and the TV banner (application's, or else the first
// activity's).
export function parseManifestRefs(text: string): { iconId: string | null; bannerId: string | null } {
  const lines = text.split("\n");
  const app = lines.findIndex((l) => /^\s*E: application\b/.test(l));
  if (app < 0) return { iconId: null, bannerId: null };
  const appIndent = lines[app].search(/\S/);

  let iconId: string | null = null;
  let bannerId: string | null = null;
  // The application's own attributes come before its first child element.
  for (let i = app + 1; i < lines.length; i++) {
    const l = lines[i];
    if (/^\s*E: /.test(l)) break;
    iconId ??= l.match(/android:icon\(0x01010002\)=@(0x[0-9a-f]{8})/)?.[1] ?? null;
    bannerId ??= l.match(/android:banner\(0x010103f2\)=@(0x[0-9a-f]{8})/)?.[1] ?? null;
  }
  if (!bannerId) {
    for (let i = app + 1; i < lines.length; i++) {
      if (/^\s*E: /.test(lines[i]) && lines[i].search(/\S/) <= appIndent) break;
      const m = lines[i].match(/android:banner\(0x010103f2\)=@(0x[0-9a-f]{8})/);
      if (m) {
        bannerId = m[1];
        break;
      }
    }
  }
  return { iconId, bannerId };
}

// Same xmltree output: does an enabled <activity> or <activity-alias> have an
// intent filter with both MAIN and LEANBACK_LAUNCHER? `dump badging` only
// reports entries on an <activity>, but apps with selectable home screen logos
// put them on aliases. Only a literal enabled=false counts as disabled: a
// resource value (@0x...) depends on the device.
export function hasTvLauncherEntry(text: string): boolean {
  let componentIndent = -1; // -1: not inside an activity or alias
  let enabled = true;
  let inFilter = false;
  let main = false;
  let leanback = false;
  for (const l of text.split("\n")) {
    const element = l.match(/^(\s*)E: (\S+)/);
    if (element) {
      const indent = element[1].length;
      const tag = element[2];
      if (tag === "activity" || tag === "activity-alias") {
        componentIndent = indent;
        enabled = true;
        inFilter = false;
      } else if (indent <= componentIndent) {
        componentIndent = -1;
        inFilter = false;
      } else if (tag === "intent-filter") {
        inFilter = componentIndent >= 0;
        main = false;
        leanback = false;
      } else if (tag !== "action" && tag !== "category" && tag !== "data") {
        inFilter = false;
      }
      continue;
    }
    if (componentIndent < 0) continue;
    if (!inFilter) {
      if (/android:enabled\(0x0101000e\)=false/.test(l)) enabled = false;
      continue;
    }
    const name = l.match(/android:name\(0x01010003\)="([^"]*)"/)?.[1];
    if (name === "android.intent.action.MAIN") main = true;
    if (name === "android.intent.category.LEANBACK_LAUNCHER") leanback = true;
    if (enabled && main && leanback) return true;
  }
  return false;
}

export interface ResourceFile {
  config: string; // "xxxhdpi", "anydpi-v26", "" ...
  path: string;
  type: string; // "PNG", "XML", or "" when aapt2 doesn't say (e.g. WebP)
}

// `aapt2 dump resources app.apk`: the file variants of one resource id.
export function parseResourceFiles(text: string, resourceId: string): ResourceFile[] {
  const lines = text.split("\n");
  const start = lines.findIndex((l) => l.trim().startsWith(`resource ${resourceId} `));
  if (start < 0) return [];
  const files: ResourceFile[] = [];
  for (let i = start + 1; i < lines.length; i++) {
    const l = lines[i].trim();
    if (l.startsWith("resource ") || l.startsWith("type ") || l.startsWith("Package ")) break;
    // aapt2 prints "type=PNG"/"type=XML" for some formats and nothing for
    // others (WebP), so the type is optional; pickBitmap goes by extension.
    const m = l.match(/^\(([^)]*)\) \(file\) (\S+)(?: type=(\S+))?/);
    if (m) files.push({ config: m[1], path: m[2], type: m[3] ?? "" });
  }
  return files;
}

const DENSITY_RANK: Record<string, number> = {
  xxxhdpi: 7, xxhdpi: 6, xhdpi: 5, tvdpi: 4, hdpi: 3, mdpi: 2, ldpi: 1, nodpi: 0,
};

// Best bitmap variant: highest density, ignoring vector/adaptive XML (which
// would need Android's renderer). Paths are checked because they become a
// command-line argument for unzip.
export function pickBitmap(files: ResourceFile[]): ResourceFile | null {
  const rank = (f: ResourceFile) => {
    const density = f.config.split("-").find((p) => p in DENSITY_RANK);
    return density ? DENSITY_RANK[density] : -1;
  };
  const bitmaps = files.filter(
    (f) => f.type !== "XML" && isSafeEntryPath(f.path) && /\.(png|webp|jpe?g)$/i.test(f.path),
  );
  bitmaps.sort((a, b) => rank(b) - rank(a));
  return bitmaps[0] ?? null;
}

export function isSafeEntryPath(p: string): boolean {
  return /^res\/[A-Za-z0-9_\-./]+$/.test(p) && !p.includes("..");
}
