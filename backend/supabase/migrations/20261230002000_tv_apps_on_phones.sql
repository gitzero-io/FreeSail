-- TV apps that also work on phones and tablets: tagged mobile, so the website lists them in both sections (decision 0026).
-- Each has a normal launcher icon, doesn't require a TV, is described by its developer as a phone app or is a general
-- Android app, and its listed file runs on 64-bit phones. TVs list them as before.

-- 'mobile' places an app in a section and doesn't describe it, so it doesn't count toward the three tags.
alter table public.apps drop constraint apps_tags_check;
alter table public.apps add constraint apps_tags_check check (cardinality(array_remove(tags, 'mobile')) <= 3 and cardinality(tags) <= 4);

update public.apps
   set tags = array_append(tags, 'mobile')
 where status = 'live' and tv_ready is distinct from false and not ('mobile' = any (tags))
   and package_name in (
    'com.neilturner.aerialviews',
    'org.amnezia.vpn',
    'com.smrtprjcts.atvnotif',
    'io.github.muntashirakon.AppManager',
    'com.limelight.noir',
    'com.astroloop.game',
    'com.aurora.store',
    'deckers.thibault.aves.libre',
    'org.azahar_emu.azahar',
    'systems.sieber.fsclock',
    'dev.clombardo.dnsnet',
    'org.dolphinemu.dolphinemu',
    'com.tachibana.downloader',
    'com.looker.droidify',
    'github.daneren2005.dsub',
    'org.fdroid.fdroid',
    'io.github.aedev.flow',
    'com.futo.platformplayer',
    'com.boxlabs.hexdroid',
    'app.hiddify.com',
    'io.homeassistant.companion.android',
    'pan.alexander.tordnscrypt',
    'com.ipvio.stream',
    'com.brouken.player',
    'me.knighthat.kreate',
    'com.swordfish.lemuroid',
    'site.leos.apps.lespas',
    'org.litefin.app',
    'com.m3u.smartphone',
    'io.github.yazanj082.momiji',
    'org.moonfin.androidtv',
    'com.limelight',
    'is.xyz.mpv',
    'com.machiav3lli.backup',
    'org.schabi.newpipe',
    'dev.anilbeesetti.nextplayer',
    'org.courville.nova',
    'org.opensurge2d.surgeengine.ale',
    'de.blinkt.openvpn',
    'com.arn.scrobble',
    'com.hantekllc.iptvrs',
    'InfinityLoop1309.NewPipeEnhanced',
    'com.agateau.tinywheels.android',
    'org.ppsspp.ppsspp',
    'com.privateinternetaccess.android',
    'ch.protonvpn.android',
    'net.programmierecke.radiodroid2',
    'com.retroarch.aarch64',
    'org.screenlite.webkiosk',
    'com.streamvault.app',
    'org.supertuxkart.stk',
    'com.surfshark.vpnclient.android',
    'com.unciv.app',
    'com.v2ray.ang',
    'com.voyagerfiles',
    'com.zaneschepke.wireguardautotunnel',
    'com.wireguard.android',
    'com.lonelycatgames.Xplore',
    'com.xstreaming'
   );
