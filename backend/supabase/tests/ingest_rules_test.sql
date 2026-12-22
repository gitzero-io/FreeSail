-- pgTAP tests for the ingest rules (migration 06). Run: supabase test db
-- Uses the seeded listings (Jellyfin, Moonlight, TV Bro, Nova, Lemuroid) as
-- the "existing apps" that new submissions are compared with.
begin;
create extension if not exists pgtap with schema extensions;
select plan(65);

-- ---------------------------------------------------------------------------
-- Fixtures
-- ---------------------------------------------------------------------------
-- p = new poster, v = veteran (already has an approved post), o = other new
-- user, m = moderator
insert into auth.users (id, raw_user_meta_data) values
  ('00000000-0000-0000-0000-0000000000b1', '{"display_name":"Poppy"}'),
  ('00000000-0000-0000-0000-0000000000b2', '{"display_name":"Vera"}'),
  ('00000000-0000-0000-0000-0000000000b3', '{"display_name":"Otto"}'),
  ('00000000-0000-0000-0000-0000000000b4', '{"display_name":"Mod"}');
update public.users set approved_post_count = 1 where id = '00000000-0000-0000-0000-0000000000b2';
update public.users set role = 'moderator'      where id = '00000000-0000-0000-0000-0000000000b4';

-- Submission payload. cert/file are 2 hex chars repeated to 64.
create function pg_temp.pl(pkg text, cert text, file text, vcode bigint, name text,
                           extra jsonb default '{}')
returns jsonb language sql as $$
  select jsonb_build_object(
    'package_name', pkg, 'cert_sha256', repeat(cert, 32), 'file_sha256', repeat(file, 32),
    'file_size', 1000, 'version_code', vcode, 'version_name', vcode::text, 'min_sdk', 23,
    'apk_url', 'https://example.org/' || file || '.apk', 'apk_label', name,
    'permissions', '["android.permission.INTERNET"]'::jsonb, 'scan_status', 'clean',
    'name', name, 'description', 'Test app', 'tags', '["tools"]'::jsonb,
    'source_type', 'apk_url', 'source_url', 'https://example.org') || extra;
$$;

create function pg_temp.classify(pkg text, cert text, file text, vcode bigint,
                                 usr uuid default '00000000-0000-0000-0000-0000000000b1')
returns jsonb language sql as $$
  select public.classify_submission(pkg, repeat(cert, 32), repeat(file, 32), vcode, usr);
$$;

create function pg_temp.app(pkg text) returns public.apps language sql as $$
  select * from public.apps where package_name = pkg order by created_at limit 1;
$$;

-- Act as the backend (service_role) for moderation calls made outside SET ROLE.
create function pg_temp.as_backend() returns void language sql as $$
  select set_config('request.jwt.claims', '{"role":"service_role"}', true);
$$;

-- ---------------------------------------------------------------------------
-- normalize_name
-- ---------------------------------------------------------------------------
select is(public.normalize_name('Jellyfin for Android TV'), 'jellyfinforandroidtv', 'normalize: lowercase, no spaces');
select is(public.normalize_name('J3LLYF1N!! 🎬'), 'jellyfin', 'normalize: de-leet, strip punctuation and emoji');
select is(public.normalize_name('Jеllyfin'), 'jellyfin', 'normalize: Cyrillic е folds to Latin e');
select is(public.normalize_name('Ｊｅｌｌｙｆｉｎ'), 'jellyfin', 'normalize: fullwidth letters fold (NFKC)');

-- ---------------------------------------------------------------------------
-- classify_submission: every row of SPEC §5.2
-- ---------------------------------------------------------------------------
select is(pg_temp.classify('org.example.fresh', 'a1', 'f1', 1) ->> 'outcome', 'new_app',
  'unknown package -> new app');

select is(
  public.classify_submission('org.jellyfin.androidtv',
    'd881796ed2a67ff6ef9f676828723c6b1fa18e09388962cba4abc4a594a69131',
    'c7e2c84f916a43d8403b117d64cfd289d0fac16fa86233e9aa06acdf90ac9701', 200299,
    '00000000-0000-0000-0000-0000000000b1'),
  jsonb_build_object('outcome', 'reject', 'reason', 'identical_file',
                     'existing_code', (pg_temp.app('org.jellyfin.androidtv')).short_code::text),
  'identical file -> reject, with the existing code'
);

select is(
  public.classify_submission('org.jellyfin.androidtv',
    'd881796ed2a67ff6ef9f676828723c6b1fa18e09388962cba4abc4a594a69131', repeat('f2', 32), 200299,
    '00000000-0000-0000-0000-0000000000b1') ->> 'reason',
  'duplicate_version',
  'same package + cert, same version code -> reject as duplicate'
);

select is(
  public.classify_submission('org.jellyfin.androidtv',
    'd881796ed2a67ff6ef9f676828723c6b1fa18e09388962cba4abc4a594a69131', repeat('f2', 32), 200300,
    '00000000-0000-0000-0000-0000000000b1'),
  jsonb_build_object('outcome', 'update', 'app_id', (pg_temp.app('org.jellyfin.androidtv')).id,
                     'review_reasons', '["update_by_non_owner"]'::jsonb),
  'same package + cert, higher version -> update; non-owner goes to review'
);

select is(
  pg_temp.classify('org.jellyfin.androidtv', 'a2', 'f3', 999999),
  jsonb_build_object('outcome', 'modified',
                     'modified_of_app_id', (pg_temp.app('org.jellyfin.androidtv')).id,
                     'modified_of_name', 'Jellyfin for Android TV',
                     'review_reasons', '["modified_version"]'::jsonb),
  'same package, different cert -> "Modified version of X", always reviewed'
);

insert into public.apps (package_name, cert_sha256, name, developer_name, source_type, status)
values ('org.example.gone', repeat('a3', 32), 'Gone App', 'Dev', 'apk_url', 'removed');
select is(pg_temp.classify('org.example.gone', 'a3', 'f4', 5) ->> 'reason', 'app_removed',
  'same package + cert as a removed app -> reject');

-- ---------------------------------------------------------------------------
-- find_lookalikes
-- ---------------------------------------------------------------------------
create function pg_temp.lookalike(name text, phash bigint default null,
                                  usr uuid default '00000000-0000-0000-0000-0000000000b1')
returns setof text language sql as $$
  select l.name || ':' || l.match
  from public.find_lookalikes(name, 'org.example.someone', phash, usr) l order by 1;
$$;

select results_eq($$ select pg_temp.lookalike('Jellyfln for Android TV') $$,
  array['Jellyfin for Android TV:name'], 'one letter off -> look-alike');
select results_eq($$ select pg_temp.lookalike('Jеllyfin for Android TV') $$,
  array['Jellyfin for Android TV:name'], 'Cyrillic look-alike letter -> look-alike');
select results_eq($$ select pg_temp.lookalike('J3llyf1n for Andr01d TV') $$,
  array['Jellyfin for Android TV:name'], 'leetspeak -> look-alike');
select results_eq($$ select pg_temp.lookalike('Jellyfin') $$,
  array['Jellyfin for Android TV:name'], 'contained name -> look-alike');
select is((select count(*) from pg_temp.lookalike('Weather Now')), 0::bigint,
  'unrelated name -> no look-alike');
select is((select count(*) from pg_temp.lookalike('TV')), 0::bigint,
  'very short names never match by containment');
select is(
  (select count(*) from public.find_lookalikes('Jellyfin', 'org.jellyfin.androidtv', null,
                                               '00000000-0000-0000-0000-0000000000b1')),
  0::bigint,
  'the same package is not its own look-alike'
);

update public.apps set icon_phash = x'0F0F0F0F0F0F0F0F'::bigint where package_name = 'com.swordfish.lemuroid';
select results_eq($$ select pg_temp.lookalike('Totally Different', x'0F0F0F0F0F0F0F08'::bigint) $$,
  array['Lemuroid:icon'], 'icon within 8 bits -> look-alike');
select is((select count(*) from pg_temp.lookalike('Totally Different', x'F0F0F0F0F0F0F0F0'::bigint)), 0::bigint,
  'very different icon -> no look-alike');

-- ---------------------------------------------------------------------------
-- Drafts and confirm: a first-time poster
-- ---------------------------------------------------------------------------
create temp table t (k text primary key, v jsonb);
grant select on t to authenticated;  -- read while acting as a signed-in user

insert into t select 'p1', public.create_draft('00000000-0000-0000-0000-0000000000b1',
  pg_temp.pl('org.example.one', 'b1', 'c1', 1, 'Pocket Notes'));
select is((select v ->> 'kind' from t where k = 'p1'), 'new_app', 'draft: new app');
select is((pg_temp.app('org.example.one')).status, 'draft', 'draft: app row is a draft');
select is((pg_temp.app('org.example.one')).short_code, null, 'draft: no code yet');
select is((pg_temp.app('org.example.one')).owner_id, '00000000-0000-0000-0000-0000000000b1'::uuid,
  'draft: poster owns the app');

-- Re-submitting the same file replaces the poster's own draft.
insert into t select 'p1b', public.create_draft('00000000-0000-0000-0000-0000000000b1',
  pg_temp.pl('org.example.one', 'b1', 'c1', 1, 'Pocket Notes', '{"review_reasons":["filter:review:plex"]}'));
select is(
  (select status::text || ':' || array_to_string(rejection_reasons, ',') from public.posts
   where id = (select (v ->> 'post_id')::uuid from t where k = 'p1')),
  'rejected:replaced_by_new_draft',
  're-submitting replaces your own draft'
);
select is((select count(*) from public.apps where package_name = 'org.example.one'), 1::bigint,
  'the replaced draft app is gone');

select throws_ok(
  $$ select public.create_draft('00000000-0000-0000-0000-0000000000b3',
       pg_temp.pl('org.example.one', 'b1', 'c1', 1, 'Pocket Notes')) $$,
  'P0001', 'file_pending_elsewhere',
  'someone else''s unconfirmed draft of the same file blocks it'
);
select throws_ok(
  $$ select public.create_draft('00000000-0000-0000-0000-0000000000b3',
       pg_temp.pl('org.example.three', 'b3', 'c3', 1, 'Otto App', '{"requested_code":"4829371"}')) $$,
  'P0001', 'custom_code_not_allowed',
  'a first-time poster cannot ask for a custom code'
);

insert into t select 'p1c', public.confirm_post(
  (select (v ->> 'post_id')::uuid from t where k = 'p1b'), '00000000-0000-0000-0000-0000000000b1');
select is((select v ->> 'status' from t where k = 'p1c'), 'review', 'a post with a brand-name match goes to review');
select ok((select v -> 'review_reasons' from t where k = 'p1c') @> '["filter:review:plex","first_post"]'::jsonb,
  'review reasons are kept');
select ok((select v ->> 'short_code' from t where k = 'p1c') ~ '^[0-9]{5,7}$', 'code assigned at confirm');
select is((select count(*) from public.lookup_code((select v ->> 'short_code' from t where k = 'p1c'))),
  0::bigint, 'the code opens nothing while in review');

select throws_ok(
  format($$ select public.confirm_post(%L, '00000000-0000-0000-0000-0000000000b1') $$,
         (select v ->> 'post_id' from t where k = 'p1b')),
  'P0001', 'post_not_draft', 'a post cannot be confirmed twice'
);
select throws_ok(
  format($$ select public.confirm_post(%L, '00000000-0000-0000-0000-0000000000b3') $$,
         (select v ->> 'post_id' from t where k = 'p1b')),
  'P0001', 'post_not_found', 'only the poster can confirm their post'
);

-- ---------------------------------------------------------------------------
-- Moderation
-- ---------------------------------------------------------------------------
-- An ordinary user cannot approve.
set local role authenticated;
select set_config('request.jwt.claims',
  '{"sub":"00000000-0000-0000-0000-0000000000b1","role":"authenticated"}', true);
select throws_ok(
  format($$ select public.approve_post(%L) $$, (select v ->> 'post_id' from t where k = 'p1b')),
  'P0001', 'not_allowed', 'a poster cannot approve their own post'
);
reset role;

-- A moderator can.
set local role authenticated;
select set_config('request.jwt.claims',
  '{"sub":"00000000-0000-0000-0000-0000000000b4","role":"authenticated"}', true);
select lives_ok(
  format($$ select public.approve_post(%L) $$, (select v ->> 'post_id' from t where k = 'p1b')),
  'a moderator can approve'
);
reset role;

select is((pg_temp.app('org.example.one')).status, 'live', 'approved app is live');
select is(
  (select kind::text from public.lookup_code((select v ->> 'short_code' from t where k = 'p1c'))),
  'app', 'its code now opens it');
select is((select approved_post_count from public.users where id = '00000000-0000-0000-0000-0000000000b1'),
  1, 'approval counts toward the poster''s approved posts');
select is((select reviewed_by from public.posts where id = (select (v ->> 'post_id')::uuid from t where k = 'p1b')),
  '00000000-0000-0000-0000-0000000000b4'::uuid, 'the reviewer is recorded');

-- ---------------------------------------------------------------------------
-- Second post: straight to live, custom code allowed
-- ---------------------------------------------------------------------------
insert into t select 'p2', public.create_draft('00000000-0000-0000-0000-0000000000b1',
  pg_temp.pl('org.example.two', 'b1', 'c2', 1, 'Quiet Clock', '{"requested_code":"4829371"}'));
insert into t select 'p2c', public.confirm_post(
  (select (v ->> 'post_id')::uuid from t where k = 'p2'), '00000000-0000-0000-0000-0000000000b1');
select is((select v ->> 'status' from t where k = 'p2c'), 'live', 'a clean second post goes live');
select is((select v ->> 'short_code' from t where k = 'p2c'), '4829371', 'with the requested custom code');
select is((select approved_post_count from public.users where id = '00000000-0000-0000-0000-0000000000b1'),
  2, 'a post that goes live counts as approved');

select throws_ok(
  $$ select public.create_draft('00000000-0000-0000-0000-0000000000b2',
       pg_temp.pl('org.example.vera', 'b2', 'c9', 1, 'Vera Tool', '{"requested_code":"4829371"}')) $$,
  'P0001', 'code_taken', 'a taken custom code is refused at draft time'
);

-- Scan not finished -> review.
insert into t select 'p3', public.create_draft('00000000-0000-0000-0000-0000000000b1',
  pg_temp.pl('org.example.three', 'b1', 'c3', 1, 'Sunny Radio', '{"scan_status":"pending"}'));
insert into t select 'p3c', public.confirm_post(
  (select (v ->> 'post_id')::uuid from t where k = 'p3'), '00000000-0000-0000-0000-0000000000b1');
select is((select v -> 'review_reasons' from t where k = 'p3c'), '["malware_scan_pending"]'::jsonb,
  'a pending malware scan sends the post to review');

-- Content-filter reasons passed in by the Edge Function are kept.
insert into t select 'p4', public.create_draft('00000000-0000-0000-0000-0000000000b1',
  pg_temp.pl('org.example.four', 'b1', 'c4', 1, 'Brandy Box', '{"review_reasons":["filter:brand"]}'));
select is((select v -> 'review_reasons' from t where k = 'p4'), '["filter:brand"]'::jsonb,
  'review reasons from the content filter are stored on the draft');

-- Look-alike -> review.
insert into t select 'p5', public.create_draft('00000000-0000-0000-0000-0000000000b2',
  pg_temp.pl('org.example.fakejelly', 'b2', 'c5', 1, 'Jellyfin for Android TV'));
select is((select v -> 'review_reasons' from t where k = 'p5'), '["lookalike"]'::jsonb,
  'a look-alike name goes to review');
insert into t select 'p5c', public.confirm_post(
  (select (v ->> 'post_id')::uuid from t where k = 'p5'), '00000000-0000-0000-0000-0000000000b2');

-- ---------------------------------------------------------------------------
-- Modified versions and updates
-- ---------------------------------------------------------------------------
insert into t select 'm1', public.create_draft('00000000-0000-0000-0000-0000000000b2',
  pg_temp.pl('com.limelight', 'b2', 'c6', 1, 'Moonlight Plus'));
insert into t select 'm1c', public.confirm_post(
  (select (v ->> 'post_id')::uuid from t where k = 'm1'), '00000000-0000-0000-0000-0000000000b2');
select is((select v ->> 'status' from t where k = 'm1c'), 'review',
  'a modified version goes to review even for a trusted poster');
select is(
  (select modified_of_app_id from public.apps where package_name = 'com.limelight' and owner_id = '00000000-0000-0000-0000-0000000000b2'),
  (select id from public.apps where package_name = 'com.limelight' and owner_id is null),
  'it is linked to the original listing'
);

-- Update by a non-owner -> review; by the owner -> live.
insert into t select 'u1', public.create_draft('00000000-0000-0000-0000-0000000000b2',
  pg_temp.pl('org.example.two', 'b1', 'c7', 2, 'ignored'));
select is((select v ->> 'kind' from t where k = 'u1'), 'update', 'same package + cert, higher version -> update');
insert into t select 'u1c', public.confirm_post(
  (select (v ->> 'post_id')::uuid from t where k = 'u1'), '00000000-0000-0000-0000-0000000000b2');
select is((select v -> 'review_reasons' from t where k = 'u1c'), '["update_by_non_owner"]'::jsonb,
  'an update by someone other than the owner goes to review');
select is((select v ->> 'short_code' from t where k = 'u1c'), '4829371', 'an update keeps the app''s code');

-- The pending non-owner update holds version 2, so the owner posts version 3.
insert into t select 'u2', public.create_draft('00000000-0000-0000-0000-0000000000b1',
  pg_temp.pl('org.example.two', 'b1', 'c8', 3, 'ignored'));
insert into t select 'u2c', public.confirm_post(
  (select (v ->> 'post_id')::uuid from t where k = 'u2'), '00000000-0000-0000-0000-0000000000b1');
select is((select v ->> 'status' from t where k = 'u2c'), 'live', 'an update by the owner goes live');
select is(
  (select version_code from public.versions where id = (pg_temp.app('org.example.two')).latest_version_id),
  3::bigint, 'and becomes the latest version'
);
select is((pg_temp.app('org.example.two')).name, 'Quiet Clock', 'an update does not change the listing');

select throws_ok(
  $$ select public.create_draft('00000000-0000-0000-0000-0000000000b1',
       pg_temp.pl('org.example.two', 'b1', 'c9', 4, 'x', '{"requested_code":"5938271"}')) $$,
  'P0001', 'code_not_for_updates', 'an update cannot ask for a new code'
);

-- ---------------------------------------------------------------------------
-- Rejection and removal
-- ---------------------------------------------------------------------------
select pg_temp.as_backend();
select throws_ok(
  format($$ select public.reject_post(%L, '{}') $$, (select v ->> 'post_id' from t where k = 'p5')),
  'P0001', 'reason_required', 'a rejection needs a reason'
);
select public.reject_post((select (v ->> 'post_id')::uuid from t where k = 'p5'), array['impersonation']);
select is((pg_temp.app('org.example.fakejelly')).status, 'rejected', 'rejecting a new app rejects the listing');
select isnt(
  (select retired_at from public.short_codes where code = (pg_temp.app('org.example.fakejelly')).short_code),
  null, 'and retires its code'
);

select public.remove_app((pg_temp.app('org.example.one')).id);
select is((pg_temp.app('org.example.one')).status, 'removed', 'a moderator can remove a live app');
select isnt(
  (select retired_at from public.short_codes where code = (pg_temp.app('org.example.one')).short_code),
  null, 'removal retires the code'
);
select is(pg_temp.classify('org.example.one', 'b1', 'cf', 99) ->> 'reason', 'app_removed',
  'a removed app cannot come back as an update');

-- ---------------------------------------------------------------------------
-- Draft expiry, rate limit, privileges
-- ---------------------------------------------------------------------------
insert into t select 'x1', public.create_draft('00000000-0000-0000-0000-0000000000b3',
  pg_temp.pl('org.example.stale', 'b3', 'd1', 1, 'Stale Draft'));
update public.posts set created_at = now() - interval '25 hours'
where id = (select (v ->> 'post_id')::uuid from t where k = 'x1');
select ok(private.expire_drafts() >= 1, 'expire_drafts discards old drafts');
select is((select count(*) from public.apps where package_name = 'org.example.stale'), 0::bigint,
  'the expired draft app is deleted (so it no longer blocks anyone)');

select public.record_rejected_post('00000000-0000-0000-0000-0000000000b3', array['filter:block'])
from generate_series(1, 10);  -- the stale draft above is >24h old, so it doesn't count
select throws_ok(
  $$ select public.create_draft('00000000-0000-0000-0000-0000000000b3',
       pg_temp.pl('org.example.eleven', 'b3', 'd2', 1, 'Eleventh')) $$,
  'P0001', 'rate_limited', 'more than 10 posts in 24 hours are refused'
);

select ok(
  not has_function_privilege('authenticated', 'public.create_draft(uuid, jsonb)', 'execute')
  and not has_function_privilege('authenticated', 'public.confirm_post(uuid, uuid)', 'execute')
  and not has_function_privilege('anon', 'public.create_draft(uuid, jsonb)', 'execute'),
  'clients cannot create or confirm drafts directly (only the Edge Function can)'
);

select * from finish();
rollback;
