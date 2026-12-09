import { assertEquals } from "jsr:@std/assert@1";
import { normalize } from "./normalize.ts";

Deno.test("lowercases and collapses spaces", () => {
  const n = normalize("  Free   MOVIES ");
  assertEquals(n.plain, "free movies");
  assertEquals(n.tokens, ["free", "movies"]);
  assertEquals(n.stripped, "freemovies");
});

Deno.test("de-leets tokens and stripped, but keeps digits in plain", () => {
  const n = normalize("FR33 M0V13S");
  assertEquals(n.tokens, ["free", "movies"]);
  assertEquals(n.plain, "fr33 m0v13s");
});

Deno.test("! and | between letters read as i; a trailing ! does not", () => {
  assertEquals(normalize("m0v!es").tokens, ["movies"]);
  assertEquals(normalize("Wow!").tokens, ["wow"]);
});

Deno.test("@ and $ read as a and s", () => {
  assertEquals(normalize("cr@cked $erver").tokens, ["cracked", "server"]);
});

Deno.test("joins runs of single letters", () => {
  assertEquals(normalize("f r e e movies").tokens, ["free", "movies"]);
  // With every letter separated there is no way to see the word break; the
  // filter handles this by also matching phrases with their spaces removed.
  assertEquals(normalize("f.r.e.e m-o-v-i-e-s").tokens, ["freemovies"]);
});

Deno.test("folds Cyrillic and Greek look-alike letters", () => {
  // "Frее Моvies" with Cyrillic е, е, М, о
  assertEquals(normalize("Frее Моvies").tokens, ["free", "movies"]);
  assertEquals(normalize("νιρ").stripped, "vip"); // Greek ν ι ρ
});

Deno.test("folds fullwidth letters (NFKC) and strips accents", () => {
  assertEquals(normalize("Ｆｒｅｅ").tokens, ["free"]);
  assertEquals(normalize("Café Crème").tokens, ["cafe", "creme"]);
});

Deno.test("emoji split words; invisible characters are removed", () => {
  assertEquals(normalize("free🎬movies").tokens, ["free", "movies"]);
  assertEquals(normalize("fr​ee mo‍vies").tokens, ["free", "movies"]);
  assertEquals(normalize("🔥🔥 Best 🇺🇸 App 👍🏽").tokens, ["best", "app"]);
});

Deno.test("empty and symbol-only input", () => {
  assertEquals(normalize(""), { plain: "", tokens: [], stripped: "" });
  assertEquals(normalize("!!! ---").tokens, []);
});
