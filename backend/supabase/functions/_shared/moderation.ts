// Pluggable checks with stub defaults (SPEC §5.4, §5.5). Swap in a real
// provider by implementing the interface; nothing else changes.

export type ImageVerdict = "ok" | "nudity" | "unchecked";

export interface ImageModerator {
  check(urls: string[]): Promise<{ url: string; verdict: ImageVerdict }[]>;
}

// Until a provider is chosen, images are "unchecked", which sends the post
// to human review rather than letting unchecked photos go live.
export const stubImageModerator: ImageModerator = {
  check: (urls) => Promise.resolve(urls.map((url) => ({ url, verdict: "unchecked" as const }))),
};

// Matches the database's scan_status: "pending" = no finished result yet,
// "unknown" = scanned, but one or two engines object, so a person decides.
export type ScanVerdict = "clean" | "flagged" | "pending" | "unknown";

export interface ScanResult {
  verdict: ScanVerdict;
  hits: number; // engines calling the file malicious or suspicious
  missing: boolean; // the scanner has never seen this file: send it
}

export interface MalwareScanner {
  lookup(sha256: string): Promise<ScanResult>;
}

const PENDING: ScanResult = { verdict: "pending", hits: 0, missing: false };

// No scanner configured: every file is "pending" (-> review).
export const stubMalwareScanner: MalwareScanner = { lookup: () => Promise.resolve(PENDING) };

const VT = "https://www.virustotal.com/api/v3";
// One or two engines out of ~70 is usually a false alarm; three is not.
const FLAG_AT = 3;
// Fewer engines than this means the analysis hasn't finished.
const MIN_ENGINES = 20;

// deno-lint-ignore no-explicit-any
export function readVirusTotal(status: number, body: any): ScanResult {
  if (status === 404) return { ...PENDING, missing: true };
  if (status !== 200) return PENDING;
  const s = body?.data?.attributes?.last_analysis_stats ?? {};
  const n = (k: string) => (typeof s[k] === "number" ? s[k] : 0);
  const hits = n("malicious") + n("suspicious");
  if (n("malicious") >= FLAG_AT) return { verdict: "flagged", hits, missing: false };
  if (hits + n("harmless") + n("undetected") < MIN_ENGINES) return PENDING;
  return { verdict: hits > 0 ? "unknown" : "clean", hits, missing: false };
}

// VirusTotal v3. The public API allows 4 requests a minute and 500 a day, and
// may not be used commercially (SPEC §9). Any error means "pending".
export function virusTotalScanner(apiKey: string): MalwareScanner {
  return {
    async lookup(sha256) {
      try {
        const res = await fetch(`${VT}/files/${sha256}`, {
          headers: { "x-apikey": apiKey }, signal: AbortSignal.timeout(15_000),
        });
        return readVirusTotal(res.status, await res.json().catch(() => null));
      } catch {
        return PENDING;
      }
    },
  };
}

// A one-time address to upload a file to (up to 650 MB).
export async function virusTotalUploadUrl(apiKey: string): Promise<string | null> {
  try {
    const res = await fetch(`${VT}/files/upload_url`, {
      headers: { "x-apikey": apiKey }, signal: AbortSignal.timeout(15_000),
    });
    const body = res.ok ? await res.json() : null;
    return typeof body?.data === "string" ? body.data : null;
  } catch {
    return null;
  }
}
