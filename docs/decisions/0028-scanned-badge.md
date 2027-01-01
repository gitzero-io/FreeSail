# 0028: "Scanned" badge

**Decided:** 2026-12-30, from the owner's action list; possible since [0027](0027-scan-gate.md).

- The app page on the website, its download rows and the shared-link page link to VirusTotal's page for
  exactly the listed file. The link is made from the file's SHA-256, so it needs no new data.
- **Clean** says "Scanned". **One or two hits** says so next to it. An unfinished scan shows no badge.
- The line to use: "New Android apps are scanned with VirusTotal before they're listed. See the report
  yourself." Never "virus-free" or "guaranteed safe": a scan can miss things.
- "A person reviewed it" is gone from the website and the TV app: posts with one or two hits publish
  themselves (decision 0013), so it wasn't always true.
- Only a file has a badge. Web apps and store links have none.

The TV wording ships with the next TV release. The website goes live by copying `landing/store/index.html`,
`landing/a/index.html` and `landing/post/index.html` to gh-pages; the "Share pages" job then remakes each app's page.
