-- Downloader codes (decision 0025): the numbers people type in the Downloader app on their TV. Developers print
-- theirs on their pages; typed in FreeSail they open that app here. Nothing is fetched from the code's own link.

create table private.downloader_codes (
  code     public.short_code primary key,
  app_id   uuid not null references public.apps (id) on delete cascade,
  added_at timestamptz not null default now()
);
create index downloader_codes_app_idx on private.downloader_codes (app_id);
alter table private.downloader_codes enable row level security;
revoke all on private.downloader_codes from public, anon, authenticated;

-- FreeSail won't give a new app a number that is a known Downloader code.
create function private.reserve_downloader_code()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.reserved_codes (code, note) values (new.code, 'Downloader code') on conflict do nothing;
  return new;
end;
$$;
revoke execute on function private.reserve_downloader_code() from public;
create trigger downloader_codes_reserve after insert or update of code on private.downloader_codes
  for each row execute function private.reserve_downloader_code();

-- Everything a number opens: what has it as its FreeSail code, then the app with that Downloader code.
-- Almost always one row. Same rules as before: live, not 18+, an Android app.
create function public.lookup_codes(p_code text)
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
revoke execute on function public.lookup_codes(text) from public;
grant execute on function public.lookup_codes(text) to anon, authenticated;

-- What TVs up to 0.14.0 ask: one answer. They understand Downloader codes from now on too.
create or replace function public.lookup_code(p_code text)
returns table (kind public.code_kind, id uuid)
language sql
stable
security definer
set search_path = ''
as $$
  select l.kind, l.id from public.lookup_codes(p_code) with ordinality l(source, kind, id, name, icon_url, short_code, n)
  order by l.n limit 1;
$$;

-- Codes the developers publish on their own pages, read on 2026-12-29. Each one's link was checked: it leads to
-- that developer's own app. Codes for other builds or other apps of theirs are left out.
insert into private.downloader_codes (code, app_id)
select distinct on (v.code) v.code, a.id
from (values
  ('28544', 'org.smarttube.stable'),
  ('8668671', 'com.github.damontecres.wholphin'),
  ('7259827', 'com.leanbitlab.ltvL'),
  ('3023199', 'org.bolli.youtube'),
  ('2590894', 'com.smartwave.wavetvplayer'),
  ('6366500', 'io.gh.reisxd.tizentube.cobalt'),
  ('9257057', 'dev.projectivy.blueprint.app'),
  ('6223677', 'app.sofabrowser'),
  ('5105331', 'com.omnisoft.vpndot'),
  ('6330120', 'com.omeda.arc'),
  ('3503400', 'io.github.devjardins.sidespeed'),
  ('4200542', 'com.ipvio.stream'),
  ('2125356', 'dev.plume'),
  ('4172997', 'app.aura.home'),
  ('8871993', 'com.hantekllc.iptvrs'),
  ('5189921', 'com.ultratv.tv.nativeapp.debug'),
  ('8923519', 'com.autodj.tv'),
  ('7916716', 'app.mpvnova.player'),
  ('1060805', 'app.mpvnova.player'),
  ('3908449', 'app.lumoslabs.chillhub'),
  ('2403041', 'com.daigorian.epcltvapp'),
  ('7190554', 'com.daigorian.epcltvapp'),
  ('7253346', 'com.daigorian.epcltvapp'),
  ('6443624', 'com.streamvault.app'),
  ('9414112', 'co.tbrkr.herald'),
  ('7352769', 'co.tbrkr.herald'),
  ('4291463', 'com.tvlauncher'),
  ('4821216', 'nl.neerdael.projectmtv'),
  ('2843035', 'com.mv.walls')
) v (code, package_name)
join public.apps a on a.package_name = v.package_name
order by v.code, (a.status = 'live') desc, a.created_at
on conflict do nothing;
