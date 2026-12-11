import { assertEquals } from "jsr:@std/assert@1";
import { readVirusTotal } from "./moderation.ts";

const stats = (s: Record<string, number>) => ({ data: { attributes: { last_analysis_stats: s } } });
const verdict = (s: Record<string, number>) => readVirusTotal(200, stats(s)).verdict;

Deno.test("a finished scan with no hits is clean", () => {
  assertEquals(verdict({ malicious: 0, suspicious: 0, harmless: 0, undetected: 66 }), "clean");
});

Deno.test("an unfinished scan is pending, never clean", () => {
  assertEquals(verdict({ malicious: 0, suspicious: 0, harmless: 0, undetected: 0 }), "pending");
  assertEquals(verdict({ malicious: 0, undetected: 5 }), "pending");
  assertEquals(readVirusTotal(200, {}).verdict, "pending");
});

Deno.test("one or two hits leave it to a person; three reject", () => {
  assertEquals(readVirusTotal(200, stats({ malicious: 1, suspicious: 1, undetected: 60 })), { verdict: "unknown", hits: 2, missing: false });
  assertEquals(verdict({ malicious: 3, undetected: 60 }), "flagged");
});

Deno.test("never seen asks for an upload; errors and rate limits don't", () => {
  assertEquals(readVirusTotal(404, null), { verdict: "pending", hits: 0, missing: true });
  for (const s of [401, 429, 500]) assertEquals(readVirusTotal(s, null), { verdict: "pending", hits: 0, missing: false });
});
