-- "Send to my TV" (decision 0022): link a browser to a TV once with a code from the TV, then send
-- it apps from the website. FreeSail on the TV shows what was sent; the person there says yes.
--
-- The browser holds a secret token for that one TV and needs no account. All it can do is put a
-- live FreeSail app in front of whoever is at the TV. Only the token's hash is kept here.

create table private.tv_codes (
  tv_user    uuid primary key references public.users (id) on delete cascade,
  code       text not null unique check (code ~ '^[0-9]{8}$'),
  expires_at timestamptz not null
);

create table private.tv_links (
  id           uuid primary key default gen_random_uuid(),
  tv_user      uuid not null references public.users (id) on delete cascade,
  token_hash   bytea not null unique,
  browser      text not null check (char_length(browser) between 1 and 40),
  created_at   timestamptz not null default now(),
  last_used_at timestamptz
);
create index tv_links_user_idx on private.tv_links (tv_user, created_at);

create table private.tv_sends (
  id          uuid primary key default gen_random_uuid(),
  tv_user     uuid not null references public.users (id) on delete cascade,
  link_id     uuid not null references private.tv_links (id) on delete cascade,
  app_id      uuid not null references public.apps (id) on delete cascade,
  created_at  timestamptz not null default now(),
  answered_at timestamptz
);
-- The same app sent twice is one question on the TV.
create unique index tv_sends_open_idx on private.tv_sends (tv_user, app_id) where answered_at is null;
create index tv_sends_user_idx on private.tv_sends (tv_user, created_at);
create index tv_sends_link_idx on private.tv_sends (link_id);
create index tv_sends_app_idx on private.tv_sends (app_id);

-- Wrong codes, for the guessing limits. Apart from pairing_failures, so neither can use up the other's.
create table private.tv_link_failures (
  ip text not null,
  at timestamptz not null default now()
);
create index tv_link_failures_at_idx on private.tv_link_failures (at);

alter table private.tv_codes enable row level security;
alter table private.tv_links enable row level security;
alter table private.tv_sends enable row level security;
alter table private.tv_link_failures enable row level security;
revoke all on private.tv_codes, private.tv_links, private.tv_sends, private.tv_link_failures from public, anon, authenticated;

-- What a TV can install with FreeSail: a live Android app with a live version that isn't made for phones.
create function private.fits_tv(p_app_id uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.apps a
    join public.versions v on v.id = a.latest_version_id and v.status = 'live'
    where a.id = p_app_id and a.status = 'live' and a.package_name is not null and a.tv_ready is not false);
$$;

-- ---------------------------------------------------------------------------
-- The TV
-- ---------------------------------------------------------------------------
-- A code for one browser, good for 15 minutes. A new one replaces the last.
create function public.start_tv_link()
returns table (code text, expires_at timestamptz)
language plpgsql volatile security definer set search_path = '' as $$
declare
  v_user uuid := auth.uid();
  v_code text;
  i      int := 0;
begin
  if v_user is null then
    raise exception using errcode = 'P0001', message = 'not_signed_in';
  end if;
  delete from private.tv_codes c where c.tv_user = v_user or c.expires_at <= now();
  loop
    v_code := lpad((('x' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 8))::bit(32)::bigint % 100000000)::text, 8, '0');
    begin
      return query insert into private.tv_codes as c (tv_user, code, expires_at)
        values (v_user, v_code, now() + interval '15 minutes') returning c.code, c.expires_at;
      return;
    exception when unique_violation then
      i := i + 1;
      if i > 20 then raise; end if;
    end;
  end loop;
end;
$$;

create function public.my_tv_links()
returns table (id uuid, browser text, created_at timestamptz, last_used_at timestamptz)
language sql stable security definer set search_path = '' as $$
  select l.id, l.browser, l.created_at, l.last_used_at
  from private.tv_links l where l.tv_user = auth.uid() order by l.created_at desc;
$$;

-- What that browser sent and nobody answered goes with it.
create function public.unlink_tv(p_link_id uuid) returns void
language sql volatile security definer set search_path = '' as $$
  delete from private.tv_links l where l.id = p_link_id and l.tv_user = auth.uid();
$$;

-- What waits for an answer, oldest first; a week at most. An 18+ app comes without its name and
-- icon: this shows before the TV has asked for the PIN.
create function public.tv_inbox()
returns table (id uuid, app_id uuid, name text, icon_url text, is_adult boolean, browser text, sent_at timestamptz)
language sql stable security definer set search_path = '' as $$
  select s.id, s.app_id, case when not a.is_adult then a.name end, case when not a.is_adult then a.icon_url end,
         a.is_adult, l.browser, s.created_at
  from private.tv_sends s
  join private.tv_links l on l.id = s.link_id
  join public.apps a on a.id = s.app_id
  where s.tv_user = auth.uid() and s.answered_at is null and s.created_at > now() - interval '7 days'
    and private.fits_tv(s.app_id)
  order by s.created_at
  limit 10;
$$;

create function public.answer_tv_send(p_send_id uuid) returns void
language sql volatile security definer set search_path = '' as $$
  update private.tv_sends s set answered_at = now()
  where s.id = p_send_id and s.tv_user = auth.uid() and s.answered_at is null;
$$;

-- ---------------------------------------------------------------------------
-- The browser
-- ---------------------------------------------------------------------------
-- The token for the TV that shows this code; null for a wrong or old one. (Not an error: that
-- would undo the count of wrong tries.)
create function public.link_tv(p_code text, p_browser text default null) returns text
language plpgsql volatile security definer set search_path = '' as $$
declare
  v_ip      text := coalesce(private.request_ip(), '');
  v_token   text := replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', '');
  v_browser text := left(btrim(regexp_replace(coalesce(p_browser, ''), '[^[:alnum:] .()-]', '', 'g')), 40);
  v_tv      uuid;
begin
  if (select count(*) from private.tv_link_failures f where f.ip = v_ip and f.at > now() - interval '10 minutes') >= 10
     or (select count(*) from private.tv_link_failures f where f.at > now() - interval '10 minutes') >= 300 then
    raise exception using errcode = 'P0001', message = 'tv_link_rate_limited';
  end if;
  delete from private.tv_codes c where c.code = p_code and c.expires_at > now() returning c.tv_user into v_tv;
  if v_tv is null then
    insert into private.tv_link_failures (ip) values (v_ip);
    delete from private.tv_link_failures f where f.at < now() - interval '1 hour';
    return null;
  end if;
  insert into private.tv_links (tv_user, token_hash, browser)
  values (v_tv, sha256(convert_to(v_token, 'UTF8')), coalesce(nullif(btrim(v_browser), ''), 'Browser'));
  -- Ten browsers a TV; the ones unused longest go.
  delete from private.tv_links l where l.id in (
    select x.id from private.tv_links x where x.tv_user = v_tv
    order by coalesce(x.last_used_at, x.created_at) desc, x.id offset 10);
  return v_token;
end;
$$;

create function public.tv_linked(p_token text) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from private.tv_links l where l.token_hash = sha256(convert_to(coalesce(p_token, ''), 'UTF8')));
$$;

create function public.forget_tv(p_token text) returns void
language sql volatile security definer set search_path = '' as $$
  delete from private.tv_links l where l.token_hash = sha256(convert_to(coalesce(p_token, ''), 'UTF8'));
$$;

-- Errors (P0001): tv_not_linked, app_not_for_tv, tv_send_rate_limited
create function public.send_to_tv(p_token text, p_app_id uuid) returns void
language plpgsql volatile security definer set search_path = '' as $$
declare
  l record;
begin
  update private.tv_links x set last_used_at = now()
   where x.token_hash = sha256(convert_to(coalesce(p_token, ''), 'UTF8'))
   returning x.id, x.tv_user into l;
  if not found then
    raise exception using errcode = 'P0001', message = 'tv_not_linked';
  end if;
  if private.fits_tv(p_app_id) is not true then
    raise exception using errcode = 'P0001', message = 'app_not_for_tv';
  end if;
  perform pg_advisory_xact_lock(hashtext('freesail-tv-sends'), hashtext(l.tv_user::text));
  delete from private.tv_sends s where s.tv_user = l.tv_user and s.created_at < now() - interval '7 days';
  update private.tv_sends s set created_at = now(), link_id = l.id
   where s.tv_user = l.tv_user and s.app_id = p_app_id and s.answered_at is null;
  if found then return; end if;
  if (select count(*) from private.tv_sends s where s.tv_user = l.tv_user and s.created_at > now() - interval '1 hour') >= 20 then
    raise exception using errcode = 'P0001', message = 'tv_send_rate_limited';
  end if;
  insert into private.tv_sends (tv_user, link_id, app_id) values (l.tv_user, l.id, p_app_id);
end;
$$;

revoke all on function private.fits_tv(uuid) from public, anon, authenticated;
revoke all on function public.start_tv_link(), public.my_tv_links(), public.unlink_tv(uuid), public.tv_inbox(), public.answer_tv_send(uuid),
  public.link_tv(text, text), public.tv_linked(text), public.forget_tv(text), public.send_to_tv(text, uuid) from public, anon, authenticated;
grant execute on function public.start_tv_link(), public.my_tv_links(), public.unlink_tv(uuid), public.tv_inbox(), public.answer_tv_send(uuid) to authenticated;
grant execute on function public.link_tv(text, text), public.tv_linked(text), public.forget_tv(text), public.send_to_tv(text, uuid) to anon, authenticated;
