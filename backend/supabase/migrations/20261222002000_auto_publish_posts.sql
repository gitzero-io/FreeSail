-- Automatic publishing of user posts (decision 0013).
--
-- The owner's rule (2026-12-21): every app is scanned, and any app may be
-- listed unless it's a duplicate or a fake. So a post goes live by itself once
-- its malware scan has finished, unless a reason in private.review_holds()
-- needs a person. Duplicates are refused earlier (classify_submission), and
-- flagged files never go live.
--
-- Off switch: update private.post_settings set auto_publish = false;
-- Tracker updates are not affected (their reason, tracker_update, holds).
-- Reverse script: backend/supabase/reverse/20261222002000_auto_publish_posts.down.sql

create table private.post_settings (
  id            boolean primary key default true check (id),
  auto_publish  boolean not null default true
);
insert into private.post_settings default values;
alter table private.post_settings enable row level security; -- no policies: definer functions only
revoke all on private.post_settings from public, anon, authenticated;

-- The reasons that need a person. Everything not listed here holds the post,
-- so a new kind of reason is held until someone decides otherwise.
--   update_by_non_owner: an update must carry the app's own signature, so it's genuine
--   scanner_hits:        one or two engines, usually a false alarm (3 or more is flagged)
--   malware_scan_pending: not a decision, just waiting (may_auto_publish checks the scan)
create function private.review_holds(p_reasons text[])
returns text[]
language sql
immutable
set search_path = ''
as $$
  select coalesce(array_agg(r), '{}'::text[])
  from unnest(p_reasons) r
  where r not in ('first_post', 'human_review', 'images_unchecked', 'update_by_non_owner', 'malware_scan_pending')
    and r not like 'scanner\_hits:%';
$$;

create function private.may_auto_publish(p_version_id uuid, p_reasons text[])
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce((select s.auto_publish from private.post_settings s), false)
    and cardinality(private.review_holds(p_reasons)) = 0
    -- 'review' = scanned, one or two engines object
    and public.scan_policy(p_version_id) in ('publish', 'review');
$$;

-- After a scan result: publish the post that was waiting for it.
create function private.auto_publish_version(p_version_id uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  po record;
begin
  select p.* into po from public.posts p
  where p.version_id = p_version_id and p.status = 'review' for update;
  if not found or not private.may_auto_publish(p_version_id, po.review_reasons) then
    return false;
  end if;
  -- The app may have been taken down while its update waited.
  if po.kind = 'update' and not exists (
       select 1 from public.apps a where a.id = po.app_id and a.status = 'live') then
    return false;
  end if;
  update public.posts set status = 'live', reviewed_at = now() where id = po.id;
  update public.versions set status = 'live' where id = p_version_id;
  if po.kind <> 'update' then
    update public.apps set status = 'live' where id = po.app_id;
  end if;
  update public.users set approved_post_count = approved_post_count + 1 where id = po.user_id;
  return true;
end;
$$;

-- As in 20261209000600_ingest_rules.sql, except: live or review is decided by
-- may_auto_publish, and only an unfinished scan counts as pending.
create or replace function public.confirm_post(p_post_id uuid, p_user_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  po         record;
  ver        record;
  ap         record;
  other      record;
  reasons    text[];
  new_status public.listing_status;
  code       text;
  k          public.post_kind;
begin
  select * into po from public.posts where id = p_post_id for update;
  if not found or po.user_id <> p_user_id then
    raise exception using errcode = 'P0001', message = 'post_not_found';
  end if;
  if po.status <> 'draft' then
    raise exception using errcode = 'P0001', message = 'post_not_draft',
      detail = format('This post is already %s.', po.status);
  end if;

  select * into ver from public.versions where id = po.version_id;
  select * into ap  from public.apps where id = po.app_id for update;
  if ver.id is null or ap.id is null then
    raise exception using errcode = 'P0001', message = 'post_not_found';
  end if;
  if ver.scan_status = 'flagged' then
    raise exception using errcode = 'P0001', message = 'malware_flagged';
  end if;

  k := po.kind;
  reasons := po.review_reasons;

  if (select u.approved_post_count from public.users u where u.id = p_user_id) = 0 then
    reasons := reasons || 'first_post'::text;
  end if;
  if ver.scan_status = 'pending' then
    reasons := reasons || 'malware_scan_pending'::text;
  end if;

  -- Race: another listing with this package went public after our draft was
  -- classified as new. Then this one is a modified version of it.
  if k = 'new_app' then
    select a2.id into other
    from public.apps a2
    where a2.package_name = ap.package_name and a2.id <> ap.id and a2.status <> 'draft'
    order by (a2.modified_of_app_id is null) desc, a2.created_at
    limit 1;
    if found then
      update public.apps set modified_of_app_id = other.id where id = ap.id;
      k := 'modified';
      reasons := reasons || 'modified_version'::text;
    end if;
  end if;

  reasons := private.dedup(reasons);

  if k <> 'update' and ap.short_code is null then
    if po.requested_code is not null then
      code := public.claim_custom_code(po.requested_code, 'app', ap.id, p_user_id);
    else
      code := public.allocate_short_code('app', ap.id);
    end if;
  else
    code := ap.short_code;
  end if;

  new_status := case when private.may_auto_publish(ver.id, reasons) then 'live' else 'review' end;

  update public.posts set status = new_status, kind = k, review_reasons = reasons where id = po.id;
  update public.versions set status = new_status where id = ver.id;
  if k <> 'update' then
    update public.apps set status = new_status where id = ap.id;
  end if;
  if new_status = 'live' then
    update public.users set approved_post_count = approved_post_count + 1 where id = p_user_id;
  end if;

  return jsonb_build_object('status', new_status, 'short_code', code, 'app_id', ap.id,
                            'kind', k, 'review_reasons', to_jsonb(reasons));
end;
$$;

-- As in 20261217001000_scan_policy.sql, plus: publish the post that waited.
create or replace function public.record_scan(p_version_id uuid, p_status public.scan_status, p_hits int)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if p_status = 'pending' then
    return;
  end if;
  if p_hits is null or p_hits < 0 then
    raise exception using errcode = '22023', message = 'invalid_scan_hits';
  end if;
  update public.versions
  set scan_status = p_status, scan_checked_at = now(), scan_hits = p_hits,
      scan_report_url = 'https://www.virustotal.com/gui/file/' || file_sha256
  where id = p_version_id;
  if not found then
    return;
  end if;
  insert into private.scan_results (version_id, status, hits) values (p_version_id, p_status, p_hits);
  update public.posts
  set review_reasons = array_remove(array_remove(review_reasons, 'malware_scan_pending'), 'scan_stuck')
    || case p_status
         when 'flagged' then array['malware_flagged:' || p_hits]
         when 'unknown' then array['scanner_hits:' || p_hits]
         else '{}'::text[]
       end
    -- A brand-new file that some engines already object to: a person decides.
    || case when p_status = 'unknown' and exists (
              select 1 from public.versions v where v.id = p_version_id and v.scan_unseen)
         then array['new_file_scanner_hits'] else '{}'::text[] end
  where version_id = p_version_id and status in ('draft', 'review');
  if p_status = 'flagged' then
    perform private.alert_flagged_live(p_version_id, p_hits);
  end if;
  perform private.auto_publish_version(p_version_id);
end;
$$;

-- ---------------------------------------------------------------- look-alikes
-- "New TV Browser" was held as a look-alike of "TV Bro", because the letters
-- "tvbro" appear in it. A name of several words now has to appear as whole
-- words. A one-word name still matches anywhere ("KodiPlus" is held for Kodi).
create function private.name_words(p_text text)
returns text
language sql
immutable
strict
set search_path = ''
as $$
  select ' ' || coalesce(string_agg(nullif(public.normalize_name(w), ''), ' ' order by i), '') || ' '
  from regexp_split_to_table(p_text, '[^[:alnum:]@$]+') with ordinality as x(w, i);
$$;

create function private.name_contains(p_n text, p_words text, p_part_n text, p_part_words text)
returns boolean
language sql
immutable
set search_path = ''
as $$
  select strpos(p_n, p_part_n) > 0
    and (trim(p_part_words) !~ ' ' or strpos(p_words, p_part_words) > 0);
$$;

create or replace function public.find_lookalikes(
  p_name       text,
  p_package    text,
  p_icon_phash bigint,
  p_user_id    uuid
)
returns table (app_id uuid, name text, short_code text, match text)
language sql
stable
security definer
set search_path = ''
as $$
  with candidate as (
    select public.normalize_name(p_name) as n, private.name_words(p_name) as w
  ),
  other as (
    select a.id, a.name, a.short_code::text as short_code, a.icon_phash,
           public.normalize_name(a.name) as n, private.name_words(a.name) as w
    from public.apps a
    where a.status in ('live', 'review')
      and a.package_name <> p_package
      and a.owner_id is distinct from p_user_id
  )
  select o.id, o.name, o.short_code,
         case when name_match then 'name' else 'icon' end
  from other o, candidate c,
  lateral (
    select
      (least(length(c.n), length(o.n)) >= 3
        and extensions.levenshtein(c.n, o.n)
            <= case when least(length(c.n), length(o.n)) >= 5 then 2 else 1 end)
      or
      (least(length(c.n), length(o.n)) >= 4
        and (private.name_contains(c.n, c.w, o.n, o.w) or private.name_contains(o.n, o.w, c.n, c.w)))
      as name_match,
      (p_icon_phash is not null and o.icon_phash is not null
        and bit_count((p_icon_phash # o.icon_phash)::bit(64)) <= 8)
      as icon_match
  ) m
  where m.name_match or m.icon_match;
$$;

-- ---------------------------------------------------------------- alerts
-- Alert the owner only about posts that need a person, including one that
-- starts to need one while waiting (flagged, or a scan that never finished).
drop trigger posts_alert_review_queue_insert on public.posts;
drop trigger posts_alert_review_queue_update on public.posts;

create function private.needs_person(p_status public.listing_status, p_reasons text[])
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select p_status = 'review'
    and (cardinality(private.review_holds(p_reasons)) > 0
      or not coalesce((select s.auto_publish from private.post_settings s), false));
$$;

create function private.alert_needs_person()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if private.needs_person(new.status, new.review_reasons)
     and (tg_op = 'INSERT' or not private.needs_person(old.status, old.review_reasons)) then
    perform private.send_review_alert(new);
  end if;
  return null;
end;
$$;

-- The body of alert_review_queue (20261215001000_review_alerts.sql), unchanged.
create function private.send_review_alert(p_post public.posts)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  topic text;
  app   record;
begin
  select decrypted_secret into topic from vault.decrypted_secrets where name = 'freesail_ntfy_topic';
  if topic is null then
    return;
  end if;

  select a.name, a.package_name into app from public.apps a where a.id = p_post.app_id;

  perform net.http_post(
    url := 'https://ntfy.sh',
    headers := jsonb_build_object('content-type', 'application/json'),
    body := jsonb_build_object(
      'topic', topic,
      'title', 'FreeSail: ' || case p_post.kind
          when 'new_app' then 'new app' when 'update' then 'app update'
          else 'modified version' end || ' in review',
      'message', format('%s (%s)', coalesce(app.name, '?'), coalesce(app.package_name, '?'))
        || case when cardinality(p_post.review_reasons) > 0
             then E'\n' || array_to_string(p_post.review_reasons, ', ') else '' end,
      'tags', jsonb_build_array('inbox_tray')
    ),
    timeout_milliseconds := 10000
  );
  return;
exception when others then
  raise warning 'review alert not sent: %', sqlerrm;
  return;
end;
$$;
drop function private.alert_review_queue();

create trigger posts_alert_needs_person
after insert or update of status, review_reasons on public.posts
for each row execute function private.alert_needs_person();

revoke execute on function private.review_holds(text[]) from public, anon, authenticated;
revoke execute on function private.may_auto_publish(uuid, text[]) from public, anon, authenticated;
revoke execute on function private.auto_publish_version(uuid) from public, anon, authenticated;
revoke execute on function private.name_words(text) from public, anon, authenticated;
revoke execute on function private.name_contains(text, text, text, text) from public, anon, authenticated;
revoke execute on function private.needs_person(public.listing_status, text[]) from public, anon, authenticated;
revoke execute on function private.alert_needs_person() from public, anon, authenticated;
revoke execute on function private.send_review_alert(public.posts) from public, anon, authenticated;
