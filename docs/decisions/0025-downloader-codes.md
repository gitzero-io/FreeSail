# 0025: Downloader codes

Date: 2026-12-29

## Decision

- Someone types the code they know from the **Downloader** app, on the TV's "Enter code" screen or in the website's
  search, and FreeSail opens that app's page.
- FreeSail keeps its own list, `private.downloader_codes`. It never opens a code's link: **anyone can make a
  Downloader code for any file**, so an unknown code installs nothing. The answer suggests posting the app.
- A code goes on the list when the developer publishes it on their own page **and** its link leads to their own app.
  Both, because release notes are full of numbers that are other people's codes.
- A number that is a FreeSail code and a Downloader code shows both apps. FreeSail won't hand out a number on the list
  (`reserved_codes`), so this stays rare.
- Not for 18+ apps, like FreeSail's own codes.

- `search_apps` finds them as well, so the TV's Search does too, whatever its version.

## Adding one

    insert into private.downloader_codes (code, app_id) select '1234567', id from public.apps where short_code = '12345';

`lookup_codes` gives everything a number opens. `lookup_code`, which TVs up to 0.14.0 use, gives the first of those,
so they understand Downloader codes without an update.

Left out: codes for other builds (SmartTube beta 79015) and for a developer's other apps. mpvNova and EPGStation Player
make a new code for every release, so theirs go out of date.
