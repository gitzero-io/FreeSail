-- Posted apps are followed for new versions from the day they go live (issue #60).
--
-- The tracker (decision 0004) only knew the apps named in migrations, so an app somebody posted stayed on the
-- version they posted until a source was added by hand: Monet Launcher missed 1.1.10 that way. Now an app with an
-- owner gets its source when it goes live: its GitHub repository or F-Droid page, read from the file's own link.
-- What the tracker finds still waits for a person (decision 0005). Other links and uploads have nothing to follow.
-- To stop following an app, set enabled = false on its source; a deleted source comes back with its next version.
-- Reverse script: backend/supabase/reverse/20261231011000_follow_posted_apps.down.sql

create function private.follow_app(p_app_id uuid)
returns void
language sql
security definer
set search_path = ''
as $$
  insert into public.app_sources (app_id, kind, locator, asset_name, last_seen)
  select a.id, s.kind, s.locator, s.asset, s.seen
  from public.apps a
  join public.versions v on v.id = a.latest_version_id
  cross join lateral (
    select 'github_release' as kind, m[1] || '/' || m[2] as locator, m[4] as asset, m[3] as seen
    from regexp_match(v.apk_url, '^https://github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/releases/download/([^/?#]+)/([^/?#]+)$') m
    where m is not null
    union all
    select 'fdroid', m[1], null, m[2]
    from regexp_match(v.apk_url, '^https://f-droid\.org/repo/([A-Za-z0-9_.]+)_([0-9]+)\.apk$') m
    where m[1] = a.package_name
  ) s
  where a.id = p_app_id and a.status = 'live' and a.owner_id is not null and a.source_type in ('apk_url', 'github')
    and not exists (select 1 from public.app_sources x where x.app_id = a.id)
  on conflict do nothing;
$$;

create function private.apps_follow()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform private.follow_app(new.id);
  return null;
end;
$$;
revoke execute on function private.follow_app(uuid), private.apps_follow() from public, anon, authenticated;

-- Status and latest version are set one after the other when a post is published: whichever comes last.
create trigger apps_follow after insert or update of status, latest_version_id on public.apps
  for each row when (new.status = 'live' and new.latest_version_id is not null and new.owner_id is not null)
  execute function private.apps_follow();

-- The ones already live.
select private.follow_app(a.id) from public.apps a where a.status = 'live' and a.owner_id is not null;
