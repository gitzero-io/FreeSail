# 0043: Replies to reviews, a download count, and the row of facts

**Decided:** 2027-01-01, asked for by the owner. Migration: `20270101002000_review_replies_and_downloads.sql`.
Database and website since 2027-01-01; the TV app from 0.18.0 (see the end).

## Replies
- **Who:** whoever the app belongs to, signed in with GitHub. With the badge it says "Reply from the developer", else
  "Reply from the person who posted this app": many apps are posted by someone who didn't make them.
- **One reply per written review**, 2 to 500 characters, which can be changed or removed. Stars without words can't be answered.
- **No web addresses or @names**, as in reviews and notes to users. There is no check for bad words: unlike a review, it
  comes from a known account, at most 50 a day. The owner gets a phone alert for each new one and can remove it.
- It goes when the review goes or is hidden, and when the app gets another owner.
- The person who wrote the review isn't told. They have no address we know of.

## Download count
- **On every app page with a file**, also on shared links: installs and updates by the TV app (each version once per device) plus
  presses on Download on the website (once per app, visitor and day). Counted like page views, without anything that leads to a person.
- **Only through FreeSail.** Not GitHub's own numbers: those are of all sources, and would say little about FreeSail.
- **Changes decision 0016**, which kept these numbers away from the public, because without accounts they can be faked.
  The limit of 50 a day per app and network stays. Nothing is ranked by this count, and nothing should be.
- Website downloads start at zero on the day this goes live. A press is counted, not a finished download.
- None for 18+ apps, which aren't counted anywhere, and none for links and browser games.
- A poster's own statistics stay as they were: installs on TVs, without website downloads, so they can be lower.

## The row of facts
Under the top of each app's page, like the App Store's: ratings, downloads, category, developer, size.
- **The place in its category** is by rating, in the order of Top rated, and shows from 3 ratings. On 2027-01-01 most categories had one
  or two ratings in all, and "No. 1" would have meant nothing. Before that it shows the category.
- **Language is missing:** FreeSail doesn't know it. Reading it from the APK isn't enough: Android's own libraries bring some
  80 languages along, so nearly every app would claim them.

## More from this developer
At the bottom of an app's page: other apps with the same developer's name. The name is what the poster typed, so it is a hint and
no proof; the badge is. Names FreeSail made up for posters ("user-1a2b3c4d") are left out.

## On the TV (0.18.0)
- The first screen of an app's page has no room for the row, so it's one press down, above What's new and Information. Screenshots,
  reviews and the developer's other apps follow: the App Store's order. Facts in the row aren't repeated under Information.
- Replies can be read on the TV, and written only on the website: a TV's account isn't the one that posted the app.
- The place in the category is counted among the apps with an APK, which is all the TV app knows. The website counts every app.
- Back from one of the developer's other apps returns to its card, and Back again to where the first app was opened.
