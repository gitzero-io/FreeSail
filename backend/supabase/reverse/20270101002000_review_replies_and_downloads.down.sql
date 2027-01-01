-- Undo 20270101002000. Replies and website download counts are deleted.
-- Put the website back first: it asks for app_downloads and may_reply, but works without them.
begin;
drop function public.app_downloads(uuid);
delete from private.app_events where kind = 'download';
delete from private.app_event_totals where kind = 'download';
alter table private.app_events drop constraint app_events_kind_check;
alter table private.app_events add constraint app_events_kind_check
  check (kind in ('view', 'open', 'ask', 'ask_rate', 'ask_later'));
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
  if p_kind is null or p_kind not in ('view', 'open', 'ask', 'ask_rate', 'ask_later') or not public.is_public_app(p_app_id) then return; end if;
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
drop function public.app_reviews(uuid, int, timestamptz, uuid);
create or replace function public.app_reviews(p_app_id uuid, p_limit integer DEFAULT 20, p_before timestamp with time zone DEFAULT NULL::timestamp with time zone, p_before_id uuid DEFAULT NULL::uuid)
 RETURNS TABLE(id uuid, stars integer, body text, created_at timestamp with time zone, updated_at timestamp with time zone, author text, verified boolean)
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select r.id, r.stars::int, r.body, r.created_at, r.updated_at, r.author, private.github_login(r.user_id) is not null
  from public.reviews r
  where r.app_id = p_app_id
    and r.body is not null
    and private.takes_reviews(p_app_id)
    and not exists (select 1 from private.review_locks l where l.user_id = r.user_id and l.app_id = r.app_id)
    and (p_before is null or p_before_id is null or (r.updated_at, r.id) < (p_before, p_before_id))
  order by r.updated_at desc, r.id desc
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$function$
;
revoke execute on function public.app_reviews(uuid, int, timestamptz, uuid) from public;
grant execute on function public.app_reviews(uuid, int, timestamptz, uuid) to anon, authenticated;
drop function public.remove_review_reply(uuid);
drop function public.reply_to_review(uuid, text);
drop function public.may_reply(uuid);
drop table private.review_replies;
drop table private.review_reply_events;
drop function private.alert_review_reply();
commit;
