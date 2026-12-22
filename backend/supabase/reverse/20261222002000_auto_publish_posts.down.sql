-- Reverses migrations/20261222002000_auto_publish_posts.sql (decision 0013).
-- Run by hand, only if automatic publishing has to be taken out. To pause it,
-- use the off switch in private.post_settings instead. Live posts stay live.
drop trigger posts_alert_needs_person on public.posts;
drop function private.alert_needs_person();
drop function private.send_review_alert(public.posts);
drop function private.needs_person(public.listing_status, text[]);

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
  if ver.scan_status in ('pending', 'unknown') then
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

  new_status := case when cardinality(reasons) > 0 then 'review' else 'live' end;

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
  where version_id = p_version_id and status in ('draft', 'review');
  if p_status = 'flagged' then
    perform private.alert_flagged_live(p_version_id, p_hits);
  end if;
end;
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
    select public.normalize_name(p_name) as n
  ),
  other as (
    select a.id, a.name, a.short_code::text as short_code, a.icon_phash,
           public.normalize_name(a.name) as n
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
        and (strpos(c.n, o.n) > 0 or strpos(o.n, c.n) > 0))
      as name_match,
      (p_icon_phash is not null and o.icon_phash is not null
        and bit_count((p_icon_phash # o.icon_phash)::bit(64)) <= 8)
      as icon_match
  ) m
  where m.name_match or m.icon_match;
$$;

drop function private.auto_publish_version(uuid);
drop function private.may_auto_publish(uuid, text[]);
drop function private.review_holds(text[]);
drop function private.name_contains(text, text, text, text);
drop function private.name_words(text);
drop table private.post_settings;

create function private.alert_review_queue()
returns trigger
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
    return null;
  end if;

  select a.name, a.package_name into app from public.apps a where a.id = new.app_id;

  perform net.http_post(
    url := 'https://ntfy.sh',
    headers := jsonb_build_object('content-type', 'application/json'),
    body := jsonb_build_object(
      'topic', topic,
      'title', 'FreeSail: ' || case new.kind
          when 'new_app' then 'new app' when 'update' then 'app update'
          else 'modified version' end || ' in review',
      'message', format('%s (%s)', coalesce(app.name, '?'), coalesce(app.package_name, '?'))
        || case when cardinality(new.review_reasons) > 0
             then E'\n' || array_to_string(new.review_reasons, ', ') else '' end,
      'tags', jsonb_build_array('inbox_tray')
    ),
    timeout_milliseconds := 10000
  );
  return null;
exception when others then
  raise warning 'review alert not sent: %', sqlerrm;
  return null;
end;
$$;

revoke execute on function private.alert_review_queue() from public, anon, authenticated;

create trigger posts_alert_review_queue_insert
after insert on public.posts
for each row
when (new.status = 'review')
execute function private.alert_review_queue();

-- An update fires it only when the post moves into review.
create trigger posts_alert_review_queue_update
after update of status on public.posts
for each row
when (new.status = 'review' and old.status is distinct from 'review')
execute function private.alert_review_queue();
