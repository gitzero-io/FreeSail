# 0034: Browser extensions

Date: 2026-12-31. The owner asked for a section for them. Migrations: `20261231006000_browser_systems.sql`,
`20261231007000_browser_extensions.sql`.

- **Chrome, Firefox, Edge and Safari are systems** like Windows or iOS, so an extension has one page, one code and one
  set of reviews. One that belongs to an app that's already listed (Bitwarden) joins that app's page.
- **One section for all browsers,** with a filter per browser. A section each would show mostly the same names four times.
- **Links to the browsers' own stores only;** the database refuses any other address. Browsers hardly install
  extensions from elsewhere, and the stores check and update them. FreeSail doesn't scan extensions, and the page says so.
- **The visitor's browser comes first.** Brave, Vivaldi and Opera use Chrome's store. Phones get no suggestion.
- **TVs never see them:** projects without an Android version don't reach the TV app (0019).

## Adding one
Take the store links from the project's own site or code, never from a search: stores have copies with nearly the same
name. Open each and compare the name and the publisher.

## Not yet
- The posting page doesn't take extensions: it needs the store addresses in `_shared/project.ts` and a deploy of `ingest`.
- Extensions aren't tracked: the stores update them.
