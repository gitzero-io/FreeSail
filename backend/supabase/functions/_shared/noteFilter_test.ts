import { assert, assertEquals } from "jsr:@std/assert@1";
import { checkNote, checkReview, compileTerms, type FilterTerm } from "./contentFilter.ts";

const compiled = compileTerms([
  { term: "free movies", category: "block", match_type: "word", reason: "free_paid_content" },
  { term: "premium unlocked", category: "block", match_type: "word", reason: "cracked" },
  { term: "netflix", category: "review", match_type: "word" },
  { term: "xxx", category: "adult", match_type: "word" },
] as FilterTerm[]);
const code = (s: string) => {
  const r = checkNote(s, compiled);
  return r.ok ? "ok" : r.code;
};

Deno.test("ordinary notes pass, tidied up", () => {
  assertEquals(checkNote("  Works great on my\n\nChromecast  ", compiled), { ok: true, note: "Works great on my Chromecast" });
});

Deno.test("an empty note clears it", () => {
  assertEquals(checkNote("   \n ", compiled), { ok: true, note: null });
});

Deno.test("brand names are fine in a note", () => {
  assertEquals(code("The Netflix button makes it crash"), "ok");
});

Deno.test("block terms are refused, even disguised", () => {
  assertEquals(code("Great for FR33 M0V!ES"), "note_blocked");
  assertEquals(code("get the premium-unlocked one"), "note_blocked");
});

Deno.test("block terms glued inside other words are refused too", () => {
  assertEquals(code("best freemovies app"), "note_blocked");
});

Deno.test("18+ words are refused", () => {
  assertEquals(code("xxx stuff"), "note_adult");
});

Deno.test("links are refused", () => {
  for (const s of ["see https://example.org", "www.example.org has it", "get it at apkmirror.com", "join t.me/x"]) {
    assertEquals(code(s), "note_link", s);
  }
  assertEquals(code("Works on Android 9. Remote needs 2.5s to respond."), "ok");
});

Deno.test("at most 280 characters, counting emoji as one", () => {
  assertEquals(code("a".repeat(280)), "ok");
  assertEquals(code("a".repeat(281)), "note_too_long");
  assert(checkNote("📺".repeat(280), compiled).ok);
});

Deno.test("reviews follow the same rules, with room for 500 characters", () => {
  const review = (s: string) => {
    const r = checkReview(s, compiled);
    return r.ok ? "ok" : r.code;
  };
  assertEquals(checkReview("  Smooth,\n\nno ads ", compiled), { ok: true, review: "Smooth, no ads" });
  assertEquals(checkReview("  ", compiled), { ok: true, review: null });
  assertEquals(review("📺".repeat(500)), "ok");
  assertEquals(review("a".repeat(501)), "review_too_long");
  assertEquals(review("see www.example.org"), "review_link");
  assertEquals(review("get FR33 M0V!ES here"), "review_blocked");
  assertEquals(review("xxx stuff"), "review_adult");
  assertEquals(review("Better than Netflix"), "ok");
});
