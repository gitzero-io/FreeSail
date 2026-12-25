# 0016: Statistics for posters

**Decided:** 2026-12-23. The owner asked for analytics for people who post apps, with installs, page
views and opens, on the website and the TV, as accurate as possible without making anyone sign up.
Migration: `20261224008000_poster_stats.sql`.

A poster sees how their own live apps are doing: under **My posts** on the website, and under
**My apps, Posted** on the TV. For the last 7, 30 or 90 days: new devices, installs, page views and
opens, each with a chart per day; and all devices, favorites, rating and shares.

## What counts
- **New device:** once per app, on the day of its first install.
- **Install:** once per version and device, updates included. On 2026-12-23 nearly half of the install
  records repeated the same version on the same device, so counting records would overstate.
- **Page view:** once per device and day; the app's page on the TV, in the web store, and share links.
- **Open:** the app started with FreeSail's Open button; at most 20 per device and day. Starting it
  from the TV's own home screen can't be seen without a special Android permission, which we don't ask for.
- A poster's own visits don't count where the TV or browser is signed in to the posting account.

## Counting without an account, and without a history of anyone
- **TV:** sends a code made from a random secret that stays on the TV, the app and the UTC day. It
  differs for every app and day, so rows can't be joined.
- **Website:** nothing is stored in the browser. The server hashes the address and browser with a
  random salt that is deleted after its day. The address itself is never stored.
- Rows go after 90 days; plain totals per day stay (`private.app_event_totals`).
- Posters get totals only. `my_app_stats` checks the account itself.

## Accuracy
- **Flood guard:** one network adds at most 50 new devices and 50 install records per app and day.
  More are dropped quietly. This also covers the existing install records.
- **Still not proof:** without accounts, someone with many networks can fake numbers. Nothing public
  or ranked may use them.
- **Counts too low** when several people share a network and the same browser, or a TV is offline.
- Clearing FreeSail's data makes a new device.

## Limits
- Apps posted from a TV belong to that TV's account, and apps posted on the website to the web
  account. Each place shows only its own.
- Views and opens start when this goes live; on TVs, with the release that has it.
- Play's data safety form may need to list app activity (page views and opens). For the owner to
  confirm before the next Play release.
