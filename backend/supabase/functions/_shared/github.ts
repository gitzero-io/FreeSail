// Resolve "owner/repo" to the APK on its latest GitHub release.

export interface Asset {
  name: string;
  browser_download_url: string;
  size: number;
}

export type AssetChoice =
  | { ok: true; asset: Asset; tag: string }
  | { ok: false; code: "github_no_apk" | "github_choose_asset"; message: string; options?: string[] };

const ABI = /arm64|armeabi|armv7|aarch64|x86|x64|mips/i;

// Pick the APK for a TV: an explicitly requested asset, the only APK, a
// "universal" one, or the only one that isn't tied to a CPU type. Debug
// builds are never picked automatically. Otherwise ask the poster.
export function chooseAsset(assets: Asset[], tag: string, requested?: string): AssetChoice {
  const apks = assets.filter((a) => a.name.toLowerCase().endsWith(".apk"));
  if (requested) {
    const hit = apks.find((a) => a.name === requested);
    return hit
      ? { ok: true, asset: hit, tag }
      : { ok: false, code: "github_choose_asset", message: `No APK named ${requested} in release ${tag}.`, options: apks.map((a) => a.name) };
  }
  const candidates = apks.filter((a) => !/debug/i.test(a.name));
  if (candidates.length === 0) {
    return { ok: false, code: "github_no_apk", message: `The latest release (${tag}) has no APK file attached.` };
  }
  if (candidates.length === 1) return { ok: true, asset: candidates[0], tag };
  const universal = candidates.filter((a) => /universal/i.test(a.name));
  if (universal.length === 1) return { ok: true, asset: universal[0], tag };
  const noAbi = candidates.filter((a) => !ABI.test(a.name));
  if (noAbi.length === 1) return { ok: true, asset: noAbi[0], tag };
  return {
    ok: false,
    code: "github_choose_asset",
    message: `Release ${tag} has several APKs. Pick the one that works on most TVs.`,
    options: candidates.map((a) => a.name),
  };
}

export function parseRepo(input: string): string | null {
  const m = input.trim().match(/^(?:https:\/\/github\.com\/)?([\w.-]+)\/([\w.-]+?)(?:\.git)?\/?(?:[?#].*)?$/) ??
    input.trim().match(/^https:\/\/github\.com\/([\w.-]+)\/([\w.-]+)/);
  return m ? `${m[1]}/${m[2]}` : null;
}

// A ".../releases/latest/download/<file>" link always points at the newest
// release, so the file behind it changes and its stored hash stops matching.
// Returns the repo and file name so the caller can pin the exact release.
export function parseLatestDownload(url: string): { repo: string; asset: string } | null {
  const m = url.trim().match(/^https:\/\/github\.com\/([\w.-]+)\/([\w.-]+)\/releases\/latest\/download\/([^/?#]+)\/?(?:[?#].*)?$/i);
  if (!m) return null;
  let asset: string;
  try {
    asset = decodeURIComponent(m[3]);
  } catch {
    return null;
  }
  return { repo: `${m[1]}/${m[2]}`, asset };
}

export async function latestReleaseAsset(repo: string, requested?: string, token?: string): Promise<AssetChoice & { repo: string }> {
  const headers: Record<string, string> = { accept: "application/vnd.github+json", "user-agent": "FreeSail-ingest" };
  if (token) headers.authorization = `Bearer ${token}`;
  const res = await fetch(`https://api.github.com/repos/${repo}/releases/latest`, { headers });
  if (res.status === 404) {
    return { ok: false, code: "github_no_apk", message: `${repo} has no published release (or doesn't exist).`, repo };
  }
  if (!res.ok) {
    throw new Error(`GitHub API HTTP ${res.status}`);
  }
  const rel = await res.json() as { tag_name: string; assets: Asset[] };
  return { ...chooseAsset(rel.assets ?? [], rel.tag_name, requested), repo };
}

const apiHeaders = (token?: string): Record<string, string> => ({
  accept: "application/vnd.github+json", "user-agent": "FreeSail-ingest",
  ...(token ? { authorization: `Bearer ${token}` } : {}),
});

/** The fixed link of one file, by its exact name, on the latest release; null if it isn't there. */
export async function releaseFile(repo: string, name: string, token?: string, fetchImpl: typeof fetch = fetch): Promise<string | null> {
  const res = await fetchImpl(`https://api.github.com/repos/${repo}/releases/latest`, { headers: apiHeaders(token) });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`GitHub API HTTP ${res.status}`);
  const rel = await res.json() as { assets?: Asset[] };
  return rel.assets?.find((a) => a.name === name)?.browser_download_url ?? null;
}

/** Why a person should look at this repository, or null. Owning a copy isn't owning the project. */
export async function repoFacts(repo: string, token?: string, fetchImpl: typeof fetch = fetch): Promise<"forked_repository" | "repository_unchecked" | null> {
  try {
    const res = await fetchImpl(`https://api.github.com/repos/${repo}`, { headers: apiHeaders(token), signal: AbortSignal.timeout(10_000) });
    const fork = res.ok ? (await res.json()).fork : undefined;
    return typeof fork !== "boolean" ? "repository_unchecked" : fork ? "forked_repository" : null;
  } catch {
    return "repository_unchecked";
  }
}
