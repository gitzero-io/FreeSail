# 0039: Other builds and older versions of an app

**Decided:** 2026-12-31, for issue #125. Migration: `20261231012000_version_builds.sql`. Edge Function: `builds`.

A version lists one file. Many projects publish one per processor, and a good part of the catalog lists only the
arm64 one, which a 32-bit TV (some Shields and most Fire TV sticks) can't install.

## How it works
1. **Found.** A job every 10 minutes looks at the GitHub release a listed file is in. A file there is another build
   when its name is the same apart from the processor. Two files for one processor can't be told apart, so neither counts.
2. **Read.** The worker reads each one. It must have the listing's package name and signer.
3. **Scanned.** Like any file: clean, and twice an hour apart when it is new to VirusTotal. A build that even one
   engine objects to isn't offered. The scans use the daily quota of files for other systems.
4. **Offered.** Only then can TVs see it (`version_builds`). It is hidden with its version and app.

**On the TV** Install takes the listed file, unless this TV can't run it: then the build for its processor, or the
universal one. **Versions** on the app's page lists every file this TV can install, also older versions with a clean scan.
Android doesn't replace an app with an older one, so those are off until the app is uninstalled.

## Limits
- GitHub releases only. F-Droid and websites have no common way to name builds.
- Only the newest version's builds are looked for; older versions keep the ones they had.
- The processor of the listed file comes from its name. Without one in the name, it is taken to run everywhere.
- Some projects give each build its own version code. The TV remembers which listing a build it installed belongs to; a
  build installed some other way can show an update to the version it already is.
- My apps shows an update by the listing's version code, and installs it from the app's page.

**Turning it off:** `select cron.unschedule('freesail-builds');` stops looking.
`update public.version_builds set status = 'removed';` hides all builds, and TVs go back to the listed files.
