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
  plus apps tagged `mobile`. Whether the other TV apps also work on phones hasn't been checked.
- **Charts** outside Android go by ratings: favorites are only given on TVs.
- A section without apps isn't shown. "Made for TV" is no longer a filter on the website, since TV is a section.

## Next
- The TV app hides phone-only apps by default. A code or link still opens them.
- Browser extensions can't be listed yet. They get their own section when they can.
