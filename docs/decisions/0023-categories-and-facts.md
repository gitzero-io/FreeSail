# 0023: One category per app, and facts to filter by

Date: 2026-12-29

## Decision

- Every app has one category (`apps.category`, from `private.categories`). Each category is in one of the
  nine groups that the TV app shows as chips.
- `search_apps` takes a group or a category. Released TV versions send a group ("video") and keep working.
- `catalog_apps` also returns the category, its group, the facts and when the app was last updated.
- Tags have one spelling for the same thing (`private.clean_tags`). Tags nobody listed stay as they are.
- A new app gets its category from its tags. New tags move it, unless somebody chose its category.
  An 18+ app is never in Kids.
- Facts: `tv_ready`, `open_source`, `price` (free, extras, paid) and `needs_account`. Null means nobody
  knows, and then no filter shows the app.
- `search_apps` has a filter list, `p_only` (tv, open, free, noaccount), for the TV app, which loads a page
  at a time. An unknown filter is refused. Released versions don't send it.
- On the TV, a second row of chips opens under a group with more than one category. A category opened from
  Home or Search starts without filters. (Cards on Home still don't count 18+ apps; the chips do.)

## Why

Categories were whatever tags matched: 32 of 150 apps were in two or more, four were in none, and
"players" and "player" were different tags. Tools and Video were too big to look through.

## Not done yet

- New posts start with unknown facts (only `tv_ready` is read from the APK).
