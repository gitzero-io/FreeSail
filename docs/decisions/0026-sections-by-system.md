# 0026: One section per system

Date: 2026-12-29

## Decision

The owner doesn't want software for one system to show up for people looking for another's.

- **The website has sections:** TV, Phone & tablet, Windows, Mac, Linux, iPhone and iPad, Web. Home, Apps, Charts and
  search show one at a time. There is no "everything" list.
- **It opens on TV** and remembers the section someone chooses, in their browser only (`fs-section`).
  A link can name one (`#/browse?os=windows`); that isn't remembered.
- **Search says what it found elsewhere** in one line ("Also found: 2 for Windows") and never mixes it in.
  An exact code finds its app from any section.
- **A project for several systems is in each of its sections,** with one page and one set of reviews.
- **TV** is every Android app except those checked to be for phones only (`tv_ready = false`). **Phone & tablet** is those,
  plus apps tagged `mobile`. An app gets that tag when its file has a normal
  launcher icon, doesn't require a TV and runs on 64-bit phones, and it is a phone app too by its developer's description
  or its nature (checked 2026-12-30, `20261230002000_tv_apps_on_phones.sql`). 32-bit files stay TV only.
- **Charts** outside Android go by ratings: favorites are only given on TVs.
- **Games in the browser** moved to Arcade (0030); the Web section is for everything else.
- A section without apps isn't shown. "Made for TV" is no longer a filter on the website, since TV is a section.

## On TVs
- `search_apps`, `leaderboard`, `community_picks` and `adult_apps` leave out apps with `tv_ready = false`
  (`20261230001000_tv_lists.sql`). TVs call these already, so they need no update. The website asks for everything
  (`p_every`, and `every` in `p_only`).
- Home's Top rated and Categories read the app list itself, which updates and My apps need complete. The TV app
  filters those from the next release on.
- An app's own code, a shared link and an installed app still open it.

## Next
- Browser extensions can't be listed yet. They get their own section when they can.
