# 0032: A share card of its own for every app

Date: 2026-12-31

The owner wants every app, games included, to have a unique share card.

- **Everything live gets a card and a page** (`a/<code>/`), for any system. Before, the builder read the `apps` table,
  which only shows Android apps to visitors, so browser games had none. 18+ apps still have none.
- **Its own look:** the colours come from the app's banner or icon, which is also the blurred background. The waves and the
  FreeSail mark are the same on all. It says what the app does and what kind of app it is.
- **What to do with it:** the code for apps on TVs, else "Play in your browser", "For your phone" or the system.
- **Small numbers are left out:** favorites from 5, ratings from 3. "0 favorites" or one bad rating says nothing about an app.
- **A shared link to something that isn't for Android** opens its page in the store; the share page is about installing on a TV.
- New apps get theirs at the next run of the Share pages job (every 3 hours). Until then the link works, with a general card.
