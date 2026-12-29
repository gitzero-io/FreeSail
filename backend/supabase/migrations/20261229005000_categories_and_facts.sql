-- One category per app, cleaner tags, and facts to filter by (decision 0023).
--
-- Until now a category was whatever tags matched it. Now every app has one category, in one of
-- the nine groups the TV app shows as chips. TV versions that are out send a group ("video") and
-- get everything in it. The website can also ask for one category ("servers").
--
-- open_source, price and needs_account are what was checked. Null means nobody knows yet, and
-- then no filter claims it.

create table private.categories (
  key      text primary key check (key ~ '^[a-z_]+$'),
  grp      text not null,
  position int  not null unique
);
comment on table private.categories is 'The categories, each in a group (decision 0023). The website and the TV app have the names.';
alter table private.categories enable row level security;
revoke all on private.categories from public, anon, authenticated;

insert into private.categories (key, grp, position) values
  ('streaming', 'video', 1), ('players', 'video', 2), ('servers', 'video', 3), ('photos', 'video', 4),
  ('music', 'music', 5),
  ('games', 'games', 6),
  ('live_tv', 'live_tv', 7),
  ('browsers', 'browsers', 8),
  ('network', 'network', 9),
  ('launchers', 'launchers', 10),
  ('files', 'tools', 11), ('privacy', 'tools', 12), ('smart_home', 'tools', 13), ('screensavers', 'tools', 14),
  ('app_stores', 'tools', 15), ('everyday', 'tools', 16), ('utilities', 'tools', 17),
  ('kids', 'kids', 18);

alter table public.apps
  add column category      text references private.categories (key),
  add column open_source   boolean,
  add column price         text check (price in ('free', 'extras', 'paid')),
  add column needs_account boolean;
comment on column public.apps.category is 'Its one category (private.categories). Worked out from the tags when nobody chose one.';
comment on column public.apps.open_source is 'Its code is public under an open-source license. Null: not known.';
comment on column public.apps.price is 'free: nothing to pay for in it. extras: works for free, with paid features or purchases. paid: needs a subscription or purchase. Null: not known.';
comment on column public.apps.needs_account is 'Useless without an account or a server of your own. Null: not known.';
create index apps_category_idx on public.apps (category) where status = 'live';

-- ---- Tags
create function private.tag_key(p_tag text) returns text
language sql immutable set search_path = ''
as $$ select regexp_replace(lower(p_tag), '[^[:alnum:]]', '', 'g') $$;

-- One spelling for tags that mean the same. Others stay as they are.
create function private.clean_tags(p_tags text[]) returns text[]
language sql immutable set search_path = ''
as $$
  select coalesce(array_agg(t.tag order by t.n), '{}')
  from (
    select c.tag, min(c.n) as n
    from (
      select u.n, case private.tag_key(u.tag)
          when 'players'     then 'player'
          when 'launchers'   then 'launcher'
          when 'homescreen'  then 'launcher'
          when 'browsers'    then 'browser'
          when 'emulators'   then 'emulator'
          when 'game'        then 'games'
          when 'movies'      then 'video'
          when 'mediacenter' then 'video'
          when 'audio'       then 'music'
          when 'networking'  then 'network'
          when 'tool'        then 'tools'
          when 'utility'     then 'tools'
          when 'utilities'   then 'tools'
          when 'children'    then 'kids'
          when 'family'      then 'kids'
          else u.tag end as tag
      from unnest(p_tags) with ordinality u (tag, n)
    ) c
    group by c.tag
  ) t
$$;

-- The category the tags point to: the most telling tag wins. Null when none does.
-- An 18+ app is never in Kids, whatever its tags say.
create function private.category_for(p_tags text[], p_adult boolean default false) returns text
language sql immutable set search_path = ''
as $$
  select m.category
  from (values
    (1, 'kids', 'kids'),
    (2, 'livetv', 'live_tv'), (2, 'sports', 'live_tv'), (2, 'news', 'live_tv'),
    (3, 'games', 'games'), (3, 'emulator', 'games'), (3, 'remoteplay', 'games'), (3, 'retro', 'games'),
    (4, 'vpn', 'network'),
    (5, 'launcher', 'launchers'), (5, 'keyboard', 'launchers'),
    (6, 'browser', 'browsers'), (6, 'web', 'browsers'),
    (7, 'mediaserver', 'servers'),
    (8, 'streaming', 'streaming'),
    (9, 'photos', 'photos'),
    (10, 'screensaver', 'screensavers'),
    (11, 'smarthome', 'smart_home'),
    (12, 'appstore', 'app_stores'),
    (13, 'privacy', 'privacy'), (13, 'security', 'privacy'),
    (14, 'files', 'files'),
    (15, 'player', 'players'), (15, 'video', 'players'),
    (16, 'music', 'music'), (16, 'radio', 'music'), (16, 'podcasts', 'music'),
    (17, 'media', 'players'),
    (18, 'network', 'network'), (18, 'remoteaccess', 'network'),
    (19, 'productivity', 'everyday'), (19, 'education', 'everyday'), (19, 'weather', 'everyday'),
    (19, 'social', 'everyday'), (19, 'fitness', 'everyday'),
    (20, 'tools', 'utilities'), (20, 'developertools', 'utilities')
  ) m (rank, tag, category)
  where m.tag in (select private.tag_key(t) from unnest(private.clean_tags(p_tags)) t)
    and not (p_adult and m.category = 'kids')
  order by m.rank
  limit 1
$$;

create function private.apps_tidy_tags() returns trigger
language plpgsql set search_path = ''
as $$
begin
  new.tags := private.clean_tags(new.tags);
  -- New tags bring a new category, unless somebody chose the one it has.
  if new.category is null
     or (tg_op = 'UPDATE' and (new.tags, new.is_adult) is distinct from (old.tags, old.is_adult)
         and new.category is not distinct from old.category
         and old.category is not distinct from private.category_for(old.tags, old.is_adult)) then
    new.category := private.category_for(new.tags, new.is_adult);
  end if;
  return new;
end;
$$;
create trigger apps_tidy_tags before insert or update of tags, category, is_adult on public.apps
  for each row execute function private.apps_tidy_tags();

revoke execute on function private.tag_key(text), private.clean_tags(text[]), private.category_for(text[], boolean), private.apps_tidy_tags() from public;

-- ---- The apps there are now
-- Gathered on 2026-12-29. tv_ready: the app file has an entry for the TV's home screen
-- (LEANBACK_LAUNCHER), or not; two were set by hand (VLC, MV Walls plugin). open_source: the license
-- on the project's GitHub page; by hand for apps hosted elsewhere and for closed ones. price: "extras"
-- also when the app can take payments (BILLING). needs_account: by hand, from what the app is.
update public.apps a
set category = f.category, open_source = f.open_source, price = f.price, needs_account = f.needs_account,
    tv_ready = coalesce(f.tv_ready, a.tv_ready)
from (values
    ('com.adguard.android', 'privacy', false, 'extras', false, true),
    ('com.neilturner.aerialviews', 'screensavers', true, 'free', false, true),
    ('io.github.jqssun.airplay', 'players', true, 'free', false, true),
    ('org.amnezia.vpn', 'network', true, 'extras', null, true),
    ('com.smrtprjcts.atvnotif', 'smart_home', null, 'extras', null, true),
    ('dev.dworks.apps.anexplorer', 'files', null, 'extras', false, true),
    ('com.ichi2.anki', 'everyday', true, 'free', false, true),
    ('de.danoeh.antennapod', 'music', true, 'free', false, false),
    ('cc.xdan.aperture', 'players', true, 'free', false, true),
    ('io.github.muntashirakon.AppManager', 'utilities', true, 'free', false, true),
    ('com.omeda.arc', 'launchers', true, 'free', false, true),
    ('com.limelight.noir', 'games', true, 'free', false, true),
    ('com.astroloop.game', 'games', true, 'free', false, true),
    ('app.aura.home', 'launchers', true, 'free', null, true),
    ('com.aurora.store', 'app_stores', true, 'free', false, true),
    ('deckers.thibault.aves.libre', 'photos', true, 'free', false, true),
    ('org.azahar_emu.azahar', 'games', true, 'free', false, true),
    ('com.x8bit.bitwarden', 'privacy', true, 'extras', true, false),
    ('org.bolli.youtube', 'streaming', true, 'free', null, true),
    ('com.brave.browser', 'browsers', true, 'extras', false, false),
    ('org.breezyweather', 'everyday', true, 'free', false, false),
    ('com.weenas.castbay', 'players', true, 'free', false, true),
    ('app.lumoslabs.chillhub', 'launchers', null, null, null, true),
    ('systems.sieber.fsclock', 'screensavers', true, 'free', false, true),
    ('com.conreo.couchytv', 'launchers', true, 'free', false, true),
    ('dev.clombardo.dnsnet', 'privacy', true, 'free', false, true),
    ('org.dolphinemu.dolphinemu', 'games', true, 'free', false, true),
    ('com.tachibana.downloader', 'files', true, 'free', false, true),
    ('com.looker.droidify', 'app_stores', true, 'free', false, true),
    ('github.daneren2005.dsub', 'music', true, 'free', null, true),
    ('tv.emby.embyatv', 'servers', false, 'extras', true, true),
    ('io.ente.auth.independent', 'privacy', true, 'free', false, false),
    ('com.daigorian.epcltvapp', 'live_tv', true, 'free', null, true),
    ('org.fdroid.fdroid', 'app_stores', true, 'free', false, true),
    ('com.fctv77.app', 'live_tv', null, null, null, true),
    ('org.mozilla.firefox', 'browsers', true, 'free', false, false),
    ('com.autodj.tv', 'music', true, 'free', null, true),
    ('nl.jknaapen.fladder', 'servers', true, 'free', true, true),
    ('me.efesser.flauncher', 'launchers', true, 'free', false, true),
    ('app.flicky', 'app_stores', true, 'free', false, true),
    ('io.github.aedev.flow', 'streaming', true, 'free', false, true),
    ('app.fluffy', 'files', true, 'free', false, true),
    ('org.fossify.gallery', 'photos', true, 'free', false, false),
    ('io.github.abhishekkaisar.glassos', 'launchers', true, 'free', false, true),
    ('com.futo.platformplayer', 'streaming', false, 'extras', false, true),
    ('helium314.keyboard', 'launchers', true, 'free', false, false),
    ('co.tbrkr.herald', 'smart_home', true, 'extras', null, true),
    ('com.boxlabs.hexdroid', 'everyday', true, 'free', null, true),
    ('app.hiddify.com', 'network', true, 'free', false, true),
    ('io.homeassistant.companion.android', 'smart_home', true, 'free', true, true),
    ('app.alextran.immich', 'photos', true, 'free', true, false),
    ('nl.giejay.android.tv.immich', 'photos', true, 'extras', true, true),
    ('com.clayspeed.tv', 'network', true, 'free', null, true),
    ('pan.alexander.tordnscrypt', 'network', true, 'free', false, true),
    ('com.ipvio.stream', 'live_tv', true, 'free', null, true),
    ('org.jellyfin.androidtv', 'servers', true, 'free', true, true),
    ('net.cozic.joplin', 'everyday', true, 'free', false, false),
    ('com.brouken.player', 'players', true, 'free', false, true),
    ('com.kunzisoft.keepass.libre', 'privacy', true, 'free', false, false),
    ('org.xbmc.kodi', 'players', true, 'free', false, true),
    ('me.knighthat.kreate', 'music', true, 'free', false, true),
    ('news.androidtv.launchonboot', 'utilities', true, 'free', false, true),
    ('org.liskovsoft.androidtv.rukeyboard', 'launchers', true, 'free', false, true),
    ('com.swordfish.lemuroid', 'games', true, 'free', false, true),
    ('site.leos.apps.lespas', 'photos', true, 'free', true, true),
    ('com.threethan.launcher', 'launchers', true, 'free', false, true),
    ('org.litefin.app', 'servers', true, 'free', true, true),
    ('org.localsend.localsend_app', 'files', true, 'free', false, true),
    ('com.leanbitlab.ltvL', 'launchers', true, 'free', false, true),
    ('com.lust.mobile', 'streaming', null, null, null, false),
    ('com.m3u.smartphone', 'live_tv', true, 'free', null, true),
    ('net.asksakis.massdroidv2.tv', 'music', true, 'free', null, true),
    ('org.joinmastodon.android', 'everyday', true, 'free', true, false),
    ('io.github.yazanj082.momiji', 'games', true, 'free', true, true),
    ('com.klevico.monet', 'launchers', null, 'extras', null, true),
    ('com.omnisoft.vpndot', 'network', null, null, null, true),
    ('org.moonfin.androidtv', 'servers', true, 'free', true, true),
    ('com.limelight', 'games', true, 'free', false, true),
    ('io.github.virresh.matvt', 'utilities', true, 'free', false, true),
    ('is.xyz.mpv', 'players', true, 'free', false, true),
    ('app.mpvnova.player', 'players', true, 'free', false, true),
    ('com.mv.walls', 'launchers', null, null, null, true),
    ('com.machiav3lli.backup', 'utilities', true, 'free', false, true),
    ('com.neonspeed.tv', 'network', true, 'free', false, true),
    ('org.schabi.newpipe', 'streaming', true, 'free', false, true),
    ('dev.anilbeesetti.nextplayer', 'players', true, 'free', false, true),
    ('com.nextcloud.client', 'files', true, 'free', true, false),
    ('com.dcsapp.iptv', 'live_tv', null, 'extras', null, true),
    ('ar.kevinroberts.nicotind.tv', 'music', true, 'free', null, true),
    ('org.courville.nova', 'players', true, 'free', false, true),
    ('com.nuvio.tv', 'streaming', true, 'free', null, true),
    ('md.obsidian', 'everyday', false, 'extras', false, false),
    ('org.opensurge2d.surgeengine.ale', 'games', true, 'free', false, true),
    ('de.blinkt.openvpn', 'network', true, 'free', false, true),
    ('app.organicmaps.web', 'everyday', true, 'free', false, false),
    ('com.arn.scrobble', 'music', true, 'extras', null, true),
    ('com.hantekllc.iptvrs', 'live_tv', true, 'free', null, true),
    ('org.pegasus_frontend.android', 'games', true, 'free', false, true),
    ('InfinityLoop1309.NewPipeEnhanced', 'streaming', true, 'free', false, true),
    ('com.piqotv.playercompose', 'live_tv', null, null, null, true),
    ('com.agateau.tinywheels.android', 'games', true, 'free', false, true),
    ('dev.plume', 'launchers', true, 'free', false, true),
    ('org.ppsspp.ppsspp', 'games', true, 'free', false, true),
    ('com.privateinternetaccess.android', 'network', true, 'paid', true, true),
    ('dev.projectivy.blueprint.app', 'launchers', null, 'extras', false, true),
    ('com.spocky.projengmenu', 'launchers', false, 'extras', false, true),
    ('nl.neerdael.projectmtv', 'music', true, 'free', false, true),
    ('ch.protonmail.android', 'everyday', true, 'extras', true, false),
    ('ch.protonvpn.android', 'network', true, 'extras', null, true),
    ('net.programmierecke.radiodroid2', 'music', true, 'free', false, true),
    ('com.retroarch.ra32', 'games', true, 'free', false, true),
    ('com.retroarch.aarch64', 'games', true, 'free', false, true),
    ('stream.retroguide.player', 'live_tv', null, null, null, null),
    ('com.s0und.s0undtv', 'streaming', null, null, null, true),
    ('org.screenlite.webkiosk', 'browsers', true, 'free', false, true),
    ('org.scummvm.scummvm', 'games', true, 'free', false, true),
    ('com.junkfood.seal', 'streaming', true, 'free', false, false),
    ('com.bastionsecurity.sidecheck', 'privacy', true, 'free', false, true),
    ('io.github.devjardins.sidespeed', 'utilities', true, 'free', null, true),
    ('fr.shiningcat.simplehiit', 'everyday', true, 'free', false, true),
    ('org.smarttube.stable', 'streaming', true, 'free', false, true),
    ('com.fgl27.twitch', 'streaming', true, 'free', null, true),
    ('com.sysinfo.tv', 'streaming', null, null, null, true),
    ('app.sofabrowser', 'browsers', true, 'free', false, true),
    ('tv.spelunkr.app', 'live_tv', null, null, null, null),
    ('com.sportzx.live', 'live_tv', null, null, null, true),
    ('com.streamvault.app', 'live_tv', false, null, null, true),
    ('com.fredrikburmester.streamyfin', 'servers', true, 'free', true, true),
    ('com.stremio.one', 'streaming', null, null, null, true),
    ('org.supertuxkart.stk', 'games', true, 'free', false, true),
    ('com.surfshark.vpnclient.android', 'network', false, 'paid', true, true),
    ('com.termux', 'utilities', true, 'free', false, true),
    ('net.thunderbird.android', 'everyday', true, 'free', true, false),
    ('ar.tvplayer.tv', 'live_tv', false, 'extras', null, true),
    ('io.gh.reisxd.tizentube.cobalt', 'streaming', true, 'free', false, true),
    ('com.phlox.tvwebbrowser', 'browsers', true, 'free', false, true),
    ('com.tvlauncher', 'launchers', true, 'free', false, true),
    ('com.porter.tvremote', 'utilities', true, 'free', false, true),
    ('com.ultratv.tv.nativeapp.debug', 'live_tv', true, 'free', null, true),
    ('com.unciv.app', 'games', true, 'free', false, true),
    ('com.v2ray.ang', 'network', true, 'free', false, true),
    ('org.videolan.vlc', 'players', true, 'free', false, true),
    ('com.voyagerfiles', 'files', true, 'free', false, true),
    ('com.smartwave.wavetvplayer', 'live_tv', null, 'extras', null, true),
    ('com.zaneschepke.wireguardautotunnel', 'network', true, 'free', false, true),
    ('com.github.damontecres.wholphin', 'servers', true, 'free', true, true),
    ('com.wireguard.android', 'network', true, 'free', false, true),
    ('com.wiseplay', 'players', false, null, null, true),
    ('com.lonelycatgames.Xplore', 'files', false, 'extras', false, true),
    ('com.xstreaming', 'games', true, 'free', true, true)
  ) f (package_name, category, open_source, price, needs_account, tv_ready)
where a.package_name = f.package_name;

-- Whatever is left (removed apps, drafts): from its tags. This also tidies every app's tags.
update public.apps set tags = tags;
-- "media" said little: photos, or video.
update public.apps set tags = array(select distinct on (min(n)) t from unnest(array_replace(tags, 'media', case when category = 'photos' then 'photos' else 'video' end)) with ordinality u (t, n) group by t order by min(n))
where 'media' = any (tags) and category in ('photos', 'streaming', 'players', 'servers', 'live_tv');

-- ---- Reading them
create or replace function public.search_apps(
  p_query    text default null,
  p_category text default null,
  p_sort     text default 'relevance',
  p_limit    int  default 30,
  p_cursor   text default null,
  p_adult    boolean default false
)
returns table (
  id                  uuid,
  short_code          text,
  name                text,
  description         text,
  developer_name      text,
  icon_url            text,
  cover_url           text,
  like_count          int,
  working_pct         numeric,
  package_name        text,
  cert_sha256         text,
  tags                text[],
  latest_version_code bigint,
  cursor              text,
  rating_avg          numeric,
  rating_count        int,
  is_adult            boolean
)
language plpgsql
stable
security definer
set search_path = ''
as $$
#variable_conflict use_column
declare
  q     text := left(btrim(regexp_replace(coalesce(p_query, ''), '\s+', ' ', 'g')), 100);
  qn    text;
  tsq   tsquery;
  cats  text[];
  sort  text := coalesce(p_sort, 'relevance');
  c     jsonb;
  c1 numeric; c2 numeric; c3 numeric; c4 text; c5 uuid;
begin
  if sort not in ('relevance', 'popular', 'new', 'updated', 'name') then
    raise exception using errcode = 'P0001', message = 'invalid_sort',
      detail = 'sort must be relevance, popular, new, updated or name';
  end if;
  if p_category is not null then
    -- A category, or a group with everything in it (the TV's chips are the groups).
    select array_agg(k.key) into cats from private.categories k where p_category in (k.key, k.grp);
    if cats is null then
      raise exception using errcode = 'P0001', message = 'invalid_category';
    end if;
  end if;
  if p_cursor is not null then
    begin
      c := p_cursor::jsonb;
      c1 := (c ->> 0)::numeric; c2 := (c ->> 1)::numeric; c3 := (c ->> 2)::numeric;
      c4 := c ->> 3; c5 := (c ->> 4)::uuid;
    exception when others then
      raise exception using errcode = 'P0001', message = 'invalid_cursor';
    end;
    if jsonb_typeof(c) <> 'array' or jsonb_array_length(c) <> 5 or c5 is null then
      raise exception using errcode = 'P0001', message = 'invalid_cursor';
    end if;
  end if;

  if q <> '' then
    qn := public.search_key(q);
    -- Every word as a prefix, all required: "smart tu" -> 'smart':* & 'tu':*
    select to_tsquery('simple'::regconfig, string_agg(quote_literal(w) || ':*', ' & '))
      into tsq
      from regexp_split_to_table(public.search_fold(q), '[^[:alnum:]]+') w
     where w <> '';
  else
    sort := case sort when 'relevance' then 'popular' else sort end;
  end if;

  return query
  with matched as (
    select
      a.*,
      a.search_name as nname,
      case
        when q = '' then 5
        when q ~ '^[0-9]{5,7}$' and a.short_code = q then 0
        when qn <> '' and a.search_name = qn then 1
        when qn <> '' and a.search_name like qn || '%' then 2
        when tsq is not null and a.search_doc @@ tsq then 3
        when qn <> '' and (
               (char_length(qn) >= 3 and a.search_name like '%' || qn || '%')
            or a.search_name operator(extensions.%) qn
            -- A typo in one word of a longer name ("jellyfn"); too loose for very short queries.
            or (char_length(qn) >= 4 and qn operator(extensions.<%) a.search_name)
        ) then 4
      end as tier
    from public.apps a
    where a.status = 'live' and a.package_name is not null
      -- 18+ apps only when asked for, and never under Kids.
      and (not a.is_adult or (p_adult is true and p_category is distinct from 'kids'))
      -- The same tests as the tiers, written so the GIN indexes can find the
      -- candidates first instead of scoring every app.
      and (q = ''
        or a.short_code = q
        or a.search_doc @@ tsq
        or (qn <> '' and a.search_name like qn || '%')
        or (char_length(qn) >= 3 and a.search_name like '%' || qn || '%')
        or (qn <> '' and a.search_name operator(extensions.%) qn)
        or (char_length(qn) >= 4 and qn operator(extensions.<%) a.search_name))
      and (cats is null or a.category = any (cats))
  ),
  keyed as (
    select
      m.*,
      v.version_code as v_code,
      -- Ascending sort keys: k1, k2, k3, k4 (text, "C" collation), id.
      case
        when sort = 'relevance' then m.tier::numeric
        when sort = 'popular'   then -m.like_count::numeric
        when sort = 'new'       then -round(extract(epoch from coalesce(m.listed_at, m.created_at))::numeric, 3)
        when sort = 'updated'   then -round(extract(epoch from coalesce(v.created_at, m.listed_at, m.created_at))::numeric, 3)
        else 0
      end as k1,
      case
        when sort = 'relevance' and m.tier = 3 then -round(ts_rank(m.search_doc, tsq)::numeric, 6)
        when sort = 'relevance' and m.tier = 4 then -round(greatest(extensions.similarity(m.nname, qn), extensions.word_similarity(qn, m.nname))::numeric, 6)
        else 0
      end as k2,
      case when sort = 'relevance' then -m.like_count::numeric else 0 end as k3,
      lower(m.name) collate "C" as k4
    from matched m
    left join public.versions v on v.id = m.latest_version_id and v.status = 'live'
    where m.tier is not null
  )
  select
    k.id, k.short_code::text, k.name, k.description, k.developer_name, k.icon_url, k.cover_url,
    k.like_count, k.working_pct, k.package_name, k.cert_sha256::text, k.tags, k.v_code,
    jsonb_build_array(k.k1, k.k2, k.k3, k.k4, k.id)::text,
    k.rating_avg, k.rating_count, k.is_adult
  from keyed k
  where p_cursor is null
     or (k.k1, k.k2, k.k3, k.k4, k.id) > (c1, c2, c3, c4 collate "C", c5)
  order by k.k1, k.k2, k.k3, k.k4, k.id
  limit least(greatest(coalesce(p_limit, 30), 1), 60);
end;
$$;

drop function public.catalog_apps(public.platform, boolean);
create function public.catalog_apps(p_platform public.platform default null, p_adult boolean default false)
returns table (
  id             uuid,
  short_code     text,
  name           text,
  description    text,
  developer_name text,
  icon_url       text,
  cover_url      text,
  like_count     int,
  rating_avg     numeric,
  rating_count   int,
  tags           text[],
  listed_at      timestamptz,
  tv_ready       boolean,
  platforms      public.platform[],
  is_adult       boolean,
  category       text,
  category_group text,
  open_source    boolean,
  price          text,
  needs_account  boolean,
  updated_at     timestamptz
)
language sql
stable
security definer
set search_path = ''
as $$
  select a.id, a.short_code::text, a.name, a.description, a.developer_name, a.icon_url, a.cover_url,
         a.like_count, a.rating_avg, a.rating_count, a.tags, a.listed_at, a.tv_ready, p.platforms, a.is_adult,
         a.category, k.grp, a.open_source, a.price, a.needs_account, coalesce(v.created_at, a.listed_at, a.created_at)
  from public.apps a
  cross join lateral (select private.app_platforms(a.id) as platforms) p
  left join private.categories k on k.key = a.category
  left join public.versions v on v.id = a.latest_version_id and v.status = 'live'
  where a.status = 'live' and (not a.is_adult or p_adult is true)
    and case when p_platform is null then cardinality(p.platforms) > 0 else p_platform = any (p.platforms) end
  order by lower(a.name), a.id;
$$;

create or replace function public.catalog_app(p_app_id uuid, p_adult boolean default false)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'id', a.id, 'short_code', a.short_code, 'name', a.name, 'description', a.description, 'tags', a.tags,
    'developer_name', a.developer_name, 'icon_url', a.icon_url, 'cover_url', a.cover_url,
    'preview_urls', a.preview_urls, 'like_count', a.like_count, 'rating_avg', a.rating_avg,
    'rating_count', a.rating_count, 'listed_at', a.listed_at, 'source_type', a.source_type,
    'package_name', a.package_name, 'tv_ready', a.tv_ready, 'is_adult', a.is_adult,
    'category', a.category, 'open_source', a.open_source, 'price', a.price, 'needs_account', a.needs_account, 'platforms', private.app_platforms(a.id),
    'latest', (select jsonb_build_object(
        'id', v.id, 'version_code', v.version_code, 'version_name', v.version_name, 'min_sdk', v.min_sdk,
        'apk_url', v.apk_url, 'file_sha256', v.file_sha256, 'file_size', v.file_size, 'cert_sha256', v.cert_sha256,
        'permissions', v.permissions, 'scan_status', v.scan_status, 'scan_checked_at', v.scan_checked_at,
        'created_at', v.created_at)
      from public.versions v where v.id = a.latest_version_id and v.status = 'live'),
    'downloads', (select coalesce(jsonb_agg(jsonb_build_object(
        'id', d.id, 'platform', d.platform, 'kind', d.kind, 'url', d.url, 'version_name', d.version_name,
        'arch', d.arch, 'format', d.format, 'file_sha256', d.file_sha256, 'file_size', d.file_size,
        'signed_by', d.signed_by, 'scan_status', case when d.kind = 'file' then d.scan_status end,
        'scan_checked_at', d.scan_checked_at, 'created_at', d.created_at)
        order by d.platform, d.kind, d.arch, d.format), '[]')
      from public.downloads d
      where d.app_id = a.id and d.status = 'live' and (d.kind <> 'file' or d.scan_status in ('clean', 'unknown'))))
  from public.apps a
  where a.id = p_app_id and a.status = 'live' and (not a.is_adult or p_adult is true)
    and cardinality(private.app_platforms(a.id)) > 0;
$$;

revoke execute on function public.catalog_apps(public.platform, boolean) from public;
grant execute on function public.catalog_apps(public.platform, boolean) to anon, authenticated;
