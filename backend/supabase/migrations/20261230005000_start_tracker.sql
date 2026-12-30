-- Getting the update tracker out of its dry run (decision 0005). Applying this changes nothing by itself:
-- the owner starts it with private.start_tracker() (docs/runbooks/tracker.md).
--
-- 1. More apps are followed: those listed after the tracker was built. Ente Auth and Thunderbird are left out,
--    because their projects publish two apps in one place and the newest release is often the other one.
-- 2. start_tracker() and publish_tracked() for the owner.
-- 3. A file VirusTotal hadn't seen gets its second check (decision 0003) when it is live already too. Glass Launcher
--    went live after one clean result on 2026-12-30.

insert into public.app_sources (app_id, kind, locator, asset_name, last_seen)
select a.id, n.kind, n.locator, n.asset, n.seen
from (values
  ('com.ichi2.anki', 'github_release', 'ankidroid/Anki-Android', 'AnkiDroid-2.25.3-full-universal.apk', 'v2.25.3'),
  ('de.danoeh.antennapod', 'fdroid', 'de.danoeh.antennapod', null, '3130095'),
  ('com.x8bit.bitwarden', 'github_release', 'bitwarden/android', 'com.x8bit.bitwarden.apk', 'v2026.12.0-bwpm'),
  ('org.bolli.youtube', 'github_release', 'aktiwers/bolli-youtube', 'bolli-youtube.apk', 'v0.1.404'),
  ('com.brave.browser', 'github_release', 'brave/brave-browser', 'Bravearm64Universal.apk', 'v1.101.68'),
  ('org.breezyweather', 'github_release', 'breezy-weather/breezy-weather', 'breezy-weather-v6.2.3_standard.apk', 'v6.2.3'),
  ('app.lumoslabs.chillhub', 'github_release', 'AppleChillVibez/ChillHub', 'chillhub.apk', 'v1.5.0-66'),
  ('org.fossify.gallery', 'github_release', 'FossifyOrg/Gallery', 'gallery-50-foss-release.apk', '1.14.3'),
  ('helium314.keyboard', 'github_release', 'Helium314/HeliBoard', 'HeliBoard_4.2-release.apk', 'v4.2'),
  ('co.tbrkr.herald', 'github_release', 'iwinties/herald', 'herald-0.11.8-remote-shortcut.apk', 'v0.11.8'),
  ('app.alextran.immich', 'github_release', 'immich-app/immich', 'app-release.apk', 'v4.0.1'),
  ('com.clayspeed.tv', 'github_release', 'naman29nd/TV-Speed-Test', 'tv-speed-test.apk', 'v1.2.0'),
  ('net.cozic.joplin', 'github_release', 'laurent22/joplin-android', 'joplin-v3.7.15.apk', 'android-v3.7.15'),
  ('com.kunzisoft.keepass.libre', 'github_release', 'Kunzisoft/KeePassDX', 'KeePassDX-4.6.2-libre.apk', '4.6.2'),
  ('news.androidtv.launchonboot', 'fdroid', 'news.androidtv.launchonboot', null, '12'),
  ('org.joinmastodon.android', 'github_release', 'mastodon/mastodon-android', 'mastodon-githubRelease.apk', 'v2.13.7'),
  ('com.klevico.monet', 'github_release', 'Klevico/Monet-Launcher', 'monet-1.1.9.apk', 'v1.1.9'),
  ('com.mv.walls', 'github_release', 'markoman013/mv-walls', 'MV-Walls-v1.2.21.apk', 'v1.2.21'),
  ('com.neonspeed.tv', 'github_release', 'Aliaz-Aliaz/Speed-Test-For-Android-TV', 'app-release.apk', 'v1.2'),
  ('com.nextcloud.client', 'github_release', 'nextcloud/android', 'nextcloud-files-generic-350010190.apk', '35.1.1'),
  ('md.obsidian', 'github_release', 'obsidianmd/obsidian-releases', 'Obsidian-1.16.2.apk', 'v1.16.2'),
  ('app.organicmaps.web', 'github_release', 'organicmaps/organicmaps', 'OrganicMaps-26122301-web-release.apk', '2026.12.23-1-android'),
  ('dev.projectivy.blueprint.app', 'github_release', 'SicMundus86/ProjectivyIconPack', 'Projectivy_Icon_Pack_1.1.9.apk', '1.1.9'),
  ('ch.protonmail.android', 'github_release', 'ProtonMail/android-mail', 'ProtonMail-7.12.14_19532.apk', '7.12.14(19532)'),
  ('com.junkfood.seal', 'github_release', 'JunkFood02/Seal', 'Seal-1.13.1-universal-release.apk', 'v1.13.1'),
  ('com.bastionsecurity.sidecheck', 'github_release', 'gitzero-io/SideCheck', 'SideCheck.apk', 'v1.0.0'),
  ('io.github.devjardins.sidespeed', 'github_release', 'DevJardins/SideSpeed', 'SideSpeed.apk', 'v0.10.3'),
  ('com.streamvault.app', 'github_release', 'Davidona/StreamVault-IPTV', 'StreamVault-1.2.8.apk', 'v1.2.8'),
  ('com.termux', 'fdroid', 'com.termux', null, '1002'),
  ('io.gh.reisxd.tizentube.cobalt', 'github_release', 'reisxd/TizenTubeCobalt', 'cobalt-arm64.apk', 'v2.0.3'),
  ('com.omnisoft.vpndot', 'url_rolling', 'https://monitordot.com/monitordotagtv.apk', null, null),
  ('tv.spelunkr.app', 'url_rolling', 'https://spelunkr.tv/apk', null, null)
) n(package, kind, locator, asset, seen)
join public.apps a on a.package_name = n.package
where a.status = 'live' and not exists (select 1 from public.app_sources s where s.app_id = a.id)
on conflict do nothing;

-- Turns the dry run off. Updates then go to review; none is published by itself while autopublish is off.
-- Creates the account the updates belong to. It has no email, password or other way to sign in.
-- Updates found during the dry run are queued again, since the tracker counts them as seen.
-- Returns how many. Running it again is safe.
create function private.start_tracker() returns integer
language plpgsql security definer set search_path = '' as $$
declare
  account constant uuid := '5eed0002-0000-4000-8000-000000000001';
  n integer;
begin
  insert into auth.users (id, instance_id, aud, role, raw_app_meta_data, raw_user_meta_data, created_at, updated_at,
                          confirmation_token, recovery_token, email_change_token_new, email_change)
  values (account, '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', '{}',
          '{"display_name":"FreeSail updates"}', now(), now(), '', '', '', '')
  on conflict (id) do nothing;
  update private.tracker_settings set tracker_user_id = account, updated_at = now()
  where tracker_user_id is distinct from account;

  insert into private.tracker_inspections (source_id, apk_url, expected, hold)
  select l.source_id, l.apk_url, l.expected, l.hold
  from (select distinct on (i.source_id) i.* from private.tracker_inspections i order by i.source_id, i.id desc) l
  join public.app_sources s on s.id = l.source_id and s.enabled
  where l.status = 'done' and l.decision = 'would_create'
  on conflict (source_id) where status = 'queued' do nothing;
  get diagnostics n = row_count;
  return n;
end $$;

-- Publishes the waiting tracker updates of these apps (package names), after a person said yes to them.
-- The same rules as publish_tracked_versions(), except autopublish and one a day: nothing held or objected to,
-- same signer, higher version, clean scan. Returns what it published; what it leaves out stays in review.
create function private.publish_tracked(p_packages text[]) returns table (package_name text, version_name text)
language plpgsql security definer set search_path = '' as $$
declare c record;
begin
  for c in
    select distinct on (v.app_id) p.id as post_id, v.id as version_id, a.package_name as pkg, v.version_name as ver
    from public.posts p
    join public.versions v on v.id = p.version_id
    join public.apps a on a.id = v.app_id
    where p.user_id = private.tracker_user() and p.kind = 'update' and p.status = 'review' and v.status = 'review'
      and a.package_name = any (p_packages)
      and array_remove(p.review_reasons, 'malware_scan_pending') = array['tracker_update']
      and a.status = 'live' and v.cert_sha256 = a.cert_sha256
      and v.version_code > coalesce((select max(x.version_code) from public.versions x
                                     where x.app_id = a.id and x.status = 'live'), 0)
      and public.scan_policy(v.id) = 'publish'
    order by v.app_id, v.version_code desc
  loop
    update public.posts set status = 'live', reviewed_at = now() where id = c.post_id;
    update public.versions set status = 'live' where id = c.version_id;
    package_name := c.pkg; version_name := c.ver;
    return next;
  end loop;
end $$;

revoke execute on function private.start_tracker(), private.publish_tracked(text[]) from public, anon, authenticated, service_role;

-- Unchanged except for 'live' in the second part.
CREATE OR REPLACE FUNCTION private.scan_due(v versions)
 RETURNS boolean
 LANGUAGE sql
 STABLE
 SET search_path TO ''
AS $function$
  select
    (v.scan_status = 'pending' and v.status in ('draft', 'review', 'live') and v.scan_attempts < 8
      and (v.scan_checked_at is null
        or v.scan_checked_at < now() - interval '10 minutes' * power(2, greatest(v.scan_attempts - 1, 0))))
    or (v.scan_status = 'clean' and v.scan_unseen and v.status in ('draft', 'review', 'live')
      and v.scan_checked_at < now() - interval '30 minutes'
      and not private.scan_confirmed(v.id)
      and (select count(*) < 4 and min(r.checked_at) <= now() - interval '60 minutes'
           from private.scan_results r
           where r.version_id = v.id and r.status = 'clean' and r.checked_at <= now()));
$function$;
