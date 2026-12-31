# 0042: Download APKs from the website

**Decided:** 2026-12-31, asked for by the owner. Website only: no migration.

- **Every Android app's page has "Download APK"**, TV apps too. Before, those only had the code for the TV (0019).
  Without a choice it gives the file for all processors, else 32-bit ARM for a TV app
  (many TVs with a 64-bit chip run a 32-bit Android) and 64-bit ARM for phones.
- **Downloads** lists the current version's build per processor and up to 5 older versions, from the same public
  tables as the TV (0039). Builds appear once they are scanned.
- **Older versions only from GitHub releases, with a clean scan.** TiviMate, Surfshark and RetroGuide Player keep one
  address for whatever is newest, so their "older version" would download the new file.
- **FreeSail itself:** the newest for Android 10 and up, 0.8.5 for Android 6 to 9.

## Limits
- A file downloaded in a browser isn't checked by FreeSail. The TV compares it with the scanned file; here the page
  shows the SHA-256 and says so. That is why the code for the TV stays the main button.
- A browser doesn't say which processor it runs on, so the visitor picks.
- 18+ apps have the button behind their question and PIN, but no list of builds or older versions: the public tables
  leave 18+ apps out.
- These downloads aren't counted as installs.
