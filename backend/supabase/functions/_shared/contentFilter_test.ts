import { assert, assertEquals } from "jsr:@std/assert@1";
import { checkContent, compileTerms, type FilterInput, type FilterTerm } from "./contentFilter.ts";

// A small list shaped like the real one in the filter_terms migration.
const TERMS: FilterTerm[] = [
  { term: "free movies", category: "block", match_type: "word", reason: "free_paid_content" },
  { term: "free ppv", category: "block", match_type: "word", reason: "free_paid_content" },
  { term: "free netflix", category: "block", match_type: "word", reason: "free_paid_content" },
  {
    term: String.raw`\b\d{1,3}(?:[,.\s]?\d{3})+\s*\+?\s*(?:live\s+|tv\s+|hd\s+)*channels`,
    category: "block",
    match_type: "regex",
    reason: "channel_count",
  },
  { term: "cracked", category: "block", match_type: "word", reason: "cracked" },
  { term: "premium unlocked", category: "block", match_type: "word", reason: "cracked" },
  { term: "jailbait", category: "block", match_type: "substring", reason: "illegal_sexual" },
  { term: "netflix", category: "review", match_type: "word" },
  { term: "disney plus", category: "review", match_type: "word" },
  { term: "sex", category: "adult", match_type: "word" },
  { term: "xxx", category: "adult", match_type: "word" },
];
const compiled = compileTerms(TERMS);

const check = (input: Partial<FilterInput>) => checkContent({ name: "My App", ...input }, compiled);

// ---------------------------------------------------------------------------
// Hard blocks
// ---------------------------------------------------------------------------

Deno.test("blocks a free-paid-content promise", () => {
  const r = check({ description: "Watch free movies in HD!" });
  assertEquals(r.decision, "block");
  assertEquals(r.blocked, [{ reason: "free_paid_content", field: "description", term: "free movies" }]);
});

Deno.test("blocks it through leetspeak, spacing, look-alike letters and emoji", () => {
  for (const name of ["FR33 M0V!ES", "f r e e movies", "f.r.e.e m.o.v.i.e.s", "FreeMovies", "Frее Моvies", "free🎬movies", "Ｆｒｅｅ Ｍｏｖｉｅｓ"]) {
    assertEquals(check({ name }).decision, "block", name);
  }
});

Deno.test("blocks channel-count promises in any number format", () => {
  for (const description of ["10,000+ channels", "Over 12.000 live TV channels", "5 000 HD channels", "1000 channels"]) {
    const r = check({ description });
    assertEquals(r.decision, "block", description);
    assertEquals(r.blocked[0].reason, "channel_count");
  }
});

Deno.test("small channel numbers are not a channel-count promise", () => {
  assertEquals(check({ description: "Supports 100 channels per playlist" }).decision, "allow");
});

Deno.test("blocks cracked / premium-unlocked claims", () => {
  assertEquals(check({ name: "Player Pro (Cracked)" }).blocked[0].reason, "cracked");
  assertEquals(check({ tags: ["premium-unlocked"] }).blocked[0].reason, "cracked");
});

Deno.test("blocks illegal sexual content terms even when glued into other text", () => {
  const r = check({ description: "best jailbaitvids" });
  assertEquals(r.decision, "block");
  assertEquals(r.blocked[0].reason, "illegal_sexual");
});

Deno.test("brand + free together is a block, not just a review", () => {
  assertEquals(check({ name: "Free Netflix" }).decision, "block");
});

// ---------------------------------------------------------------------------
// Review
// ---------------------------------------------------------------------------

Deno.test("a brand name on its own goes to review", () => {
  const r = check({ name: "Netflix Remote Helper" });
  assertEquals(r.decision, "review");
  assertEquals(r.reviewReasons, ["filter:review:netflix"]);
});

Deno.test("Disney+ is caught as 'disney plus' only when written out; '+' is punctuation", () => {
  assertEquals(check({ description: "Works with Disney Plus" }).decision, "review");
});

Deno.test("a block phrase found only inside a longer word goes to review, not block", () => {
  // "Carefree Movies" -> stripped "carefreemovies" contains "freemovies"
  const r = check({ name: "Carefree Movies" });
  assertEquals(r.decision, "review");
  assertEquals(r.reviewReasons, ["filter:possible_block:free movies"]);
});

// ---------------------------------------------------------------------------
// Adult
// ---------------------------------------------------------------------------

Deno.test("adult terms set isAdult without blocking", () => {
  const r = check({ tags: ["xxx"] });
  assertEquals(r.isAdult, true);
  assertEquals(r.decision, "allow");
});

Deno.test("word terms don't fire inside other words (Sussex, Essex)", () => {
  const r = check({ name: "Sussex Radio", developer_name: "Essex Apps" });
  assertEquals(r.isAdult, false);
  assertEquals(r.decision, "allow");
});

Deno.test("short block terms are not looked for inside other words", () => {
  const c = compileTerms([{ term: "pthc", category: "block", match_type: "word", reason: "illegal_sexual" }]);
  assertEquals(checkContent({ name: "Depthcharge Arcade" }, c).decision, "allow");
  assertEquals(checkContent({ name: "pthc" }, c).decision, "block");
});

Deno.test("brand names inside other words are ignored", () => {
  assertEquals(check({ name: "Netflixer Clock" }).decision, "allow");
});

// ---------------------------------------------------------------------------
// Fields and robustness
// ---------------------------------------------------------------------------

Deno.test("every field is checked, including the APK's own label", () => {
  assertEquals(check({ apk_label: "Free PPV" }).blocked[0].field, "apk_label");
  assertEquals(check({ developer_name: "Cracked Team" }).blocked[0].field, "developer_name");
  assertEquals(check({ tags: ["tools", "free movies"] }).blocked[0].field, "tags");
});

Deno.test("tags are checked one by one, so neighbouring tags don't form a phrase", () => {
  assertEquals(check({ tags: ["free", "movies"] }).decision, "allow");
});

Deno.test("a clean listing is allowed", () => {
  const r = check({
    name: "Jellyfin for Android TV",
    description: "Play movies and shows from your own media server.",
    tags: ["media", "video"],
    developer_name: "Jellyfin",
    apk_label: "Jellyfin",
  });
  assertEquals(r.decision, "allow");
  assertEquals(r.matches, []);
});

Deno.test("a broken regex in the word list is skipped, not fatal", () => {
  const c = compileTerms([...TERMS, { term: "(unclosed", category: "block", match_type: "regex" }]);
  assertEquals(c.skipped.length, 1);
  assertEquals(c.skipped[0].term, "(unclosed");
  assertEquals(checkContent({ name: "Free movies" }, c).decision, "block");
});

Deno.test("terms are normalized the same way as text (list entries can be written naturally)", () => {
  const c = compileTerms([{ term: "Premium-Unlocked!", category: "block", match_type: "word", reason: "cracked" }]);
  assertEquals(c.skipped, []);
  assert(checkContent({ name: "premium unlocked" }, c).decision === "block");
});
