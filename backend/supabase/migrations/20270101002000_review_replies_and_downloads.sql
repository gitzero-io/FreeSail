-- Replies to reviews, and a public download count (decision 0043).

-- ---------------------------------------------------------------- replies
-- One per review. Goes with the review, and with the account that wrote it.
create table private.review_replies (
  review_id  uuid primary key references public.reviews (id) on delete cascade,
  user_id    uuid not null references public.users (id) on delete cascade,
  body       text not null check (char_length(body) between 2 and 500),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
alter table private.review_replies enable row level security; -- no policies: definer functions only
revoke all on private.review_replies from public, anon, authenticated;

-- Each save, so that editing and removing don't get around the limit.
create table private.review_reply_events (
  user_id uuid not null references public.users (id) on delete cascade,
  at      timestamptz not null default now()
);
create index review_reply_events_user_idx on private.review_reply_events (user_id, at);
alter table private.review_reply_events enable row level security;
revoke all on private.review_reply_events from public, anon, authenticated;

-- Whose app it is, signed in with GitHub: null, 'user' (posted it) or 'developer' (the badge).
create function public.may_reply(p_app_id uuid)
returns text
language sql
stable
security definer
set search_path = ''
as $$
  select public.app_badge(a.id) from public.apps a
  where a.id = p_app_id and a.owner_id = auth.uid() and private.takes_reviews(a.id);
$$;

-- Saves or changes the answer to a written review of your own app; empty text takes it back.
-- Errors (P0001): review_not_found (gone, hidden or without words), not_your_app, reply_length, reply_link, reply_rate_limited
create function public.reply_to_review(p_review_id uuid, p_text text)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  me     uuid := auth.uid();
  v_text text := btrim(regexp_replace(coalesce(p_text, ''), '[[:space:][:cntrl:]]+', ' ', 'g'));
  r      record;
begin
  select x.id, x.app_id, x.user_id, x.body into r from public.reviews x where x.id = p_review_id;
  if not found or r.body is null
     or exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id) then
    raise exception using errcode = 'P0001', message = 'review_not_found';
  end if;
  if me is null or public.may_reply(r.app_id) is null then
    raise exception using errcode = 'P0001', message = 'not_your_app';
  end if;
  if v_text = '' then
    delete from private.review_replies p where p.review_id = r.id;
    return;
  end if;
  if char_length(v_text) not between 2 and 500 then
    raise exception using errcode = 'P0001', message = 'reply_length';
  end if;
  -- As in reviews and in notes to users (send_bottle): no addresses.
  if v_text ~* '(://|www\.|[a-z0-9-]\.(com|net|org|io|app|dev|gg|tv|me|co|xyz|link|ly|info|site|online|shop|to|ru|cc)\M|@[a-z0-9])' then
    raise exception using errcode = 'P0001', message = 'reply_link';
  end if;
  perform pg_advisory_xact_lock(hashtext('freesail-review-replies'), hashtext(me::text));
  if (select count(*) from private.review_reply_events e where e.user_id = me and e.at > now() - interval '1 day') >= 50 then
    raise exception using errcode = 'P0001', message = 'reply_rate_limited';
  end if;
  delete from private.review_reply_events e where e.user_id = me and e.at <= now() - interval '1 day';
  insert into private.review_reply_events (user_id) values (me);
  insert into private.review_replies as p (review_id, user_id, body) values (r.id, me, v_text)
  on conflict (review_id) do update set user_id = excluded.user_id, body = excluded.body, updated_at = now();
end;
$$;

-- Moderators: takes a reply away (docs/runbooks/reviews.md).
create function public.remove_review_reply(p_review_id uuid)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
begin
  perform private.require_staff();
  delete from private.review_replies p where p.review_id = p_review_id;
  if not found then
    raise exception using errcode = 'P0001', message = 'reply_not_found';
  end if;
end;
$$;

-- Tells the owner's phone that there is a new reply to look at. Best effort, like the other alerts.
create function private.alert_review_reply()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  topic text;
  app   text;
begin
  select decrypted_secret into topic from vault.decrypted_secrets where name = 'freesail_ntfy_topic';
  if topic is null then return null; end if;
  select a.name into app from public.reviews r join public.apps a on a.id = r.app_id where r.id = new.review_id;
  perform net.http_post(
    url := 'https://ntfy.sh',
    headers := jsonb_build_object('content-type', 'application/json'),
    body := jsonb_build_object('topic', topic, 'title', 'FreeSail: reply to a review', 'message', coalesce(app, '?'),
                               'tags', jsonb_build_array('speech_balloon')),
    timeout_milliseconds := 10000
  );
  return null;
exception when others then
  raise warning 'review reply alert not sent: %', sqlerrm;
  return null;
end;
$$;
create trigger review_replies_alert after insert on private.review_replies
  for each row execute function private.alert_review_reply();

-- As it was, plus the reply. Only from whoever has the app now: after a claim, the old one's are gone.
-- TVs that don't know the new columns ignore them.
drop function public.app_reviews(uuid, int, timestamptz, uuid);
create function public.app_reviews(p_app_id uuid, p_limit integer default 20, p_before timestamptz default null, p_before_id uuid default null)
returns table (id uuid, stars integer, body text, created_at timestamptz, updated_at timestamptz, author text, verified boolean,
               reply text, replied_at timestamptz, reply_by text)
language sql
stable
security definer
set search_path = ''
as $$
  select r.id, r.stars::int, r.body, r.created_at, r.updated_at, r.author, private.github_login(r.user_id) is not null,
         p.body, p.updated_at, case when p.body is not null then b.badge end
  from public.reviews r
  join public.apps a on a.id = r.app_id
  cross join lateral (select public.app_badge(a.id) as badge offset 0) b
  left join private.review_replies p on p.review_id = r.id and p.user_id = a.owner_id and b.badge is not null
  where r.app_id = p_app_id
    and r.body is not null
    and private.takes_reviews(p_app_id)
    and not exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)
    and (p_before is null or p_before_id is null or (r.updated_at, r.id) < (p_before, p_before_id))
  order by r.updated_at desc, r.id desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$$;

-- ---------------------------------------------------------------- downloads
-- Pressing Download on the website, once per app, visitor and day. Counted like page views: nothing that leads to a person.
alter table private.app_events drop constraint app_events_kind_check;
alter table private.app_events add constraint app_events_kind_check
  check (kind in ('view', 'open', 'ask', 'ask_rate', 'ask_later', 'download'));

-- As it was (20261229007000), plus 'download'.
create or replace function public.record_app_event(p_app_id uuid, p_kind text, p_visitor uuid default null)
returns void
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  today date := (now() at time zone 'utc')::date;
  who   uuid := p_visitor;
begin
  if p_kind is null or p_kind not in ('view', 'open', 'ask', 'ask_rate', 'ask_later', 'download') or not public.is_public_app(p_app_id) then return; end if;
  if who is null then
    if private.request_ip() is null then return; end if;
    who := substr(private.daily_code('visitor|' || p_app_id || '|' || private.request_ip() || '|'
                  || coalesce(private.request_header('user-agent'), '')), 1, 32)::uuid;
  end if;

  update private.app_events e
  set n = case when p_kind = 'open' then least(e.n + 1, 20) else 1 end
  where e.app_id = p_app_id and e.day = today and e.kind = p_kind and e.visitor = who;
  if found then return; end if;

  if not private.within_guard(p_kind || '|' || p_app_id, 50) then return; end if;
  insert into private.app_events (app_id, day, kind, visitor, surface)
  values (p_app_id, today, p_kind, who, case when p_visitor is null then 'web' else 'tv' end)
  on conflict do nothing;
end;
$$;

-- Everything downloaded through FreeSail: installs and updates by the TV app, each version once per device as in
-- my_app_stats, and downloads from the website. Null for what has no file (a link, a browser game) or isn't public.
create function public.app_downloads(p_app_id uuid)
returns bigint
language sql
stable
security definer
set search_path = ''
as $$
  select (select count(*) from (select distinct i.device_id, i.version_id from public.installs i where i.app_id = p_app_id) x)
       + (select coalesce(sum(t.n), 0) from private.app_event_totals t where t.app_id = p_app_id and t.kind = 'download')
       -- The days that aren't in the totals yet.
       + (select count(*) from private.app_events e where e.app_id = p_app_id and e.kind = 'download'
            and not exists (select 1 from private.app_event_totals t where t.app_id = e.app_id and t.day = e.day and t.kind = e.kind))
  where public.is_public_app(p_app_id)
    and (exists (select 1 from public.versions v where v.app_id = p_app_id and v.status = 'live')
      or exists (select 1 from public.downloads d where d.app_id = p_app_id and d.status = 'live' and d.kind = 'file'));
$$;

-- ---------------------------------------------------------------- who may run what
revoke execute on function public.may_reply(uuid), public.reply_to_review(uuid, text) from public, anon;
grant execute on function public.may_reply(uuid), public.reply_to_review(uuid, text) to authenticated;
revoke execute on function public.remove_review_reply(uuid) from public, anon;
grant execute on function public.remove_review_reply(uuid) to authenticated, service_role;
revoke execute on function private.alert_review_reply() from public, anon, authenticated;
revoke execute on function public.app_reviews(uuid, int, timestamptz, uuid), public.app_downloads(uuid) from public;
grant execute on function public.app_reviews(uuid, int, timestamptz, uuid), public.app_downloads(uuid) to anon, authenticated;
