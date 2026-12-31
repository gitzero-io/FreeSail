# 0041: Developers claim apps FreeSail added

**Decided:** 2026-12-31, asked for by the owner (first case: Smut, on GitLab). Migration: `20261231014000_app_claims.sql`.
Builds on the developer check of [0029](0029-developer-check.md).

**The link to send:** `https://gitzero-io.github.io/FreeSail/store/#/claim/<code>`. An app's page also asks
"Did you make this app?" while nobody owns it.

1. **Sign in with GitHub.** Also for GitLab projects: that is the only sign-in the website has.
2. **Prove it.** Their own GitHub repository is enough. Otherwise a one-time code in `freesail.txt`: in the top folder of
   the GitHub or GitLab project, or in `.well-known` on the website. The place is the listed file's; for F-Droid builds,
   games and other systems it is the project page FreeSail noted.
3. **A person approves,** after a phone alert ("FreeSail: app claimed"). Then the app is theirs: numbers under My posts,
   updates by posting, and for an Android app the Verified Developer badge for that signing key.

**Not possible**
- An app somebody else posted. It has an owner, and taking it away needs a person to look at both sides.
- Files on shared sites, or attached to a comment on GitLab (`/uploads/`): anyone can put them there.
- 18+ apps can be claimed, but their pages show no badge.

## For moderators
As the service role (see `../runbooks/reviews.md`):
- **Who is waiting:** `select * from public.app_claims_waiting();`
- **Yes:** `select public.approve_app_claim('<app_id>', '<user_id>');` Look at `facts` and the project first: the proof
  shows who controls the project the file comes from, not who wrote the app.
- **No:** `select public.refuse_app_claim('<app_id>', '<user_id>');` They can't ask again for that app.

## Going live
Edge Function `ingest` first, **then** the migration, then `landing/store/index.html`. The older function would look
for a GitLab project's code at the same name on GitHub.
