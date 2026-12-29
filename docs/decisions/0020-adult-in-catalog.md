# 0020: 18+ apps in the normal lists

**Decided:** 2026-12-28. The owner wants 18+ apps shown in the catalog, with the "over 18" question
and PIN only when someone opens one, and an 18+ tag on the card. This replaces "Nowhere else" and
"Off until turned on" in 0017. Migration: `20261228003000_adult_in_catalog.sql`.

- **Where they show:** the TV's Apps and Search, and the website's Apps page. Tagged **18+** on the
  card. The card has the name, developer and icon, not the banner: a banner could show more than a
  public list should.
- **Opening one asks:** the first time "Are you over 18?" and for a new 4-digit PIN, after that for the
  PIN. Leaving the app's page locks it again, so the next one asks too. The list in Settings stays;
  it's where the PIN can be turned off.
- **The website asks the same.** Its PIN is separate, kept in that browser as a salted hash.
- **Finding them on the website:** the Apps page has an **18+** filter after the categories, and
  searching "18+" lists them. The filter only shows while there are any. Home doesn't mention it.
- **Still without them:** Home, Charts, Community picks, codes, sharing and link previews, My apps, the
  Kids category, and the Google Play build. Likes, ratings and page views stay off for them.
- **Older TV versions** (0.11.0 and before) see no 18+ apps in these lists: they have no question in
  front of a normal app page. The server leaves them out unless `p_adult` is sent.

## Limits
- Names, icons and the tag are now visible to anyone, children included. Search on the website also
  matches descriptions, and the list it downloads has them.
- As in 0017, the question and PIN keep children out; they don't prove anyone's age, and some places
  require real checks. On the website, clearing the site's data removes the PIN.

## Order
Migration, then the website and the TV release. Both send `p_adult`, which the database must know first.
