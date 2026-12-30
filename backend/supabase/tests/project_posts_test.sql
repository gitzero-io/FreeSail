-- Posting for Windows, macOS, Linux, iOS and the web (decision 0021).
begin;
create extension if not exists pgtap with schema extensions;
select no_plan();
update public.downloads set scan_status = 'clean' where scan_status = 'pending';   -- drafts from migrations wait for a scan too
select set_config('request.jwt.claims', '{"role":"service_role"}', true);

-- aa01 is GitHub user "maker"; aa02 has no GitHub account.
insert into auth.users (id) values ('00000000-0000-0000-0000-00000000aa01'), ('00000000-0000-0000-0000-00000000aa02');
insert into auth.identities (provider_id, user_id, identity_data, provider)
values ('991', '00000000-0000-0000-0000-00000000aa01', '{"sub":"991","user_name":"Maker"}', 'github');
create function pg_temp.maker() returns uuid language sql as $$ select '00000000-0000-0000-0000-00000000aa01'::uuid $$;
create function pg_temp.other() returns uuid language sql as $$ select '00000000-0000-0000-0000-00000000aa02'::uuid $$;

create temp table t (k text primary key, d jsonb, c jsonb);
create function pg_temp.f(sha text, repo text default 'maker/app', o jsonb default '{}') returns jsonb language sql as $$
  select jsonb_build_object('platform', 'windows', 'kind', 'file', 'arch', 'x64', 'format', 'exe', 'version_name', '1.0',
    'url', 'https://github.com/' || repo || '/releases/download/v1/' || sha || '.exe',
    'file_sha256', repeat(sha, 32), 'file_size', 10, 'scan_status', 'clean', 'scan_hits', 0) || o $$;
create function pg_temp.draft(name text, dl jsonb, repo text default 'maker/app', usr uuid default pg_temp.maker(), o jsonb default '{}')
returns jsonb language sql as $$
  select public.create_project_draft(usr, jsonb_build_object('name', name, 'description', 'x', 'tags', '["tools"]'::jsonb,
    'preview_urls', '[]'::jsonb, 'source_url', 'https://github.com/' || repo, 'download', dl) || o) $$;
create function pg_temp.go(k text, name text, dl jsonb, repo text default 'maker/app', usr uuid default pg_temp.maker(), o jsonb default '{}')
returns text language plpgsql as $$
declare d jsonb := pg_temp.draft(name, dl, repo, usr, o); begin
  insert into t values (k, d, public.confirm_post((d ->> 'post_id')::uuid, usr));
  return (select c ->> 'status' from t where t.k = go.k);
end $$;
create function pg_temp.post(key text) returns uuid language sql as $$ select (d ->> 'post_id')::uuid from t where k = key $$;
create function pg_temp.app(key text) returns uuid language sql as $$ select (d ->> 'app_id')::uuid from t where k = key $$;
create function pg_temp.st(key text) returns text language sql as $$
  select (select status::text from public.posts where id = pg_temp.post(key)) || ' ' || (select status::text from public.apps where id = pg_temp.app(key)) $$;
create function pg_temp.why(key text) returns text[] language sql as $$ select review_reasons from public.posts where id = pg_temp.post(key) $$;
create function pg_temp.dl(key text) returns uuid language sql as $$ select id from public.downloads where post_id = pg_temp.post(key) order by created_at limit 1 $$;

-- Closed until the owner opens it.
select throws_ok($$ select pg_temp.draft('Quartz Heron', pg_temp.f('a1')) $$, 'P0001', 'other_systems_closed', 'posting starts closed');
update public.users set role = 'moderator' where id = pg_temp.maker();
select lives_ok($$ select public.check_project_post(pg_temp.maker()) $$, 'a moderator may try it');
update public.users set role = 'user' where id = pg_temp.maker();
update private.post_settings set other_systems = true;

-- Clean, from the poster's own repository: published.
select is(pg_temp.go('own', 'Quartz Heron', pg_temp.f('a1')), 'live', 'own project, clean: live at once');
select is(pg_temp.st('own'), 'live live', 'with its app');
select isnt((select c ->> 'short_code' from t where k = 'own'), null, 'it gets a code');
select is((select approved_post_count from public.users where id = pg_temp.maker()), 1, 'it counts as approved');
select is(public.catalog_app(pg_temp.app('own')) -> 'downloads' -> 0 ->> 'format', 'exe', 'the website sees it');
set local role anon;
select is((select count(*)::int from public.apps a where a.name = 'Quartz Heron'), 0, 'TVs do not');
reset role;

-- Clean, but someone else's.
select is(pg_temp.go('theirs', 'Umber Falcon', pg_temp.f('a2', 'someone/thing'), 'someone/thing'), 'review', 'someone else''s project waits');
select ok('not_project_owner' = any (pg_temp.why('theirs')), 'and says why');
select is(pg_temp.go('nogh', 'Cobalt Walrus', pg_temp.f('a3', 'maker/two'), 'maker/two', pg_temp.other()), 'review', 'without a GitHub account too');
select is(pg_temp.go('mixed', 'Saffron Newt', pg_temp.f('a4', 'someone/thing'), 'maker/three'), 'review', 'own project, but the file is from elsewhere');
select is(pg_temp.go('raw', 'Teal Marmot', pg_temp.f('a5', 'maker/four', '{"url":"https://github.com/maker/four/raw/main/a.exe"}'), 'maker/four'), 'review', 'a file that isn''t on a release can change: waits');
select is(pg_temp.go('fork', 'Ochre Lynx', pg_temp.f('a6', 'maker/five', '{"review_reasons":["forked_repository"]}'), 'maker/five'), 'review', 'a fork waits');
select lives_ok($$ select public.approve_post(pg_temp.post('theirs')) $$, 'a moderator can approve');
select is(pg_temp.st('theirs'), 'live live', 'and it goes live');

-- Engines object, or no result.
select is(pg_temp.go('iffy', 'Indigo Stoat', pg_temp.f('a7', 'maker/six', '{"scan_status":"unknown","scan_hits":1}'), 'maker/six'), 'review', 'one engine objects: a person decides');
select ok(private.needs_person('review', pg_temp.why('iffy')), 'and is told');
select is(pg_temp.go('wait', 'Crimson Tapir', pg_temp.f('a8', 'maker/seven', '{"scan_status":"pending"}'), 'maker/seven'), 'review', 'not scanned yet: waits');
select throws_ok($$ select public.approve_post(pg_temp.post('wait')) $$, 'P0001', 'scan_not_finished', 'not even a moderator can skip the scan');
select is((select count(*)::int from public.claim_download_scan() where download_id = pg_temp.dl('wait') and format = 'exe'), 1, 'its file is next to be scanned');
select is((select count(*)::int from public.claim_download_scan()), 0, 'and not claimed twice');
select public.record_download_scan(pg_temp.dl('wait'), 'clean', 0);
select is(pg_temp.st('wait'), 'live live', 'clean: goes live by itself');
select is(pg_temp.go('obj', 'Mauve Badger', pg_temp.f('a9', 'maker/eight', '{"scan_status":"pending"}'), 'maker/eight'), 'review', 'waits');
select public.record_download_scan(pg_temp.dl('obj'), 'unknown', 2);
select is(pg_temp.st('obj'), 'review review', 'an objection later holds it');
select ok('engines_object:2' = any (pg_temp.why('obj')) and not 'malware_scan_pending' = any (pg_temp.why('obj')), 'with the reason');

-- New to VirusTotal: two clean results an hour apart.
select is(pg_temp.go('fresh', 'Amber Civet', pg_temp.f('b1', 'maker/nine', '{"scan_status":"pending","scan_unseen":true}'), 'maker/nine'), 'review', 'a brand-new file waits');
select public.record_download_scan(pg_temp.dl('fresh'), 'clean', 0);
select is(pg_temp.st('fresh'), 'review review', 'one clean result is not enough');
update private.download_scan_results set checked_at = now() - interval '61 minutes' where download_id = pg_temp.dl('fresh');
update public.downloads set scan_checked_at = now() - interval '61 minutes' where id = pg_temp.dl('fresh');
select is((select count(*)::int from public.claim_download_scan()), 1, 'it is checked again');
select public.record_download_scan(pg_temp.dl('fresh'), 'clean', 0);
select is(pg_temp.st('fresh'), 'live live', 'the second lets it live');

-- Malware.
select throws_ok($$ select pg_temp.draft('Bad One', pg_temp.f('b2', 'maker/ten', '{"scan_status":"flagged"}'), 'maker/ten') $$, 'P0001', 'malware_flagged', 'known malware is refused');
update public.users set approved_post_count = 0 where id = pg_temp.maker();
delete from public.posts where id in (pg_temp.post('raw'), pg_temp.post('mixed'), pg_temp.post('fork'));  -- room under the daily limit
select is(pg_temp.go('bad', 'Pewter Shrew', pg_temp.f('b3', 'maker/ten', '{"scan_status":"pending"}'), 'maker/ten'), 'review', 'waits');
select public.record_download_scan(pg_temp.dl('bad'), 'flagged', 5);
select is(pg_temp.st('bad'), 'rejected rejected', 'malware found later is rejected');
select isnt((select c.retired_at from public.short_codes c join public.apps a on a.short_code = c.code where a.id = pg_temp.app('bad')), null, 'its code is retired');

-- Several files: all of them decide.
create temp table m as select pg_temp.draft('Violet Ibis', pg_temp.f('c1', 'maker/multi'), 'maker/multi') as d;
select is(jsonb_array_length(public.add_project_download(pg_temp.maker(), (select (d ->> 'post_id')::uuid from m),
  pg_temp.f('c2', 'maker/multi', '{"platform":"macos","format":"dmg","arch":"universal","scan_status":"pending"}')) -> 'downloads'), 2, 'a second file joins the post');
select throws_ok($$ select public.add_project_download(pg_temp.maker(), (select (d ->> 'post_id')::uuid from m), pg_temp.f('c3', 'maker/multi')) $$, 'P0001', 'duplicate_download', 'not two for the same system, processor and type');
select throws_ok($$ select public.add_project_download(pg_temp.maker(), (select (d ->> 'post_id')::uuid from m), pg_temp.f('c1', 'maker/multi', '{"arch":"x86"}')) $$, 'P0001', 'duplicate_download', 'nor the same file twice');
select throws_ok($$ select public.add_project_download(pg_temp.other(), (select (d ->> 'post_id')::uuid from m), pg_temp.f('c3', 'maker/multi')) $$, 'P0001', 'post_not_found', 'nobody else can add to it');
insert into t select 'multi', d, public.confirm_post((d ->> 'post_id')::uuid, pg_temp.maker()) from m;
select is(pg_temp.st('multi'), 'review review', 'one unfinished scan holds them all');
select public.record_download_scan((select id from public.downloads where post_id = pg_temp.post('multi') and platform = 'macos'), 'clean', 0);
select is(pg_temp.st('multi'), 'live live', 'then all go live');
select is((select count(*)::int from public.downloads where post_id = pg_temp.post('multi') and status = 'live'), 2, 'both of them');
select throws_ok($$ select public.add_project_download(pg_temp.maker(), pg_temp.post('multi'), pg_temp.f('c4', 'maker/multi', '{"arch":"arm64"}')) $$, 'P0001', 'post_not_found', 'a confirmed post can''t grow');

-- Duplicates.
select throws_ok($$ select pg_temp.draft('Copy', pg_temp.f('a1', 'other/copy'), 'other/copy', pg_temp.other()) $$, 'P0001', 'identical_file', 'the same file is refused');
select throws_ok($$ select pg_temp.draft('Quartz Heron Two', pg_temp.f('d1')) $$, 'P0001', 'project_exists', 'a project that is listed is not listed twice');
select is(pg_temp.go('sep', 'Plaid Ocelot', pg_temp.f('d1'), 'maker/app', pg_temp.maker(), '{"separate":true}'), 'review', 'a second app from one repository: a person decides');
select is(pg_temp.go('look', 'Quartz Heron', pg_temp.f('d2', 'fake/heron'), 'fake/heron', pg_temp.other()), 'review', 'a look-alike waits');
select ok('lookalike' = any (pg_temp.why('look')), 'as a look-alike');

-- Updates.
delete from public.posts where user_id = pg_temp.maker() and id not in (pg_temp.post('own'), pg_temp.post('multi'));
create function pg_temp.upd(k text, dl jsonb, usr uuid default pg_temp.maker(), target text default 'own') returns text language plpgsql as $$
declare d jsonb := public.create_project_draft(usr, jsonb_build_object('app_id', pg_temp.app(target), 'download', dl)); begin
  insert into t values (k, d, public.confirm_post((d ->> 'post_id')::uuid, usr));
  return (select c ->> 'status' from t where t.k = upd.k); end $$;
select is(pg_temp.upd('v2', pg_temp.f('e1', 'maker/app', '{"version_name":"2.0"}')), 'live', 'the owner''s new version goes live');
select is((select string_agg(version_name || ':' || status, ' ' order by version_name) from public.downloads where app_id = pg_temp.app('own')), '1.0:removed 2.0:live', 'in place of the old one');
select is((select c ->> 'short_code' from t where k = 'v2'), (select c ->> 'short_code' from t where k = 'own'), 'under the same code');
select is(pg_temp.upd('swap', pg_temp.f('e2', 'maker/app', '{"version_name":"2.0"}')), 'review', 'another file as the same version waits');
select is(pg_temp.upd('stranger', pg_temp.f('e3', 'evil/app', '{"version_name":"3.0"}'), pg_temp.other()), 'review', 'a stranger''s update waits');
select public.reject_post(pg_temp.post('stranger'), array['not yours']);
select is(pg_temp.st('stranger'), 'rejected live', 'rejecting it leaves the app alone');
select is((select version_name from public.downloads where app_id = pg_temp.app('own') and status = 'live'), '2.0', 'and its download');
select lives_ok($$ select public.create_project_draft(pg_temp.other(), jsonb_build_object('app_id', pg_temp.app('own'), 'download', pg_temp.f('e3', 'evil/app', '{"version_name":"3.0"}'))) $$, 'a rejected file can be posted again');

-- Links are always reviewed.
create function pg_temp.link(u text) returns jsonb language sql as $$ select jsonb_build_object('platform', 'ios', 'kind', 'store', 'url', u) $$;
select is(pg_temp.go('ios', 'Fuchsia Gecko', pg_temp.link('https://apps.apple.com/us/app/fg/id123'), 'maker/gecko'), 'review', 'a store page waits for a person');
select throws_ok($$ select pg_temp.draft('Again', pg_temp.link('https://apps.apple.com/gb/app/other-name/id123?mt=8'), 'x/y', pg_temp.other()) $$, 'P0001', 'identical_link', 'the same page in another country is the same');
select lives_ok($$ select public.approve_post(pg_temp.post('ios')) $$, 'approving needs no scan');
select is(pg_temp.st('ios'), 'live live', 'and lists it');

-- 18+ shows nowhere yet, so a person decides.
select is(pg_temp.go('adult', 'Scarlet Moth', pg_temp.f('f1', 'maker/moth'), 'maker/moth', pg_temp.maker(), '{"is_adult":true}'), 'review', 'an 18+ project waits');

-- Drafts.
create temp table dr as select pg_temp.draft('Lilac Stork', pg_temp.f('f2', 'maker/stork'), 'maker/stork') as d;
create temp table dr2 as select pg_temp.draft('Lilac Stork', pg_temp.f('f2', 'maker/stork'), 'maker/stork') as d;
select is((select status::text from public.posts where id = (select (d ->> 'post_id')::uuid from dr)), 'rejected', 'trying again replaces your draft');
select throws_ok($$ select pg_temp.draft('Mine', pg_temp.f('f2', 'maker/stork'), 'q/q', pg_temp.other()) $$, 'P0001', 'file_pending_elsewhere', 'but not somebody else''s');
select public.discard_own_draft((select (d ->> 'post_id')::uuid from dr2), pg_temp.maker());
select is((select count(*)::int from public.apps where name = 'Lilac Stork') + (select count(*)::int from public.downloads where file_sha256 = repeat('f2', 32)), 0, 'a discarded draft leaves nothing');
update public.posts set files_added = 20 where id = (select (d ->> 'post_id')::uuid from dr2);
select throws_ok($$ select public.check_project_post(pg_temp.maker()) $$, 'P0001', 'files_rate_limited', 'discarded files count towards the daily limit');

-- The switch for everything, and the scan budget.
update private.scan_usage set used = 0, downloads = 0;
select ok(public.take_download_scan_quota(150), 'other systems have their own share');
select ok(not public.take_download_scan_quota(1), 'and no more');
select ok(public.take_scan_quota(100), 'which leaves Android the rest');

-- Nobody can call this from outside.
select is((select count(*)::int from pg_proc p where p.proname in ('create_project_draft','add_project_download','check_project_post','claim_download_scan','record_download_scan','note_download_unseen','take_download_scan_quota','retry_download_scans')
  and (has_function_privilege('anon', p.oid, 'execute') or has_function_privilege('authenticated', p.oid, 'execute'))), 0, 'only the posting service');
select is((select count(*)::int from pg_proc p join pg_namespace n on n.oid = p.pronamespace where n.nspname = 'private'
  and p.proname in ('confirm_project','publish_project','reject_project','add_download') and has_function_privilege('authenticated', p.oid, 'execute')), 0, 'nor the parts inside');
select * from finish();
rollback;
