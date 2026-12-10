#!/usr/bin/env python3
"""Write landing/version.json for FreeSail's self-updater, from the signed APK.

Usage: python3 tv-app/scripts/make_version_json.py <FreeSail.apk> "<one-line notes>"

The version, size and SHA-256 are read from the file itself (version via
aapt2 from the Android SDK), so nothing is typed by hand. The download URL
points at that version's GitHub release, so it never changes once published.
Publish the release FIRST, then the website: a TV that sees version.json
before the release exists would fail to download (harmlessly, but needlessly).
"""
import glob, hashlib, json, os, re, subprocess, sys

REPO = "gitzero-io/FreeSail"
OUT = os.path.join(os.path.dirname(__file__), "..", "..", "landing", "version.json")

def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    apk, notes = sys.argv[1], sys.argv[2].strip()
    if len(notes) > 300:
        sys.exit("notes must be at most 300 characters (the app ignores longer ones)")
    tools = sorted(glob.glob(os.path.expanduser("~/Library/Android/sdk/build-tools/*/aapt2")))
    if not tools:
        sys.exit("aapt2 not found in the Android SDK")
    badging = subprocess.run([tools[-1], "dump", "badging", apk], capture_output=True, text=True, check=True).stdout
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging)
    if not m or m.group(1) != "app.freesail.tv":
        sys.exit("not a FreeSail APK")
    data = open(apk, "rb").read()
    info = {
        "version_code": int(m.group(2)),
        "version_name": m.group(3),
        "url": f"https://github.com/{REPO}/releases/download/v{m.group(3)}/FreeSail.apk",
        "sha256": hashlib.sha256(data).hexdigest(),
        "size": len(data),
        "notes": notes,
    }
    with open(OUT, "w") as f:
        json.dump(info, f, indent=2)
        f.write("\n")
    print(json.dumps(info, indent=2))

if __name__ == "__main__":
    main()
