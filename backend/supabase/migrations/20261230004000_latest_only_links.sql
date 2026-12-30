-- Four apps link to a file that always is the latest (TiviMate, Surfshark, FCTV33, RetroGuide Player). Those files
-- changed after we listed them, so TVs refuse them: the fingerprint no longer matches.
--
-- 1. The tracker took the first file it saw as the starting point without comparing it with the listing. It now
--    inspects the file behind a latest-only link on the first look too ('known_file' if nothing changed).
--    Unchanged except for the lines about 'baseline'.
-- 2. FCTV33 and RetroGuide Player get a source, so the tracker looks at them.
-- 3. The four new versions, read from the files on 2026-12-30: same package and signing certificate, higher version.
--    They wait in review until the scan job has checked them; a later migration publishes the clean ones.

CREATE OR REPLACE FUNCTION public.record_source_check(p_source_id uuid, p_seen text, p_etag text, p_not_modified boolean, p_hold text, p_detail jsonb, p_error text)
 RETURNS text
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  s       public.app_sources;
  outcome text;
  v_would text;
  v_url   text;
begin
  select * into s from public.app_sources where id = p_source_id for update;
  if not found then
    raise exception using errcode = 'P0002', message = 'source_not_found';
  end if;

  if p_error is not null then
    outcome := 'error';
  elsif coalesce(p_not_modified, false) then
    outcome := 'unchanged';
  elsif p_seen is null then
    outcome := 'unknown';
  elsif s.last_seen is null then
    outcome := 'baseline';
  elsif p_seen = s.last_seen then
    outcome := 'unchanged';
  else
    outcome := 'changed';
  end if;
  v_would := case
    when outcome = 'changed' and p_hold is not null then 'hold'
    when outcome in ('changed', 'unknown') then 'inspect'
    -- The file behind a latest-only link may have changed since it was listed.
    when outcome = 'baseline' and s.kind = 'url_rolling' then 'inspect'
  end;

  insert into private.source_checks (source_id, outcome, seen, would, detail, error)
  values (s.id, outcome, left(p_seen, 500), v_would,
    coalesce(p_detail, '{}'::jsonb) || case when p_hold is null then '{}'::jsonb else jsonb_build_object('hold', p_hold) end,
    left(p_error, 300));

  if outcome = 'error' then
    update public.app_sources
    set last_checked_at = now(), last_error = left(p_error, 300), consecutive_failures = s.consecutive_failures + 1,
        next_check_at = now() + least(s.check_interval * power(2, least(s.consecutive_failures, 6)), interval '1 day')
    where id = s.id;
  else
    update public.app_sources
    set last_checked_at = now(), last_error = null, consecutive_failures = 0,
        last_seen = case when outcome in ('baseline', 'changed') then left(p_seen, 500) else s.last_seen end,
        etag = coalesce(left(p_etag, 300), s.etag),
        next_check_at = now() + case when outcome = 'unknown' then greatest(s.check_interval, interval '1 day') else s.check_interval end
    where id = s.id;
  end if;

  -- Queue the file. A lower F-Droid version is never fetched.
  v_url := coalesce(p_detail ->> 'apk_url', case when s.kind = 'url_rolling' then s.locator end);
  if v_would is not null and coalesce(p_hold, '') <> 'lower_version'
     and v_url ~ '^https://' and char_length(v_url) <= 2048 then
    insert into private.tracker_inspections (source_id, apk_url, expected, hold)
    values (s.id, v_url, coalesce(p_detail, '{}'::jsonb), p_hold)
    on conflict (source_id) where status = 'queued'
    do update set apk_url = excluded.apk_url, expected = excluded.expected, hold = excluded.hold,
                  attempts = 0, next_attempt_at = now(), error = null;
  end if;
  return outcome;
end;
$function$;

insert into public.app_sources (app_id, kind, locator)
select a.id, 'url_rolling', v.apk_url
from public.apps a join public.versions v on v.id = a.latest_version_id
where a.status = 'live' and a.package_name in ('com.fctv77.app', 'stream.retroguide.player')
  and not exists (select 1 from public.app_sources s where s.app_id = a.id);

insert into public.versions (app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size, cert_sha256,
                             apk_label, permissions, scan_status, status)
select a.id, n.code, n.name, n.min_sdk, n.url, n.sha, n.size, n.cert, n.label, n.perms::text[], 'pending', 'review'
from (values
  ('ar.tvplayer.tv', 'cafa2c5e0affcc243b4df23d1a69720a78a92412afc210a051b88ca68fca2c5b', 1000006002, '6.0.0', 24, 'https://files.tivimate.com/tivimate.apk',
   'c6d3ee9ae28e47a2abe1575fe5696aa1ab9f055ecd815bb2927574b7ff7e572c', 22224304, 'TiviMate',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_DATA_SYNC,android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.INTERNET,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.READ_EXTERNAL_STORAGE,android.permission.READ_MEDIA_AUDIO,android.permission.READ_MEDIA_IMAGES,android.permission.READ_MEDIA_VIDEO,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.RECORD_AUDIO,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.SCHEDULE_EXACT_ALARM,android.permission.SYSTEM_ALERT_WINDOW,android.permission.USE_EXACT_ALARM,android.permission.WAKE_LOCK,android.permission.WRITE_EXTERNAL_STORAGE,ar.tvplayer.tv.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,com.amazon.permission.media.session.voicecommandcontrol,com.android.vending.BILLING,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE}'),
  ('com.surfshark.vpnclient.android', '4a0dc39f29beeeed408f8c33acbb3b18c14eac24a76208aa566e5cab8f3e3726', 310053838, '3.41.0', 23, 'https://downloads.surfshark.com/android/Surfshark.apk',
   '5b5f43c35cd397795de4b5195bdc015d48ba1325bd1c4591b1fa0b582c79ae27', 109958100, 'Surfshark',
   '{android.permission.ACCESS_ADSERVICES_AD_ID,android.permission.ACCESS_ADSERVICES_ATTRIBUTION,android.permission.ACCESS_BACKGROUND_LOCATION,android.permission.ACCESS_COARSE_LOCATION,android.permission.ACCESS_FINE_LOCATION,android.permission.ACCESS_MOCK_LOCATION,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.ANSWER_PHONE_CALLS,android.permission.BROADCAST_CLOSE_SYSTEM_DIALOGS,android.permission.FOREGROUND_SERVICE,android.permission.FOREGROUND_SERVICE_MICROPHONE,android.permission.FOREGROUND_SERVICE_PHONE_CALL,android.permission.FOREGROUND_SERVICE_SPECIAL_USE,android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED,android.permission.INTERNET,android.permission.MANAGE_EXTERNAL_STORAGE,android.permission.MANAGE_OWN_CALLS,android.permission.MODIFY_AUDIO_SETTINGS,android.permission.POST_NOTIFICATIONS,android.permission.QUERY_ALL_PACKAGES,android.permission.READ_CONTACTS,android.permission.READ_EXTERNAL_STORAGE,android.permission.READ_PHONE_NUMBERS,android.permission.READ_PHONE_STATE,android.permission.READ_SMS,android.permission.RECEIVE_BOOT_COMPLETED,android.permission.RECEIVE_SMS,android.permission.RECORD_AUDIO,android.permission.REQUEST_DELETE_PACKAGES,android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.SCHEDULE_EXACT_ALARM,android.permission.SYSTEM_ALERT_WINDOW,android.permission.WAKE_LOCK,android.permission.WRITE_EXTERNAL_STORAGE,com.android.vending.BILLING,com.android.vending.CHECK_LICENSE,com.google.android.c2dm.permission.RECEIVE,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE,com.google.android.gms.permission.AD_ID,com.google.android.providers.gsf.permission.READ_GSERVICES,com.google.android.providers.gsf.permission.WRITE_GSERVICES,com.huawei.appmarket.service.commondata.permission.GET_COMMON_DATA,com.samsung.android.mapsagent.permission.READ_APP_INFO,com.surfshark.vpnclient.android.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}'),
  ('com.fctv77.app', '9dc7d4202e31b81fcef60937d02cfeac67e260559c299b47d82cc0c521f9117e', 325, '3.0.325', 21, 'https://app96.ycutt15mm.cfd/apk-download-fctv-app',
   '1bf2e26cc00fa85d45c582606f7a158d4907d2137a75a35f40c48cda98d355ab', 15507125, 'FCTV33',
   '{android.permission.ACCESS_ADSERVICES_AD_ID,android.permission.ACCESS_ADSERVICES_ATTRIBUTION,android.permission.ACCESS_NETWORK_STATE,android.permission.ACCESS_WIFI_STATE,android.permission.INTERNET,android.permission.QUERY_ALL_PACKAGES,android.permission.READ_EXTERNAL_STORAGE,android.permission.REQUEST_INSTALL_PACKAGES,android.permission.WAKE_LOCK,android.permission.WRITE_EXTERNAL_STORAGE,com.fctv77.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION,com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE,com.google.android.gms.permission.AD_ID}'),
  ('stream.retroguide.player', 'd752cffa12c22e8703ab2b22a7cc0df5eb574a90d6fd53dad2ea67bc0de9cf74', 14, '2.3', 22, 'https://retroguideapp.com/get',
   'cf19e4831e261152702ff21a55626dba4f9afe38f5c8b11c8325bb590d2611c4', 2742338, 'RetroGuide Player',
   '{android.permission.ACCESS_NETWORK_STATE,android.permission.INTERNET,android.permission.REQUEST_INSTALL_PACKAGES,stream.retroguide.player.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION}')
) n(package, cert, code, name, min_sdk, url, sha, size, label, perms)
join public.apps a on a.package_name = n.package and a.cert_sha256 = n.cert
where a.status = 'live'
  and n.code > (select max(v.version_code) from public.versions v where v.app_id = a.id)
  and not exists (select 1 from public.versions v where v.file_sha256 = n.sha);
