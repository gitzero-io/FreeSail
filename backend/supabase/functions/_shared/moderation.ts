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

export type ScanVerdict = "clean" | "flagged" | "pending";

export interface MalwareScanner {
  lookup(sha256: string): Promise<ScanVerdict>;
}

// No scanner configured: every file is "pending" (-> review).
export const stubMalwareScanner: MalwareScanner = { lookup: () => Promise.resolve("pending") };

// VirusTotal v3 hash lookup. Unknown hash -> pending. Note: the public API
// is rate-limited and its terms restrict commercial use (SPEC §9).
export function virusTotalScanner(apiKey: string): MalwareScanner {
  return {
    async lookup(sha256) {
      const res = await fetch(`https://www.virustotal.com/api/v3/files/${sha256}`, { headers: { "x-apikey": apiKey } });
      if (res.status === 404) return "pending";
      if (!res.ok) return "pending";
      const body = await res.json();
      const stats = body?.data?.attributes?.last_analysis_stats ?? {};
      return (stats.malicious ?? 0) > 0 ? "flagged" : "clean";
    },
  };
}
