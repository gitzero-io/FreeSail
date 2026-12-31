# 0035: The owner chooses the Crew picks

Date: 2026-12-31. Migration: `20261231008000_crew_picks.sql`.

- **Crew picks are the featured apps:** they fill the big rotating banner on Home, in the owner's order, up to 8.
  The row further down is gone.
- **Only the owner's choice.** Favorites don't fill in. A section without any picks (Windows, say) shows its top
  favorites or newest apps there, without the "Crew pick" label, so Home never has a hole.
- **Never 18+:** Home doesn't show those (0017, 0020), and the function refuses them. A pick that's removed or
  marked 18+ later goes away by itself.
- **TVs before the next release** keep their row and show the chosen apps there, without the ones in the rows above.

## Changing them
All of them at once, in order, by FreeSail code, in the SQL editor:

    select * from private.set_crew_picks(array['55201', '32601']);

It answers with the new list. A code that can't be picked is named, and then nothing changes. Home shows it within
a few minutes.
