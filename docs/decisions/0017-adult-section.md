# 0017: The 18+ section

**Changed by [0020](0020-adult-in-catalog.md):** 18+ apps now show in Apps and Search with a tag, and opening one asks.

**Decided:** 2026-12-27. The owner asked for a section for 18+ apps with an "I'm over 18" question
and a 4-digit PIN. Migration: `20261227001000_adult_section.sql`.

- **Off until turned on**, in Settings. It asks "Are you over 18?" (no birth date), then for a new
  PIN, twice. After that the PIN opens it.
- **Nowhere else.** 18+ apps stay out of Home, Apps, Charts, Search, codes, sharing, My apps and the
  website. All existing queries are unchanged; the section reads `adult_apps` and `adult_app` only.
- **Locks** when you leave it (Back, a tab), after 2 minutes away from FreeSail, and on a restart.
  Android's install screen counts as away, so it isn't locked at once.
- **Wrong PINs:** 5 tries, then a wait of 1 minute, doubling up to 30. A restart doesn't reset it.
- **The PIN** is kept as a salted hash on the TV and never sent.
- **No likes, ratings, reviews, page views or badges** for 18+ apps. The server also refuses install
  records for them, so they have no install count. **Reports work:** they matter most here.
- **Google Play build: no section** (`BuildConfig.ADULT_SECTION`). Play's rules don't allow it.

## Limits
- It keeps children out; it does not prove anyone's age. Some places require real age checks for
  adult content. For the owner to settle before the section goes live.
- "Reset app data" (or clearing it in Android) removes the PIN, and someone could then choose a new one.
- The two functions answer anyone who has the app's public key. They return only listing details.
- A PIN has 10,000 possibilities. The hash doesn't protect it from someone who can read the TV's private files.

## Order
Apply the migration before releasing the TV app: without it the section says it couldn't load.
