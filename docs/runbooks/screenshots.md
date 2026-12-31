# Automatic screenshots

What was added lately:

```sql
select a.name, a.short_code, c.repo, c.checked_at, c.urls
from private.screenshot_checks c join public.apps a on a.id = c.app_id
where c.outcome = 'found' order by c.checked_at desc limit 20;
```

- **Take an app's off, for good:** `select private.remove_auto_screenshots('12345');`
- **Look again now:** `update private.screenshot_checks set next_check_at = now() where app_id = '<app_id>';`
- **Stop everything:** `select cron.unschedule('freesail-screenshots');`

First time: apply the migration, then `supabase functions deploy screenshots`. It needs the `SCAN_SECRET` and `GITHUB_TOKEN`
secrets, which `ingest` already uses.
