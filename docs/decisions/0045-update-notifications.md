# 0045 Notifications about updates

Date: 2027-01-01. Status: proposed. Asked for by the owner. TV app only; nothing changes on the server.

## Why
FreeSail showed "Update available" and rang its bell only while it was open. Nobody opens an app store to look for updates.

## Decision
- **Once a day**, also while FreeSail is closed, it compares the installed apps with the catalog and shows one
  notification: "2 updates available", with the names. It includes FreeSail's own update. Opening it leads to My apps.
- **Each version is announced once.** What was seen in FreeSail isn't announced, and opening FreeSail takes the
  notification away. It makes no sound.
- **Only real updates:** a higher version from the same developer, the rule for the badge. Nothing is downloaded or
  installed by itself. 18+ apps are never named: they aren't in the list the check reads.
- **Android's permission:** phones from Android 13 on ask. FreeSail asks once, when there is a first update to tell about;
  after a no, only the switch in Settings asks again. Google TV (Android 16) grants it without a question.
- **Settings, Notifications** turns it off; the daily check stops too.
- Android's own JobScheduler runs the check: no new library, and it survives a restart of the TV.

## Limits
- A TV shows notifications in its side panel, not over a film.
- Android decides the exact time. Some TV makers stop background work; then the badge and the bell remain.
- Apps whose files have a different signer than the listing get no notification, as with the badge.

## Undo
Remove `UpdateCheckJob` and its manifest entry; the saved job is dropped by Android with the next version.
