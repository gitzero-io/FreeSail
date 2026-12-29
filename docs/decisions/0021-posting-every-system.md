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
1. **The checker** (this change): the worker's `/inspect/file`.
2. Saving what it finds, and the rule above. 3. The posting page. 4. Noticing new versions.

Nothing calls `/inspect/file` yet, so step 1 changes nothing for anyone.

## The checker
- **It reads, never runs.** The file type comes from the contents. A file named like something else,
  a web page, a document or a library is refused.
- **Windows:** exe, msi, msix. **macOS:** dmg, pkg. **Linux:** AppImage, deb, rpm, flatpak. **Any:**
  a zip, tar.gz or tar.zst with a program in it, or the program itself.
- **Processor:** from the program when it says, else from the file name, else the poster chooses.
  Many Windows installers are 32-bit programs for a 64-bit app, so there the name wins.
- **Signatures are not verified.** Anyone can attach one with any name in it, so `downloads.signed_by`
  stays empty until a later step verifies them, and the page says "unsigned" or nothing.
- **A clean scan isn't a promise.** Pages say no threats were found, never that a file is safe.

## Not yet
- Java files, browser extensions, scripts, tar.xz, 7z, snap, and files over the worker's 300 MB limit.
- VirusTotal's terms and daily limits have to be checked before posting opens to everyone.
