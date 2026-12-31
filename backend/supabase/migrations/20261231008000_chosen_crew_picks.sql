-- Crew picks are chosen by the owner, no longer worked out from favorites (decision 0035).

create table private.crew_picks (
  app_id   uuid primary key references public.apps (id) on delete cascade,
  position integer not null unique check (position > 0)
);
alter table private.crew_picks enable row level security; -- no policies: definer functions only
revoke all on private.crew_picks from public, anon, authenticated;

insert into private.crew_picks (app_id, position)
select a.id, v.position
from (values
  ('com.fares.glass', 1),                 -- Glass Launcher
  ('com.nuvio.tv', 2),                    -- Nuvio
  ('io.gh.reisxd.tizentube.cobalt', 3),   -- TizenTube
  ('cc.xdan.aperture', 4),                -- Aperture
  ('app.sofabrowser', 5),                 -- Sofa TV Browser
  ('dev.mogoni.streamfc', 6),             -- StreamFC
  ('dev.caenos', 7),                      -- CaenOS
  ('com.sysinfo.tv', 8)                   -- Smut (18+)
) v(package_name, position)
join public.apps a on a.package_name = v.package_name and a.status = 'live';

-- The name stays, for the TV apps out there. They have no question in front of an 18+ app on Home, so 18+ apps only
-- come to those who ask for them with p_adult.
drop function public.community_picks(integer, boolean);
create function public.community_picks(p_limit integer default 20, p_every boolean default false, p_adult boolean default false)
 RETURNS TABLE(rank bigint, app_id uuid, short_code text, name text, developer_name text, icon_url text, cover_url text, like_count integer, working_pct numeric, rating_avg numeric, rating_count integer, is_adult boolean)
 language sql
 stable security definer
 set search_path to ''
as $function$
  select row_number() over (order by p.position),
         a.id, a.short_code::text, a.name, a.developer_name, a.icon_url, a.cover_url,
         a.like_count, a.working_pct, a.rating_avg, a.rating_count, a.is_adult
  from private.crew_picks p
  join public.apps a on a.id = p.app_id
  where a.status = 'live' and a.package_name is not null
    and (p_adult or not a.is_adult)
    and (p_every or a.tv_ready is distinct from false)
  order by 1
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$function$;
revoke execute on function public.community_picks(integer, boolean, boolean) from public;
grant execute on function public.community_picks(integer, boolean, boolean) to anon, authenticated, service_role;
