// Content filter (SPEC §5.3). Pure logic: the word list is passed in (loaded
// from the filter_terms table by the caller), so tests need no database.
//
// How a term can match (FilterMatch.how):
//   word       'word' term found as whole words, or as one whole token with
//              the spaces removed ("f r e e m o v i e s" -> "freemovies")
//   glued      'word' term (6+ letters) found only INSIDE a longer word
//              ("Carefree Movies" -> "carefreemovies" contains "freemovies")
//   substring  'substring' term found anywhere in the joined-up text
//   regex      'regex' term matched the readable text
//
// Decision rules:
//   block  + word/substring/regex  -> reject post
//   block  + glued                 -> review (could be innocent; a human decides)
//   review + word/substring/regex  -> review (e.g. a brand name on its own)
//   adult  + word/substring/regex  -> is_adult = true (doesn't block or review)
//   review/adult + glued           -> ignored ("Sussex" is not adult)

import { normalize, type Normalized } from "./normalize.ts";

export type Category = "block" | "review" | "adult";
export type MatchType = "substring" | "word" | "regex";
export type Field = "name" | "description" | "tags" | "developer_name" | "apk_label";

// Why a block term blocks; drives the message the poster sees.
export type BlockReason = "free_paid_content" | "channel_count" | "cracked" | "illegal_sexual";

export interface FilterTerm {
  term: string;
  category: Category;
  match_type: MatchType;
  reason?: BlockReason | null;
  note?: string | null;
}

export interface FilterInput {
  name: string;
  description?: string;
  tags?: string[];
  developer_name?: string;
  apk_label?: string;
}

export type MatchHow = "word" | "glued" | "substring" | "regex";

export interface FilterMatch {
  term: string;
  category: Category;
  field: Field;
  how: MatchHow;
  reason?: BlockReason | null;
}

export interface FilterResult {
  decision: "allow" | "review" | "block";
  isAdult: boolean;
  matches: FilterMatch[];
  // Stored on posts.review_reasons, e.g. "filter:review:netflix".
  reviewReasons: string[];
  // Present when decision = "block".
  blocked: { reason: BlockReason; field: Field; term: string }[];
}

interface CompiledTerm extends FilterTerm {
  words?: string[]; // for 'word'
  joined?: string; // for 'substring'
  regex?: RegExp; // for 'regex'
}

export interface CompileResult {
  terms: CompiledTerm[];
  // Terms that couldn't be used (e.g. a broken regex). Logged, never fatal:
  // one bad row in the word list must not take posting down.
  skipped: { term: string; error: string }[];
}

export function compileTerms(rows: FilterTerm[]): CompileResult {
  const terms: CompiledTerm[] = [];
  const skipped: CompileResult["skipped"] = [];
  for (const row of rows) {
    try {
      if (row.match_type === "regex") {
        terms.push({ ...row, regex: new RegExp(row.term, "iu") });
      } else if (row.match_type === "word") {
        const words = normalize(row.term).tokens;
        if (words.length === 0) throw new Error("term is empty after normalizing");
        terms.push({ ...row, words });
      } else {
        const joined = normalize(row.term).stripped;
        if (!joined) throw new Error("term is empty after normalizing");
        terms.push({ ...row, joined });
      }
    } catch (e) {
      skipped.push({ term: row.term, error: e instanceof Error ? e.message : String(e) });
    }
  }
  return { terms, skipped };
}

function containsSequence(tokens: string[], words: string[]): boolean {
  outer: for (let i = 0; i + words.length <= tokens.length; i++) {
    for (let j = 0; j < words.length; j++) {
      if (tokens[i + j] !== words[j]) continue outer;
    }
    return true;
  }
  return false;
}

const MIN_GLUED_LENGTH = 6;

// How did this term match this text? null = no match.
function matchTerm(t: CompiledTerm, text: Normalized): MatchHow | null {
  if (t.regex) return t.regex.test(text.plain) ? "regex" : null;
  if (t.words) {
    if (containsSequence(text.tokens, t.words)) return "word";
    const glued = t.words.join("");
    if (text.tokens.includes(glued)) return "word";
    // Short terms turn up inside innocent words too often ("pthc" in
    // "depthcharge"), so only terms of 6+ letters are looked for glued.
    return glued.length >= MIN_GLUED_LENGTH && text.stripped.includes(glued) ? "glued" : null;
  }
  if (t.joined) return text.stripped.includes(t.joined) ? "substring" : null;
  return null;
}

export function checkContent(input: FilterInput, compiled: CompileResult): FilterResult {
  const fields: [Field, string][] = [
    ["name", input.name],
    ["description", input.description ?? ""],
    // Each tag is checked on its own so tags don't run into each other.
    ...(input.tags ?? []).map((t): [Field, string] => ["tags", t]),
    ["developer_name", input.developer_name ?? ""],
    ["apk_label", input.apk_label ?? ""],
  ];

  const matches: FilterMatch[] = [];
  for (const [field, raw] of fields) {
    if (!raw) continue;
    const text = normalize(raw);
    for (const t of compiled.terms) {
      const how = matchTerm(t, text);
      if (how) matches.push({ term: t.term, category: t.category, field, how, reason: t.reason });
    }
  }

  const blocked: FilterResult["blocked"] = [];
  const review = new Set<string>();
  let isAdult = false;
  for (const m of matches) {
    if (m.category === "block") {
      if (m.how === "glued") review.add(`filter:possible_block:${m.term}`);
      else blocked.push({ reason: m.reason ?? "free_paid_content", field: m.field, term: m.term });
    } else if (m.how === "glued") {
      continue; // review/adult words inside other words are ignored
    } else if (m.category === "review") {
      review.add(`filter:review:${m.term}`);
    } else {
      isAdult = true;
    }
  }

  return {
    decision: blocked.length > 0 ? "block" : review.size > 0 ? "review" : "allow",
    isAdult,
    matches,
    reviewReasons: [...review].sort(),
    blocked,
  };
}

// What the poster sees when a post is blocked. Kept here so wording is
// consistent everywhere; the ingest endpoint adds which field it was in.
export const BLOCK_MESSAGES: Record<BlockReason, string> = {
  free_paid_content:
    "FreeSail doesn't allow listings that promise free access to paid movies, TV, sports or other paid content.",
  channel_count: "FreeSail doesn't allow listings that advertise channel counts (for example \"10,000+ channels\").",
  cracked: "FreeSail doesn't allow cracked, modded or \"premium unlocked\" apps.",
  illegal_sexual: "This listing contains terms associated with illegal sexual content and can't be posted.",
};

export const FIELD_LABELS: Record<Field, string> = {
  name: "app name",
  description: "description",
  tags: "tags",
  developer_name: "developer name",
  apk_label: "app's own name inside the APK",
};

// ---------------------------------------------------------------------------
// Notes on "Is it working?" reports
// ---------------------------------------------------------------------------
// A note goes straight onto the app page (there's no review queue), so:
//   - block terms, including ones hidden inside other words, are refused;
//   - 18+ words are refused (everyone sees app pages);
//   - links are refused (notes are for "works on my Chromecast", not ads);
//   - review terms (mostly brand names, which matter for listings that might
//     impersonate a brand) are fine: "the Netflix button crashes it" is useful.
export const NOTE_MAX = 280;
/** Written reviews: the same rules, with more room. */
export const REVIEW_MAX = 500;

export type NoteResult =
  | { ok: true; note: string | null }
  | { ok: false; code: "note_too_long" | "note_link" | "note_blocked" | "note_adult"; message: string };

export type ReviewResult =
  | { ok: true; review: string | null }
  | { ok: false; code: "review_too_long" | "review_link" | "review_blocked" | "review_adult"; message: string };

const LINK = /\bhttps?:\/\/|\bwww\.|\b[a-z0-9-]+\.(?:com|net|org|io|app|xyz|tv|me|ly|gg|co|ru|info|biz|link|site|top|store)\b/i;

type Problem = "too_long" | "link" | "blocked" | "adult";

function checkText(raw: string, max: number, compiled: CompileResult): { text: string | null; problem?: Problem } {
  const text = raw.replace(/\s+/g, " ").trim();
  if (!text) return { text: null };
  if ([...text].length > max) return { text, problem: "too_long" };
  if (LINK.test(text)) return { text, problem: "link" };
  const r = checkContent({ name: text }, compiled);
  if (r.matches.some((m) => m.category === "block")) return { text, problem: "blocked" };
  if (r.isAdult) return { text, problem: "adult" };
  return { text };
}

const NOTE_MESSAGES: Record<Problem, string> = {
  too_long: `Notes can be at most ${NOTE_MAX} characters.`,
  link: "Notes can't contain links.",
  blocked: "This note contains words FreeSail doesn't allow. Change it and try again.",
  adult: "Notes are shown to everyone, so keep them family-friendly.",
};
const REVIEW_MESSAGES: Record<Problem, string> = {
  too_long: `Reviews can be at most ${REVIEW_MAX} characters.`,
  link: "Reviews can't contain links.",
  blocked: "This review contains words FreeSail doesn't allow. Change it and try again.",
  adult: "Reviews are shown to everyone, so keep them family-friendly.",
};

export function checkNote(raw: string, compiled: CompileResult): NoteResult {
  const { text, problem } = checkText(raw, NOTE_MAX, compiled);
  return problem ? { ok: false, code: `note_${problem}`, message: NOTE_MESSAGES[problem] } : { ok: true, note: text };
}

export function checkReview(raw: string, compiled: CompileResult): ReviewResult {
  const { text, problem } = checkText(raw, REVIEW_MAX, compiled);
  return problem ? { ok: false, code: `review_${problem}`, message: REVIEW_MESSAGES[problem] } : { ok: true, review: text };
}

/** The optional name on a review: the review's rules, and nobody signs as FreeSail. */
export const REVIEW_NAME_MAX = 30;
const NAME_MESSAGES: Record<Problem | "reserved", string> = {
  too_long: `Names can be at most ${REVIEW_NAME_MAX} characters.`,
  link: "Names can't contain links.",
  blocked: "That name isn't allowed. Choose another.",
  adult: "That name isn't allowed. Choose another.",
  reserved: "That name isn't allowed. Choose another.",
};

export function checkReviewName(raw: string, compiled: CompileResult):
  { ok: true; name: string } | { ok: false; code: string; message: string } {
  const { text, problem } = checkText(raw, REVIEW_NAME_MAX, compiled);
  const p = problem ?? (/free\W*sail/i.test(text ?? "") ? "reserved" : undefined);
  return p ? { ok: false, code: `review_name_${p}`, message: NAME_MESSAGES[p] } : { ok: true, name: text ?? "" };
}
