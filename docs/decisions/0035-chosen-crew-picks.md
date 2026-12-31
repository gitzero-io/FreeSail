# 0035: Crew picks are chosen by the owner

Date: 2026-12-31. The owner named the apps. Migration: `20261231008000_chosen_crew_picks.sql`. Replaces the ranking in 0015
and "Crew picks" in 0033.

- **The list, in order:** Glass Launcher, Nuvio, TizenTube, Aperture, Sofa TV Browser, StreamFC, CaenOS, Smut. Favorites,
  ratings and miles no longer change it. It's in `private.crew_picks`; change it with a migration or in the SQL editor.
- **All of them show,** also when an app is in a row above. Only live apps do, and the website still keeps to the section
  that's open, so a section with fewer than three of them has no row.
- **Smut is 18+,** so Home can now show an 18+ app (0020 said never): with the 18+ tag, its icon instead of its banner,
  and with the same age question and PIN before it opens. The other rows on Home still leave 18+ apps out.
- **TVs with 0.16.0 or older** don't get it: their Home opens apps without the question. They also keep the old line under
  the title and leave out picks that are in a row above, until they update. The Google Play build never gets 18+ apps.

Order: migration, then the website and the TV release. Both send `p_adult`, which the database must know first.
