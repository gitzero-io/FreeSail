# 0018: Verified badges

> The rules for **Verified Developer** below are replaced by [0029](0029-developer-check.md).

**Decided:** 2026-12-27. The owner asked for a badge for people signed in with an account, and a
separate one for developers who connect an account and post their own apps, like XDanfr.
Migration: `20261227002000_verified_badges.sql`.

| Badge | Who | Where |
|---|---|---|
| **Verified user** | Signed in with GitHub (not a TV's anonymous account) | "Posted by a verified user" on the app's page; next to their reviews |
| **Verified Developer** | Signed in, their GitHub account owns the app's repository **and** its file, and a moderator confirmed them | The app's page, on the TV and the website |

- **"User" says nothing about the app.** It reads "Posted by…", so it can't be taken for the developer's.
- **Why a moderator too:** anyone can put someone else's app in a repository of their own. GitHub alone
  can't tell those apart, and this badge is what people trust before installing.
- **Per app:** a verified developer who posts someone else's app gets "user" there. Modified versions
  never get "developer".
- The GitHub name comes from `auth.identities`, not the metadata a user can edit.
- **Not covered yet:** developers on GitLab, Codeberg or their own site; accounts owned by a GitHub
  *organization*; and TVs, which have no sign-in, so reviews written there have no badge.

## For moderators
As a moderator or the service role (see `../runbooks/reviews.md`):
- **Who is waiting:** `select * from public.developer_candidates();`
- **Confirm:** `select public.verify_developer('<app_id>');` Check that the repository isn't a copy or fork first.
- **Take it back:** `select public.unverify_developer('<app_id>');`

The TV app and the website show no badge if the function is missing, so they can go out in either order.
