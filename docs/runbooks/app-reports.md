# Reported apps

The first report of an app for a reason sends a phone alert ("FreeSail: app reported"); more for the
same reason within a week don't. A report never takes an app down by itself.

As a moderator or the service role (see `reviews.md` for how to act as the service role in SQL):

- **See them:** `select * from public.reported_apps();`
- **Take the app down:** `select public.remove_app('<app_id>');`
- **Settled, clear its reports:** `delete from public.reports where app_id = '<app_id>' and kind = 'abuse';`

Reasons: `malware`, `impersonation` (fake or copied), `illegal_content`, `not_working`, `other`.
