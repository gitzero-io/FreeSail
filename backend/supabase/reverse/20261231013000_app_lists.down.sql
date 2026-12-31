-- Undo 20261231013000. The codes stay in short_codes, so none is handed out twice.
begin;
create or replace function public.lookup_codes(p_code text)
returns table (source text, kind public.code_kind, id uuid, name text, icon_url text, short_code text)
language sql
stable
security definer
set search_path = ''
as $$
  with hits as (
    select 1 as place, 'freesail' as source, c.kind, c.ref_id
    from public.short_codes c where c.code = p_code and c.retired_at is null
    union all
    select 2, 'downloader', 'app'::public.code_kind, d.app_id
    from private.downloader_codes d where d.code = p_code
  ), shown as (
    select h.place, h.source, h.kind, a.id, a.name, a.icon_url, a.short_code::text as short_code
    from hits h join public.apps a on h.kind = 'app' and a.id = h.ref_id
    where a.status = 'live' and not a.is_adult and a.package_name is not null
    union all
    select h.place, h.source, h.kind, s.id, s.title, null, s.short_code::text
    from hits h join public.stacks s on h.kind = 'stack' and s.id = h.ref_id
    where s.status = 'live'
  )
  select x.source, x.kind, x.id, x.name, x.icon_url, x.short_code
  from (select distinct on (s.id) s.* from shown s order by s.id, s.place) x
  order by x.place;
$$;
drop function public.app_list(uuid);
drop function public.stop_app_list();
drop function public.save_app_list(uuid[]);
update public.short_codes c set retired_at = now() from private.app_lists l where c.code = l.code and c.retired_at is null;
drop table private.app_lists;
drop function private.retire_app_list_code();
commit;
