# 0021: Posting apps for every system

**Decided:** 2026-12-28. The owner wants people to post all kinds of apps and software, for every
system in 0019, checked automatically like Android apps.

| Result | What happens |
|---|---|
| Clean, and the poster owns the project | Published |
| Clean, posted by someone else | The owner reviews it |
| An engine objects, or there is no scan result | The owner reviews it |
| Malware, fake or a duplicate | Rejected |
| iPhone and iPad, web (links, nothing to scan) | The owner reviews it |

## Steps
1. **The checker:** the worker's `/inspect/file`.
2. **Saving and deciding:** `20261229001000_project_posts.sql` and `/ingest/project`.
3. **The posting page:** `landing/post/project/`, and `20261229002000_posting_page.sql`.
4. Noticing new versions.

**Closed until the owner opens it.** Only moderators can post for other systems until
`update private.post_settings set other_systems = true;`

## The rule, in detail
- **One post, 1 to 8 downloads,** published together once every file has passed.
- **"Owns the project"** means the poster signed in with the GitHub account that owns the repository,
  and the file is on one of its releases. Copies (forks), organizations, GitLab and own websites go to the owner.
- **Files new to VirusTotal** need two clean results an hour apart, as in 0003.
- **Three or more engines** means malware: refused, or rejected if found later. A rejected file can be
  posted again once the engines change their mind. Small unsigned Windows apps do get false alarms.
- **Duplicates:** the same file, the same store page, or a repository that is already listed (the
  poster is offered to add the file to that listing). A second app from one repository is reviewed.
- **Updates** replace the listed file for the same system, processor and type. Another file under the
  same version number is reviewed.
- **18+ projects** are reviewed: without an Android version they show nowhere yet (0019).
- **Limits:** 10 posts and 20 files a day per person; other systems use at most 150 of the 400 daily
  VirusTotal requests, so Android scans always have room.

## The posting page
- **Its own page,** so posting an Android app stays as it was. The Android page links to it only while
  posting is open to the visitor (`other_systems_open`); otherwise it says "Not open yet".
- **GitHub sign-in is required:** ownership can't be told without it. Posting from a TV's code is Android only.
- **A GitHub link lists the latest release's files.** The browser asks GitHub itself. Checksums, sources
  and Android files are left out. Any other file, a store page or a website is added by link.
- **One file at a time is checked,** and a file with a problem doesn't lose the others.
- **My posts** reads `my_posts`, because the `apps` table hides projects without an Android version.

## Order
Apply the migration, deploy the worker, then the Edge Function. Each works without the next one.
For moderators: `../runbooks/reviews.md`.

## The checker
- **It reads, never runs.** The file type comes from the contents. A file named like something else,
  a web page, a document or a library is refused.
- **Windows:** exe, msi, msix. **macOS:** dmg, pkg. **Linux:** AppImage, deb, rpm, flatpak. **Any:**
  a zip, tar.gz or tar.zst with a program in it, or the program itself.
- **Processor:** from the program when it says, else from the file name, else the poster chooses.
  Many Windows installers are 32-bit programs for a 64-bit app, so there the name wins.
- **Signatures are not verified.** Anyone can attach one with any name in it, so `downloads.signed_by`
  stays empty until a later step verifies them. The page says that FreeSail doesn't check signatures;
  it used to call every file "unsigned", which was wrong for the many that are signed.
- **Projects added by the owner** through a migration have no post. While they are drafts without an
  owner their files are scanned the same way, and a migration publishes the clean ones
  (`20261229010000_six_projects.sql`).
- **A clean scan isn't a promise.** Pages say no threats were found, never that a file is safe.

## Not yet
- Java files, browser extensions, scripts, tar.xz, 7z, snap, and files over the worker's 300 MB limit.
- Icons aren't compared with other apps' icons: only names are.
- An Android version can't be added to a project that started on another system.
- VirusTotal's terms and daily limits have to be checked before posting opens to everyone.
