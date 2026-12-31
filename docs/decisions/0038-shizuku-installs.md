# 0038: Installing through Shizuku

Date: 2026-12-31

The owner wants Shizuku as a way to install. Shizuku is a separate, free app that people start themselves (with wireless
debugging, a computer or root). Apps it allows can then use Android's own install tool, which doesn't ask each time.

- **Off until turned on** in Settings, Installing apps. Shizuku then asks the person too. If Shizuku isn't on the device,
  Settings only says where to get it.
- **Every check stays.** File hash, package name, version and signer are checked first, by the same code, and the bytes are
  hashed again on their way to Android. Only Android's question is skipped.
- **Nothing extra is asked of Android:** no older version over a newer one, no permissions granted up front, no Android
  checks switched off, and only for the person using FreeSail (`--user`).
- **A small helper does it** (`ShellInstaller`, in a process Shizuku starts): create, fill, finish or drop an install
  session. It runs Android's `pm` tool, which has worked the same way since Android 7, so no hidden Android code is used.
- **The normal installer takes over** when Shizuku isn't running, hasn't allowed FreeSail, or fails before Android was told
  to install. If the answer gets lost after that, FreeSail looks whether the app is there and never installs twice.
- **FreeSail's own updates keep Android's question.** They close FreeSail, which shouldn't happen without a yes.
- **Not in the Google Play build** (`BuildConfig.SHIZUKU`, and the provider is disabled there).
- **After a restart** of the device Shizuku usually has to be started again; Settings says so.
