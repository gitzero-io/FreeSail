# 0037: Screenshots from the app's own GitHub page

Date: 2026-12-31

The owner wants missing screenshots to be fetched by themselves when an app has a GitHub repository.

- **When:** twice an hour, up to four live apps without pictures. New apps are done within the hour. Nothing found: again
  after 30 days.
- **Which repository:** the one the listed file comes from, else the app's own link. Not a fork (its pictures are usually of
  the original app), and not one that several listed apps share.
- **Which pictures:** up to six. First the ones kept for app stores (TV before phone), then the README's, then files called
  "screenshot". They must be shaped like a screen; logos, badges and drawings are left out by name.
- **Linked at a fixed commit,** so the picture behind a link can't be changed later. FreeSail doesn't keep copies.
- **Never over someone's own pictures,** and never for 18+ apps.
- **Nobody looks first.** A wrong or unfortunate picture can get through (private details, a film poster, a drawing). See what
  was added and take it off: docs/runbooks/screenshots.md.
- **A function of its own** (`screenshots`), so the one that takes files and posts isn't touched. It uses the same cron secret.
