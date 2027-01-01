# Moderating reviews

The first report on a review sends a phone alert ("FreeSail: review reported").

These need a moderator or the service role. From SQL on the hosted project, act as the service
role inside one `do` block or transaction:

```sql
begin;
select set_config('request.jwt.claims', '{"role":"service_role"}', true);
select * from public.reported_reviews();
commit;
```

- `body` is the text now; `reported_body` is what it said when it was last reported.
- **Hide the text:** `select public.moderate_review('<review_id>', true);` The stars still count,
  and that account can't write another review of that app.
- **Keep it, or bring it back:** `select public.moderate_review('<review_id>', false);`

Either one settles the review's open reports.

**Replies** (decision 0043): each new one sends a phone alert ("FreeSail: reply to a review"). Read it on the app's page.
To take one away, as the service role like above: `select public.remove_review_reply('<review_id>');`

To take out a fake rating altogether, delete its row from `public.reviews`; the average follows.

If one app's average moves suddenly, look at when its ratings came in and how old the accounts are:

```sql
select date_trunc('hour', r.created_at) as hour, count(*), round(avg(r.stars), 1) as stars,
       count(*) filter (where r.created_at - u.created_at < interval '1 day') as new_accounts
from public.reviews r join public.users u on u.id = r.user_id
where r.app_id = '<app_id>' group by 1 order by 1 desc limit 48;
```

## Posts for Windows, macOS, Linux, iOS and the web

`approve_post` and `reject_post` work for these too (decision 0021). A post can hold several downloads:

```sql
select p.id as post, a.name, a.source_url, p.review_reasons, d.platform, d.arch, d.format, d.url,
       d.scan_status, d.scan_hits, d.scan_report_url
from public.posts p join public.apps a on a.id = p.app_id join public.downloads d on d.post_id = p.id
where p.status = 'review' order by p.created_at;
```

`not_project_owner`: check that the link is the project's own. `link_only`: open the page.
`engines_object:n`: read the scan report. `scan_stuck`: `select public.retry_download_scans('<post>');`

Open or close posting for everyone: `update private.post_settings set other_systems = true;` (or `false`).
