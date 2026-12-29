-- Counts the TV app's question for a rating (decision 0024): shown (ask), rated (ask_rate) and
-- "Not now" (ask_later), at most once per app, day and TV, like page views. The same anonymous
-- counters as views and opens; posters don't see them (my_app_stats reads only those two).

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
