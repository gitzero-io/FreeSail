# 0022: Send to my TV

**Decided:** 2026-12-29, by the owner: a button on the website that puts an app on their TV.
Migration: `20261229004000_send_to_tv.sql`.

**Switched off 2026-12-29**, by the owner, for now. The website has no button, and `landing/tv/` says so. The TV app
hides it from the version after 0.13.0 on (`SEND_TO_TV`). The database part and `js/tv.js` stay, unused. To bring it
back: set `SEND_TO_TV` to true, restore `store/`, `a/` and `tv/index.html` from commit 6bdb649, and release the TV app first.

## How it works
1. **Link once.** On the TV, Settings → Send apps to this TV shows an 8-digit code and a QR code. The browser
   types or scans it on `landing/tv/` and gets a secret token for that one TV (`js/tv.js`, localStorage).
2. **Send.** App pages have "Send to my TV". A shared link has it too, in a browser that is linked.
3. **Confirm.** FreeSail on the TV asks: Install or Not now. Focus starts on Not now. Android then asks as always.

## Why like this
- **Not by finding TVs on the network:** browsers don't allow websites that. With a link, the TV can be anywhere.
- **No account.** The token is all the browser has, and all it can do is ask that TV about a live FreeSail app.
- **FreeSail must be open.** The TV asks every 10 seconds while it's on screen, and only if something is linked.
  What was sent waits up to 7 days.
- **18+ apps** are asked about without name or icon, and open behind the TV's question and PIN. The Google Play
  build puts them aside.

## Limits
- Codes: 8 digits, 15 minutes, one browser each. Wrong codes: 10 per network and 300 in all per 10 minutes.
- 10 browsers a TV (the longest unused goes); 20 different sends an hour. The server keeps only a hash of the token.
- Either side can unlink; what that browser sent and nobody answered goes too.

## Rolling out
1. The migration. Nothing uses it yet.
2. A TV release with this. Older versions have no code to show.
3. Only then the website: `js/tv.js`, `tv/index.html`, `store/index.html` and `a/index.html`.
