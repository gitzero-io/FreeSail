// The builds of one version for different processors (decision 0039): which files of a GitHub
// release are the same app as the listed one, built for another processor.

import type { Asset } from "./github.ts";

export type Abi = "arm64-v8a" | "armeabi-v7a" | "x86_64" | "x86" | "universal";

// In this order: "arm64" before "arm", "x86_64" before "x86".
const NAMES: [Abi, RegExp][] = [
  ["universal", /universal|(?<![a-z])(?:all|any)[-_.]?abis?(?![a-z])/gi],
  ["arm64-v8a", /arm64[-_.]?v8a?|aarch64|arm64/gi],
  ["armeabi-v7a", /armeabi[-_.]?v7a|arm(?:32)?[-_.]?v7a?|armeabi|(?<![a-z0-9])(?:arm32|arm|v7a)(?![a-z0-9])/gi],
  ["x86_64", /x86[-_.]64|x64/gi],
  ["x86", /x86|i686/gi],
];

/** The processor a file name speaks of, and the name without it: the same for every build of one app. */
export function splitAbi(name: string): { abi: Abi | null; rest: string } {
  let abi: Abi | null = null;
  let rest = name;
  for (const [key, pattern] of NAMES) {
    const without = rest.replace(pattern, " ");
    if (without !== rest) abi ??= key;
    rest = without;
  }
  return { abi, rest: rest.toLowerCase().replace(/[\s_.-]+/g, "-") };
}

/** The other builds beside [listed]. Two files for the same processor can't be told apart, so neither counts. */
export function otherBuilds(assets: Asset[], listed: string): { abi: Abi; url: string }[] {
  const own = splitAbi(listed);
  const found = new Map<Abi, string[]>();
  for (const a of assets) {
    if (a.name === listed || !/\.apk$/i.test(a.name)) continue;
    const { abi, rest } = splitAbi(a.name);
    if (rest !== own.rest) continue;
    const key = abi ?? "universal"; // no processor in the name, beside files that have one
    if (key !== own.abi) found.set(key, [...found.get(key) ?? [], a.browser_download_url]);
  }
  return [...found].filter(([, urls]) => urls.length === 1).map(([abi, [url]]) => ({ abi, url }));
}

/** Owner/repository, tag and file name of a GitHub release link; null for any other link. */
export function releaseLink(url: string): { repo: string; tag: string; file: string } | null {
  const m = url.match(/^https:\/\/github\.com\/([\w.-]+\/[\w.-]+)\/releases\/download\/([^/?#]+)\/([^/?#]+)$/);
  try {
    return m && { repo: m[1], tag: decodeURIComponent(m[2]), file: decodeURIComponent(m[3]) };
  } catch {
    return null;
  }
}

/** Looks at the release a listed file is in. Throws when GitHub can't answer now; a release that is gone has no builds. */
export async function lookForBuilds(apkUrl: string, token?: string, f: typeof fetch = fetch): Promise<{ abi: Abi; url: string }[]> {
  const link = releaseLink(apkUrl);
  if (!link) return [];
  const res = await f(`https://api.github.com/repos/${link.repo}/releases/tags/${encodeURIComponent(link.tag)}`, {
    headers: { accept: "application/vnd.github+json", "user-agent": "FreeSail-builds", ...(token ? { authorization: `Bearer ${token}` } : {}) },
    signal: AbortSignal.timeout(10_000),
  });
  if (res.status === 404) {
    await res.body?.cancel();
    return [];
  }
  if (!res.ok) {
    await res.body?.cancel();
    throw new Error(`github_http_${res.status}`);
  }
  const rel = await res.json() as { assets?: Asset[] };
  const prefix = `https://github.com/${link.repo}/releases/download/`.toLowerCase();
  return otherBuilds(rel.assets ?? [], link.file).filter((b) => b.url.toLowerCase().startsWith(prefix));
}
