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

To take out a fake rating altogether, delete its row from `public.reviews`; the average follows.

If one app's average moves suddenly, look at when its ratings came in and how old the accounts are:

```sql
select date_trunc('hour', r.created_at) as hour, count(*), round(avg(r.stars), 1) as stars,
       count(*) filter (where r.created_at - u.created_at < interval '1 day') as new_accounts
from public.reviews r join public.users u on u.id = r.user_id
where r.app_id = '<app_id>' group by 1 order by 1 desc limit 48;
```
