# 0014: Star ratings and reviews

**Decided:** 2026-12-22, for FreeSail 1.0 (priority 1 of the owner's plan).
Migration: `20261223001000_reviews.sql`.

## Shape

One row in `public.reviews` per account and app: the stars, and optionally the text.
A unique constraint makes a second rating a change to the first.

| Part | Written by | Protected by |
|---|---|---|
| Stars | The TV, with `rate_app` | Row level security, a 1-5 check, rate limits |
| Text | The phone page, through the Edge Function | Content filter; no client may write the column |
| Average and count | A trigger on `reviews` | No client may write them; repaired nightly |

The phone hand-off is the one notes use: same page, same endpoints, same pairing table.
The pairing says whether it's for a note or a review.

## Choices

- **No names.** Accounts are anonymous TV accounts, so reviews show stars, text and date only,
  like "Is it working?" notes. Moderators can see the account.
- **Brand names are allowed** in reviews, as in notes. Links, blocked terms and 18+ words aren't.
- **Limits:** 10 ratings a minute, 50 a day, and 10 apps in an account's first day.
  Accounts are free, so the last one limits how far one person can push an average.
- **The TV asks for the app to be installed** before rating it, like working reports. The server
  can't check this: installs are recorded without an account.
- **Hiding hides the text, not the stars.** The lock is kept per account and app, so deleting the
  review and writing it again doesn't bring it back.
- **A report never hides a review by itself.** Free accounts would make that easy to abuse. The
  first report on a review sends the owner a phone alert; a person decides.

## Rolling out

1. Push the migration. TVs and the website already out there ignore the new columns.
2. Deploy the Edge Function, then the phone page.
3. Release the TV app. It asks for the new columns, so it must come last.

Moderation: `docs/runbooks/reviews.md`.
