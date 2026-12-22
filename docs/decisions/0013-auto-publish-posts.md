# 0013: Posts go live by themselves unless they may be a duplicate or a fake

**Decided:** 2026-12-21, by the owner.

## Rule

Every app is scanned. Any app may be listed unless it's a duplicate or a fake.

| Situation | Result |
|---|---|
| Same file, or a version that isn't newer | Refused, as before |
| Scan not finished | Waits, then goes live by itself |
| 3 or more engines call the file malicious | Refused, or held if found later |
| 1 or 2 engines object | Goes live; held if VirusTotal had never seen the file |
| Look-alike name or icon, changed copy of a listed app, brand name | A person decides |
| Update to an app that was rejected | A person decides |
| Near-match with a blocked term | A person decides |
| First post, unchecked photos, update posted by someone other than the owner | Goes live |

Any reason not named in `private.review_holds` holds the post.
Files new to VirusTotal still need two clean results an hour apart (decision 0003).
Tracker updates keep their own switch (decision 0005).

## Known gaps

- No service checks photos for nudity, so photos on new posts go live unseen.
- Nothing checks whether an app streams content without a license. Such an app is
  handled after a report, with `remove_app`.

## Switching it off

`update private.post_settings set auto_publish = false;` sends every post to a person again.

## Look-alike names

A listed name of several words now has to appear as whole words: "New TV Browser"
was held as a look-alike of "TV Bro". One-word names still match anywhere.
