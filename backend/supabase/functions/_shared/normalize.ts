// Text normalization for the content filter (SPEC §5.3 step 1).
//
// People dodge word filters with tricks like "FR33 M0V!ES", "f.r.e.e movies",
// "Frее" with a Cyrillic "е", fullwidth letters, emoji between words or
// invisible zero-width characters. normalize() undoes those tricks and gives
// three views of the text, each suited to one kind of term:
//
//   plain    readable text: lowercase, folded letters, single spaces. Digits
//            and punctuation are KEPT, so regex terms like "10,000+ channels"
//            still work.
//   tokens   de-leeted words. Runs of single letters are joined back up
//            ("f r e e" -> "free"). Used for 'word' terms, which must match
//            whole words, so "sex" doesn't fire on "Sussex".
//   stripped de-leeted text with everything but a-z/0-9 removed, so
//            "fr.ee-mov ies" -> "freemovies". Used for 'substring' terms.

export interface Normalized {
  plain: string;
  tokens: string[];
  stripped: string;
}

// Letters from other scripts that look like Latin ones (after lowercasing).
const CONFUSABLES: Record<string, string> = {
  // Cyrillic
  "а": "a", "в": "b", "е": "e", "ё": "e", "з": "3", "і": "i", "ї": "i",
  "ј": "j", "к": "k", "м": "m", "н": "h", "о": "o", "п": "n", "р": "p", "с": "c",
  "т": "t", "у": "y", "х": "x", "ѕ": "s", "ԁ": "d", "ӏ": "l", "ԛ": "q", "ԝ": "w",
  // Greek
  "α": "a", "β": "b", "ε": "e", "η": "n", "ι": "i", "κ": "k", "ν": "v", "ο": "o",
  "ρ": "p", "τ": "t", "υ": "u", "χ": "x", "ω": "w",
  // Latin oddities
  "ı": "i", "ɡ": "g", "ł": "l", "ø": "o", "ß": "ss", "æ": "ae", "œ": "oe",
};

// Leetspeak (SPEC: 0→o 1→i 3→e 4→a 5→s 7→t @→a $→s). Applied to tokens and
// stripped, never to plain, so numbers survive for regex terms.
const LEET: Record<string, string> = {
  "0": "o", "1": "i", "3": "e", "4": "a", "5": "s", "7": "t", "@": "a", "$": "s",
};

// Invisible characters used to split words without a visible gap.
const INVISIBLE = /[­͏؜ᅟᅠ឴឵᠎​-‏‪-‮⁠-⁯︀-️﻿]/gu;
// Emoji and pictographs become a space: "free🎬movies" is two words.
const EMOJI = /[\p{Extended_Pictographic}\p{Regional_Indicator}\u{1F3FB}-\u{1F3FF}⃣]/gu;
const MARKS = /\p{M}/gu;

function foldLetters(text: string): string {
  let out = "";
  for (const ch of text) out += CONFUSABLES[ch] ?? ch;
  return out;
}

function deLeet(text: string): string {
  // "!" and "|" stand for "i" only between letters ("m0v!es"), so a
  // trailing "Wow!" stays "wow".
  const between = text.replace(/(?<=\p{L})[!|](?=[\p{L}\d@$])/gu, "i");
  let out = "";
  for (const ch of between) out += LEET[ch] ?? ch;
  return out;
}

// "f r e e movies" -> ["free", "movies"]
function joinSingleLetters(words: string[]): string[] {
  const out: string[] = [];
  let run = "";
  for (const w of words) {
    if (w.length === 1) {
      run += w;
      continue;
    }
    if (run) out.push(run), (run = "");
    out.push(w);
  }
  if (run) out.push(run);
  return out;
}

export function normalize(input: string): Normalized {
  const plain = foldLetters(
    input
      .normalize("NFKC") // fullwidth, ligatures, circled letters -> plain
      .toLowerCase()
      .replace(INVISIBLE, "")
      .replace(EMOJI, " ")
      .normalize("NFD") // split accents off letters...
      .replace(MARKS, ""), // ...and drop them: "café" -> "cafe"
  )
    .replace(/\s+/g, " ")
    .trim();

  const leet = deLeet(plain);
  const tokens = joinSingleLetters(leet.split(/[^a-z0-9]+/).filter(Boolean));
  const stripped = leet.replace(/[^a-z0-9]/g, "");
  return { plain, tokens, stripped };
}
