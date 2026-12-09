// Integration test: runs the filter against the REAL word list in the local
// database, so a bad edit to filter_terms (broken regex, a term that hits
// innocent names) shows up here.
//
// Needs the local stack. Run from backend/:
//   SUPABASE_URL=http://127.0.0.1:54321 \
//   SUPABASE_SERVICE_ROLE_KEY=$(supabase status -o json | jq -r .SERVICE_ROLE_KEY) \
//   deno test --allow-net --allow-env supabase/functions/_shared/
// Skipped when those variables aren't set.

import { assertEquals } from "jsr:@std/assert@1";
import { checkContent, compileTerms, type FilterTerm } from "./contentFilter.ts";

const canEnv = Deno.permissions.querySync({ name: "env" }).state === "granted";
const url = canEnv ? Deno.env.get("SUPABASE_URL") : undefined;
const key = canEnv ? Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") : undefined;
const ignore = !url || !key;

async function loadTerms(): Promise<FilterTerm[]> {
  const res = await fetch(`${url}/rest/v1/filter_terms?select=term,category,match_type,reason,note`, {
    headers: { apikey: key!, Authorization: `Bearer ${key}` },
  });
  if (!res.ok) throw new Error(`filter_terms: HTTP ${res.status} ${await res.text()}`);
  return await res.json();
}

Deno.test({
  name: "real word list: every term compiles",
  ignore,
  async fn() {
    const c = compileTerms(await loadTerms());
    assertEquals(c.skipped, []);
  },
});

Deno.test({
  name: "real word list: expected decisions",
  ignore,
  async fn() {
    const c = compileTerms(await loadTerms());
    const cases: [string, "allow" | "review" | "block", boolean][] = [
      // [text used as the app name, decision, is adult]
      ["Jellyfin for Android TV", "allow", false],
      ["Moonlight Game Streaming", "allow", false],
      ["Nova Video Player", "allow", false],
      ["Lemuroid", "allow", false],
      ["TV Bro: TV Web Browser", "allow", false],
      ["Sussex Radio", "allow", false],
      ["Depthcharge Arcade", "allow", false],
      ["Carefree Movies", "review", false],
      ["IPTV Player for your own playlist", "allow", false],
      ["Netflix Remote", "review", false],
      ["Disney+ Companion", "review", false],
      ["FR33 M0V!ES", "block", false],
      ["Free IPTV 10,000+ channels", "block", false],
      ["15k live channels", "block", false],
      ["Spotify Premium Unlocked", "block", false],
      ["Player MOD APK", "block", false],
      ["Free Netflix", "block", false],
      ["XXX Player", "allow", true],
      ["Rated 18+", "allow", true],
      ["Top 180 apps", "allow", false],
    ];
    for (const [name, decision, adult] of cases) {
      const r = checkContent({ name }, c);
      assertEquals([r.decision, r.isAdult], [decision, adult], name);
    }
  },
});
