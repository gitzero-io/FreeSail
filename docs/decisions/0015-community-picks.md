# 0015: Community picks

**Replaced by 0035:** the picks are chosen by the owner now.

**Decided:** 2026-12-22, for FreeSail 1.0 (priority 4 of the owner's plan).
Migration: `20261224001000_community_picks.sql`.

A row on Home ranked by everything people tell FreeSail: likes, stars, written reviews,
"Is it working?" reports and installs. It's the same for everyone; what one TV likes doesn't
change it (that is priority 5).

- **Different from "Most liked":** that row and the charts count likes only. The TV also leaves
  out the apps already shown in "Most liked" above it.
- **Two people at least:** two likes or two ratings, so one person can't put an app there.
- **Trouble keeps an app out:** mostly broken, or badly rated.
- **Installs count least and are capped.** They need no account, so they're easy to fake. Their
  number isn't returned to clients.
- **Computed when asked for.** With about a hundred apps that's quick; a stored score can come later.

The weights are in the migration. The TV app hides the row if the function is missing or fails, so
the migration and the app can go out in either order.
