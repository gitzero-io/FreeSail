-- Crew picks are chosen by the owner and fill the big banner on Home (decision 0035).
--
-- Until now they were computed from favorites. community_picks keeps its name and shape, so TVs in use show the
-- chosen apps in the row they have; the website and the next TV release show them in the banner.

create table private.crew_picks (
  app_id    uuid primary key references public.apps (id) on delete cascade,
  position  smallint not null unique check (position between 1 and 12),
  picked_at timestamptz not null default now()
);
revoke all on private.crew_picks from public, anon, authenticated;

-- Replaces the whole list, in the order given, by FreeSail code. An empty list takes them all away.
create function private.set_crew_picks(p_codes text[])
returns table (pick smallint, name text, systems public.platform[])
language plpgsql
set search_path = ''
as $$
#variable_conflict use_column
declare
  bad text;
begin
  if cardinality(p_codes) > 12 then raise exception 'too_many_picks: 12 at most'; end if;
  select string_agg(c.code, ', ') into bad from unnest(p_codes) c (code)
  where not exists (select 1 from public.apps a where a.short_code::text = c.code and a.status = 'live' and not a.is_adult);
  if bad is not null then raise exception 'not_pickable: % (unknown, not live, or 18+, which Home never shows)', bad; end if;
  if (select count(distinct c.code) from unnest(p_codes) c (code)) <> cardinality(p_codes) then raise exception 'picked_twice'; end if;

  delete from private.crew_picks where true;
  insert into private.crew_picks (app_id, position)
  select a.id, c.n from unnest(p_codes) with ordinality c (code, n) join public.apps a on a.short_code::text = c.code;
  return query select k.position, a.name, private.app_platforms(a.id)
    from private.crew_picks k join public.apps a on a.id = k.app_id order by 1;
end;
$$;
revoke execute on function private.set_crew_picks(text[]) from public, anon, authenticated;

-- What may be shown is checked again here: a pick can be removed, marked 18+ or lose its last download later.
-- p_every (the website) also gets picks for other systems and for phones; a TV only gets what it can install.
create or replace function public.community_picks(p_limit integer default 20, p_every boolean default false)
returns table (rank bigint, app_id uuid, short_code text, name text, developer_name text, icon_url text, cover_url text,
               like_count integer, working_pct numeric, rating_avg numeric, rating_count integer)
language sql
stable security definer
set search_path = ''
as $$
  select row_number() over (order by k.position), a.id, a.short_code::text, a.name, a.developer_name, a.icon_url, a.cover_url,
         a.like_count, a.working_pct, a.rating_avg, a.rating_count
  from private.crew_picks k join public.apps a on a.id = k.app_id
  where a.status = 'live' and not a.is_adult
    and case when p_every then cardinality(private.app_platforms(a.id)) > 0
             else a.package_name is not null and a.tv_ready is distinct from false end
  order by 1
  limit least(greatest(coalesce(p_limit, 20), 1), 50);
$$;

-- The owner's first picks, 2026-12-31, in their order.
insert into private.crew_picks (app_id, position)
select a.id, v.n
from (values (1, 'com.fares.glass'), (2, 'com.nuvio.tv'), (3, 'io.gh.reisxd.tizentube.cobalt'), (4, 'cc.xdan.aperture'),
             (5, 'app.sofabrowser'), (6, 'dev.mogoni.streamfc'), (7, 'dev.caenos')) v (n, package_name)
join public.apps a on a.package_name = v.package_name
where a.status = 'live' and not a.is_adult;
