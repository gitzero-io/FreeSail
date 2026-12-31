# 0040: The apps on a TV, as a code

**Decided:** 2026-12-31, for issue #126. Migration: `20261231013000_app_lists.sql`.

**My apps › Installed › Set up another TV with these apps** gives a code of 7 digits. Entered on another TV under
**Code**, it shows the same list: what's missing there first, one press from installing.

- **Off until turned on.** Nothing about installed apps is sent before that. **Stop sharing** forgets the list.
- **The code stays the same**, also after stopping and starting again. The sharing TV saves the list a few seconds
  after an app is installed or removed.
- **No sign-in.** The list belongs to the TV's own account, like favorites.
- **What the code gives away:** which FreeSail apps are on that TV, not whose it is. Codes are random, but 7 digits
  can be guessed by trying, so the dialog says that anyone with the code can see the list.
- 18+ apps, apps that aren't on FreeSail and withdrawn apps are left out.

**Limits**
- App settings and sign-ins aren't copied: Android doesn't let one app read another's.
- Android asks about each install, unless Shizuku is on.
- Clearing FreeSail's data gives the TV a new account and so a new code. The old one keeps its last list.
- TVs up to 0.17.0 answer such a code with "Stacks are coming soon".
- The website doesn't open these codes yet.
