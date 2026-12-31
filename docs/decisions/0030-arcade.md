# 0030: Arcade, one place for games

Date: 2026-12-31

## Decision

The owner wants browser games to be played inside FreeSail, and not a games category besides it.

- **Arcade is the only page for games** on the website (`#/arcade`): "Play now" for the browser, "Install" for a system.
  The Games button in Apps, the card on Home and older links lead there. Games still show in Apps under All and in search.
- **The Web section only counts what isn't a game,** so it's closed until there is such a project.
- **A game runs from its maker's own site,** in a frame (`#/play/<code>`). FreeSail copies nothing. The frame can't reach
  FreeSail's page or sign-in, can't move the page elsewhere, and gets no camera or microphone.
- **Only games on the list `PLAYS` in `landing/store/index.html` open in the player,** by short code and exact address,
  so a changed address never opens in it by itself. To add one: the site doesn't refuse frames (`X-Frame-Options`,
  `frame-ancestors`), the owner decided it may (asking its maker is the rule; terms that forbid it settle it), and it was played in the player on a computer and a phone width.
  Others open in a new tab.
- **Opening the player counts as a page view** for the poster's numbers (0016).
- 18+ games stay out of Arcade; they're under 18+ in Apps.

## Later
- The TV app keeps its Games category until browser games were tried with a remote.
- What a game saves inside the player can be separate from what it saves on its own site: browsers keep the two apart.
- Rapid Tide is the first. Its site allows frames; its maker hasn't been asked yet. Too Close waits for Spawnite's answer.
- 2026-12-31: twelve more, picked from Vibe Jam 2025 and 2026 and well-known games. Eight open in the player: their sites
  allow frames and no terms were found on their start pages; their makers haven't been asked. WenWare's terms forbid frames; VibeSail and
  2048 refuse them; fly.pieter.com checks that you're human first. Those four open in a new tab. Left out: sites that run
  copies of commercial games, and Fanto's Mega-Mart, which moved to another site.
