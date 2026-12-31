-- Undo 20261231009000: favorites and reports count again. Miles for sharing and installing are taken back; the others stay.
begin;
delete from private.miles where kind in ('shared', 'shipmate', 'installed');
drop function public.credit_share(text, text);
drop function public.earn_install(uuid);
alter table private.miles drop constraint miles_kind_check;
alter table private.miles add constraint miles_kind_check check (kind in ('first_aboard', 'good_post', 'right_report'));
create or replace function private.award_miles()
returns int
language plpgsql
volatile
security definer
set search_path = ''
as $$
declare
  given int := 0;
  n int;
begin
  -- Favoriting everything new must not pay: only someone's first five favorites of a week (from Monday, UTC) count,
  -- of those they still have.
  insert into private.miles (user_id, kind, app_id, miles)
  select l.user_id, 'first_aboard', l.app_id, 50
  from (
    select k.user_id, k.app_id,
      row_number() over (partition by k.app_id order by k.created_at, k.user_id) as place,
      count(*) over (partition by k.app_id) as everyone,
      row_number() over (partition by k.user_id, date_trunc('week', k.created_at at time zone 'UTC') order by k.created_at, k.app_id) as pick
    from public.likes k
  ) l
  join public.apps a on a.id = l.app_id
  where l.place <= 3 and l.everyone >= 6 and l.pick <= 5
    and a.status = 'live' and not a.is_adult and a.owner_id is distinct from l.user_id
  on conflict do nothing;
  get diagnostics n = row_count; given := given + n;

  insert into private.miles (user_id, kind, app_id, miles)
  select a.owner_id, 'good_post', a.id, 100
  from public.apps a
  where a.owner_id is not null and a.status = 'live' and not a.is_adult
    and (select count(distinct i.device_id) from public.installs i where i.app_id = a.id and i.user_id is distinct from a.owner_id) >= 10
  on conflict do nothing;
  get diagnostics n = row_count; given := given + n;

  insert into private.miles (user_id, kind, app_id, miles)
  select distinct r.user_id, 'right_report', r.app_id, 100
  from public.reports r join public.apps a on a.id = r.app_id
  where a.owner_id is distinct from r.user_id and (
    (r.kind = 'broken' and exists (select 1 from private.version_withdrawals w where w.version_id = r.version_id and w.withdrawn_at > r.created_at))
    or (r.kind = 'abuse' and a.status = 'removed' and a.updated_at > r.created_at))
  on conflict do nothing;
  get diagnostics n = row_count; given := given + n;
  return given;
end;
$$;
drop table private.share_credits;
commit;
