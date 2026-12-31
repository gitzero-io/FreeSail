# Switching on the update tracker

The tracker finds new versions of listed apps (decisions 0004 and 0005). Until it is started it only logs them.
Run these in the Supabase SQL editor, or ask Claude to run them after you say yes.

## 1. Start it, with you approving each update
```sql
select private.start_tracker();
```
It creates the account "FreeSail updates", which nobody can sign in to, and queues again what was found so far. Files are
read one every 10 minutes and scanned one every 5, so about 40 updates take most of a day. Nothing goes live by itself.

## 2. See what is waiting
```sql
select a.name, a.package_name, l.version_name as listed, v.version_name as new, public.scan_policy(v.id) as scan, p.review_reasons
from public.posts p join public.versions v on v.id = p.version_id join public.apps a on a.id = p.app_id
left join public.versions l on l.id = a.latest_version_id
where p.user_id = private.tracker_user() and p.status = 'review' order by a.name;
```
`publish`: clean. `wait`, `wait_second_check`: not scanned yet. `review`: an engine objects. A reason with
`tracker_hold`: the file changed name, so it may be another build.

## 3. Publish the ones you approve
```sql
select * from private.publish_tracked(array['org.example.app', 'org.example.other']);
```
Only clean updates that aren't held are published, whatever is in the list. It returns what it published.

## 4. Later: automatic
```sql
update private.tracker_settings set autopublish = true, updated_at = now();
```
Then an update publishes itself if it has the same package and signer, a higher version, a clean scan and no hold, at
most once a day per app. Everything else still waits for you.

## Stop
```sql
update private.tracker_settings set autopublish = false, updated_at = now();   -- back to approving each one
update private.tracker_settings set tracker_user_id = null, updated_at = now(); -- back to only logging
```
A bad version: `select private.withdraw_version('<version id>', '<reason>');` ([rollback](rollback.md)).

## Not followed
Ente Auth and Thunderbird (their projects publish two apps in one place), and apps whose link names a version on the
developer's own site, such as Kodi, VLC, Firefox and RetroArch.

Apps somebody posts from GitHub or F-Droid are followed from the day they go live. To stop that for one, set
`enabled = false` on its row in `app_sources`. Apps FreeSail adds still need a source in their migration.
