# 0014: Star ratings and reviews

**Decided:** 2026-12-22, for FreeSail 1.0 (priority 1 of the owner's plan).
Migrations: `20261223001000_reviews.sql`, `20261223002000_review_by_phone.sql`.
**Changed by the owner:** the stars and the text became one step on the phone; then the remote got the
stars back (`20261224003000_rate_from_tv.sql`), so rating needs no phone. Writing still does.

## Shape

One row in `public.reviews` per account and app: the stars, and optionally the text.
A unique constraint makes a second rating a change to the first.

| Part | Written by | Protected by |
|---|---|---|
| Stars | The TV's remote (`rate_app`, which uses `save_review` and keeps the text) | A 1-5 check, rate limits; no client may write the table |
| Stars and text | The phone page, through the Edge Function (`save_review`) | Content filter, a 1-5 check, rate limits; no client may write the table |
| Average and count | A trigger on `reviews` | No client may write them; repaired nightly |

The remote sets the stars. For text, the TV shows a QR code; the phone page starts with the stars already
given. The hand-off is the one notes use: same page, same endpoints, same pairing table.
The pairing names the report or the app it's for.

## Choices

- **A name is optional** (changed by the owner, `20261224005000_review_names_and_breakdown.sql`). It's typed
  on the phone, filtered like the text, and belongs to that review: accounts stay anonymous, so it proves
  nothing about who wrote it. Moderators can see the account.
- **Brand names are allowed** in reviews, as in notes. Links, blocked terms and 18+ words aren't.
- **Limits:** 10 ratings a minute, 50 a day, and 10 apps in an account's first day.
  Accounts are free, so the last one limits how far one person can push an average.
- **The TV asks for the app to be installed** before showing the code, like working reports. The server
  can't check this: installs are recorded without an account.
- **Hiding hides the text, not the stars.** The lock is kept per account and app, so deleting the
  review and writing it again doesn't bring it back.
- **A report never hides a review by itself.** Free accounts would make that easy to abuse. The
  first report on a review sends the owner a phone alert; a person decides.

## On the website

**Decided:** 2026-12-28, by the owner: ratings were coming in slowly, so the website takes them too.

- **One press on a star saves it.** Words and a name are optional, after that.
- **No sign-in.** The first rating makes an account without a name, like a TV's, kept in that browser.
  Just looking at a page makes none. Signed in with GitHub, the review shows "Verified user".
- **The same path as the TV and the phone page:** `rate_app` for stars, a review pairing and
  `/ingest/note` for words. So the same filter, limits and moderation, and nothing new on the server.
- **The risk:** a private window is a new account, so one person can rate an app several times, and
  the website can't ask for the app to be installed. Supabase limits new accounts per network. If it is
  abused, ask for GitHub: in `reviewsBox`, call `FS.signIn()` when `FS.user()` is null.
- **18+ apps too, since 2026-12-29, by the owner.** Only on the website: the TV shows no ratings there.
  Their reviews go through the same filter, so 18+ words are still refused. `private.takes_reviews`
  decides it; `is_public_app` still keeps 18+ apps out of likes, sharing, charts and Top rated.
- **On shared links too** (`a/<code>/`): the same box, from `landing/js/reviews.js` and `css/reviews.css`.

## Rolling out

1. Push the migration. TVs and the website already out there ignore the new columns.
2. Deploy the Edge Function, then the phone page.
3. Release the TV app. It asks for the new columns, so it must come last.

Moderation: `docs/runbooks/reviews.md`.
