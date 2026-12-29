# 0010 Search: server-side search_apps and the TV Search screen

Date: 2026-12-17. Status: accepted.

Sources: Phase 1 plan §3.8, roadmap 0.10 item 16 ("Search RPC and TV Search screen"), and assessment F1 and C2.

## Database (migration 20261217007000_search.sql)

**What it adds:**
- `pg_trgm`.
- **Accent-insensitive text:**
  - `search_fold(text)` lowercases text and removes accents ("Émulateur" → "emulateur", "Straße" → "strasse"), keeping other scripts.
  - It uses the built-in Unicode NFD decomposition, plus a few letters that don't decompose. No extension is needed, and it is truly immutable.
  - `search_key(text)` is `normalize_name(search_fold(text))`.
  - Both the stored data and the query are folded the same way.
  - `normalize_name` itself is unchanged, because the ingest look-alike checks use it.
- **`apps.search_name`:** a stored `search_key(name)`, computed once when the name is written. Name matching and the trigram index use it.
- **`apps.search_doc`:** a generated `tsvector` using the `simple` dictionary, built from folded text.
  - The name is weight A.
  - The developer and tags are weight B.
  - The description is weight C.
  - The package name, split on dots, is weight D. That's how "kodi" finds `org.xbmc.kodi`.
- **Indexes:**
  - a GIN index on `search_doc`
  - a trigram GIN index on `search_name`
  - an index on `versions(app_id, created_at)`
- **`search_apps(p_query, p_category, p_sort, p_limit, p_cursor)`:**
  - It is `stable`, so the TV calls it with GET, and `security invoker`, so RLS applies.
  - It also keeps only live, non-18+ apps itself. Owners and moderators therefore don't find drafts through it.

**Ranking:**
1. The exact short code.
2. The exact name.
3. A name starting with the query.
4. A full-text match, with each word as a prefix, ordered by rank.
5. A name containing the query or similar to it (typos, from 4 letters), ordered by similarity.

Ties go to more likes. An empty query lists all apps, by likes.

**Sorts:** relevance, popular, new, updated, name.

**Paging:** keyset. Each row carries an opaque cursor, and the next page starts after the given one. At most 60 rows come back per page.

**Categories:**
- The 9 TV categories are mapped to tag lists inside the function.
- A `categories` table can replace that mapping later without changing the function's signature. The roadmap defers it out of Phase 1.

**Side fix:** `touch_updated_at` now also ignores `search_doc` and `search_name`. In a BEFORE trigger the generated column isn't computed yet, so without this every like would bump `updated_at`.

**Timing on the local stack:**

| Catalog | Fixed query set |
|---|---|
| Local catalog (110 apps) | 0.5–2.5 ms per query |
| Plus 20,000 synthetic apps (rolled back) | 32–97 ms |

These were measured with the stored `search_name`, on a machine under heavy load. The hosted check follows `docs/runbooks/search-benchmark.md`.

**Reverse:** `backend/supabase/reverse/20261217007000_search.down.sql`, checked in a rolled-back transaction.

## TV

**Navigation:**
- Search is a magnifier tab, first in the bar, with the label "Search" for accessibility.
- There's no room for one more word in the bar in every language.
- Focus at launch stays on the selected tab (Home).

**Typing:**
- On a TV the keyboard opens whenever a text field takes focus. So the D-pad stops on the field, and OK starts typing.
- The keyboard's Search key, or Back, closes the keyboard and returns focus to the field.

**Results:**
- Results update 300 ms after the last key.
- Only the newest query's answer is shown.
- Earlier results stay on screen while the next query loads, so there's no skeleton flash between keys.
- More pages load near the end of the grid.

**Remote:**
- Down goes from the field to the results.
- Back closes the keyboard, then clears the query, then goes to the Search tab and Home like the other tabs (SPEC §7).
- Back from an app page returns to the same results and tile.

**Empty field:**
- The popular searches are a fixed list: Kodi, YouTube, VPN, Jellyfin, Browser, Emulator.
- Category chips open Browse on that category (decision 0011).

**Voice:** a mic button, only when the TV offers speech input to apps.

**States:** loading (skeleton), no results, and offline with Try again. Try again doesn't take focus, because the person may still be typing. Returning to the app retries after a failure.

**Data:**
- `CatalogRepository.search` uses the PR 15 memory cache. Pages are kept for 60 s per query; case and spacing are ignored.
- A like moves the counts in cached results too.

## Not in this change
- Browse with chips and sort over `search_apps` (item 17, decision 0011).
- The `categories` table.
- **Accent folding limits:** letters without a decomposition beyond the mapped few are kept as they are. A query in another script finds names in that script only through full-text search, because name matching keeps only a–z and 0–9.

## The website (2026-12-29)
The store page searches through `search_apps` too, so typos, accents and package names work there as on the TV.
- `search_apps` only lists Android apps, so matches from the page's own plain search follow after its results. If the
  server doesn't answer, the plain search is all there is.
- Sorting: best match (only with a search), popular (the default), newest, recently updated, top rated, A to Z.
  It's part of the address (`&sort=`).
