# 0029: Is the poster the app's developer?

**Decided:** 2026-12-30, asked for by the owner. Migration: `20261230007000_developer_check.sql`.
Replaces the Verified Developer rule of [0018](0018-verified-badges.md); "Verified user" is unchanged.

## How it works
1. **Proof.** The poster, signed in with GitHub, shows they control where the listed file comes from:

   | File comes from | Proof |
   |---|---|
   | Their own GitHub account | Checked by itself when the app goes live, by account number, not name |
   | Another GitHub repository (an organization's) | `freesail.txt` in its top folder, holding their one-time code |
   | A website | `https://<site>/.well-known/freesail.txt`, holding the code |

   The place is taken from the listed file, never typed in. Redirects aren't followed. Files on shared
   sites (Dropbox, FreeSail's own uploads and so on) can't be proved this way yet.
2. **Signs of a copy** are noted: a fork, the same package under another key, the same key from another
   poster, a name or icon like another app's.
3. **A person confirms each app**, after a phone alert ("FreeSail: developer to confirm").
4. **The badge is tied to the signing key.** A version signed with another key has no badge, and the
   proof starts over.

Posters see where they stand under **My posts** on the website ("Did you make these apps?").

**Why a person still decides:** the proof shows who controls the place the file comes from. Someone can
put another developer's app in their own repository or site, and no check can rule that out.

**What changed for people already confirmed:** they keep the badge on the apps that had it. New apps are
confirmed one by one; before, one confirmation covered everything they posted later.

## For moderators
As the service role (see `../runbooks/reviews.md`):
- **Who is waiting:** `select * from public.developer_candidates();`
- **Yes:** `select public.verify_developer('<app_id>');` Look at `facts` and the repository first: its
  age, who writes the code, and whether the name belongs to someone else.
- **No, or take it back:** `select public.unverify_developer('<app_id>');` The poster can't ask again; a moderator can still say yes later.

## Going live
Edge Function `ingest`, then the migration, then `landing/store/index.html`. In between, nothing breaks:
the job gets a 404 and the page hides the section. The TV app needs no update.

**Since [0041](0041-app-claims.md):** GitLab projects can hold the code too, and apps FreeSail added can be claimed.
**Not covered yet:** claiming an app someone else posted, and Codeberg.
