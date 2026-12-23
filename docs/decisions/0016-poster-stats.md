# 0016: Statistics for posters

**Decided:** 2026-12-23. The owner asked for analytics for people who post apps.
Migration: `20261224008000_poster_stats.sql`.

A poster signed in on the website sees, under My posts, how their own live apps are doing: devices,
new devices per day (7, 30 or 90 days, with the change from the period before), updates,
favorites, rating and shares.

- **Nothing new is collected.** It uses the install records, favorites, ratings and shares FreeSail
  already has, so history starts with the first install.
- **Private to the poster, totals only.** `my_app_stats` checks the account itself and never
  returns device ids, accounts or times. The records stay closed.
- **Devices, not install records.** The TV app records updates and reinstalls too. A device counts
  once per app, on the day of its first install. Clearing FreeSail's data makes a new device.
- **Not proof.** Install records need no account, so they can be faked. Nothing public uses these numbers.
- **Not included:** page views and opens of the installed app. Neither is recorded, and adding them
  would be a new kind of tracking.
- **Limit:** apps posted from a TV belong to that TV's own account, so the website can't show them.
