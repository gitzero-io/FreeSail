#!/usr/bin/env python3
"""Write the website's update files for FreeSail's self-updater, from the signed APK.

Usage: python3 tv-app/scripts/make_version_json.py <FreeSail.apk> "<one-line notes>" [--bridge] [--min-sdk=29]

  landing/updates.json   read by FreeSail 0.8.5 and newer, which offer a version only to TVs
                         that can install it (min_sdk). Always written.
  landing/version.json   read by 0.8.4 and older. They offer whatever it lists, even to a TV that
                         can't install it. Written only with --bridge, and only for an APK that
                         still runs on Android 6. Otherwise it is left as it is: never delete it,
                         and never point it at a version that needs Android 7.

--min-sdk=N offers the version only from that Android on, when that is later than what the APK
itself needs. It can only raise the limit, and can't be used with --bridge: 0.8.4 and older ignore it.

The version, minimum Android version, size and SHA-256 are read from the file itself (via
aapt2 from the Android SDK), so nothing is typed by hand. The download URL
points at that version's GitHub release, so it never changes once published.
Publish the release FIRST, then the website: a TV that sees an update file
before the release exists would fail to download (harmlessly, but needlessly).
"""
import glob, hashlib, json, os, re, subprocess, sys

REPO = "gitzero-io/FreeSail"
OLDEST_SDK = 23  # Android 6: what the releases that read version.json run on
LANDING = os.path.join(os.path.dirname(__file__), "..", "..", "landing")

def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    flags = [a for a in sys.argv[1:] if a.startswith("--")]
    bridge = "--bridge" in flags
    raised = [int(m.group(1)) for m in (re.fullmatch(r"--min-sdk=(\d+)", f) for f in flags) if m]
    if len(raised) + bridge != len(flags) or len(raised) > 1 or (raised and bridge):
        sys.exit(__doc__)
    if len(args) != 2:
        sys.exit(__doc__)
    apk, notes = args[0], args[1].strip()
    if len(notes) > 300:
        sys.exit("notes must be at most 300 characters (the app ignores longer ones)")
    tools = sorted(glob.glob(os.path.expanduser("~/Library/Android/sdk/build-tools/*/aapt2")))
    if not tools:
        sys.exit("aapt2 not found in the Android SDK")
    badging = subprocess.run([tools[-1], "dump", "badging", apk], capture_output=True, text=True, check=True).stdout
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging)
    if not m or m.group(1) != "app.freesail.tv":
        sys.exit("not a FreeSail APK")
    sdk = re.search(r"^(?:minSdkVersion|sdkVersion):'(\d+)'", badging, re.M)
    if not sdk:
        sys.exit("the APK doesn't say which Android version it needs")
    min_sdk = int(sdk.group(1))
    if raised and raised[0] < min_sdk:
        sys.exit(f"The APK needs API {min_sdk}; --min-sdk can only raise that.")
    min_sdk = max([min_sdk] + raised)
    if bridge and min_sdk > OLDEST_SDK:
        sys.exit(f"This APK needs API {min_sdk}, but FreeSail 0.8.4 and older would offer it to Android 6 (API {OLDEST_SDK}) TVs, "
                 "which can't install it. Nothing was written. Leave out --bridge to write updates.json only.")
    data = open(apk, "rb").read()
    info = {
        "version_code": int(m.group(2)),
        "version_name": m.group(3),
        "url": f"https://github.com/{REPO}/releases/download/v{m.group(3)}/FreeSail.apk",
        "sha256": hashlib.sha256(data).hexdigest(),
        "size": len(data),
        "notes": notes,
        "min_sdk": min_sdk,
    }
    files = ["updates.json"] + (["version.json"] if bridge else [])
    for name in files:
        with open(os.path.join(LANDING, name), "w") as f:
            json.dump(info, f, indent=2)
            f.write("\n")
    print(json.dumps(info, indent=2))
    print("wrote " + " and ".join(files) + ("" if bridge else "; version.json left as it is"), file=sys.stderr)

if __name__ == "__main__":
    main()
