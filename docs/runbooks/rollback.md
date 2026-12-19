# Rollback

What to do when something already released has to come back. Android never downgrades an app,
so a rollback stops the harm from spreading. It can't undo installs that already happened.

| Situation | What to do |
|---|---|
| A bad version was published (by the tracker or by a person) | `select private.withdraw_version('<version id>', '<reason>');` in the SQL editor. The version and its post become `removed`, and the reason is logged in `private.version_withdrawals`. The app lists its previous live version again, and the function returns that version's id (null if there is none). Devices that installed the bad version keep it. |
| The tracker misbehaves | Switch off automatic publishing: `update private.tracker_settings set autopublish = false;`. To stop new versions too, set `tracker_user_id = null`. To pause one source: `update public.app_sources set enabled = false where id = '<source id>';`. Withdraw anything it published, as above. To stop all checks: `select cron.unschedule('freesail-source-tracker'); select cron.unschedule('freesail-tracker-inspect');`. |
| A bad FreeSail release | **Fix forward.** Point `updates.json` (and `version.json`, if it lists that release) back at the previous release so nobody else updates, then ship a fix with a **higher** version code. The previous APK on GitHub only helps new installs. |
| A bad migration | Migrations only add things. Each risky one has a reverse script in `backend/supabase/reverse/`: run it by hand, in a transaction, after checking it locally. |
| Limits too strict (likes, rechecks) | The limits are constants in one function each. Change them in a small new migration. Likes: see [like-bursts.md](like-bursts.md). |

## Finding a version
```sql
-- The newest versions of an app, with who posted them
select v.id, v.version_code, v.version_name, v.status, v.scan_status, p.user_id, v.created_at
from public.versions v
join public.apps a on a.id = v.app_id
left join public.posts p on p.version_id = v.id
where a.package_name = '<package>'
order by v.version_code desc limit 5;
```

## Checking afterwards
- `select latest_version_id from public.apps where package_name = '<package>';` points at the version you expect.
- On a TV, the app page shows that version. A device that installed the withdrawn one keeps it. The TV doesn't yet say that the installed version is newer than the one listed.
