-- Files for other systems on a draft added by a migration (20261229010000) get scanned.
begin;
create extension if not exists pgtap with schema extensions;
select no_plan();

update private.scan_usage set used = 0, downloads = 0;
update public.downloads set scan_status = 'clean' where scan_status = 'pending';   -- only the ones below are due
insert into auth.users (id) values (md5('sd-owner')::uuid);
insert into public.apps (id, name, developer_name, source_type, source_url, status, owner_id)
select md5('sd-' || k)::uuid, 'Sd ' || k, 'Dev', 'github', 'https://github.com/sd/' || k, 'draft', case when k = 'owned' then md5('sd-owner')::uuid end
from unnest(array['seeded', 'owned', 'bad']) k;
insert into public.downloads (id, app_id, platform, kind, url, arch, format, file_sha256, file_size)
select md5('sd-f-' || k)::uuid, md5('sd-' || k)::uuid, 'windows', 'file', 'https://example.org/' || k || '.exe', 'x64', 'exe', md5(k) || md5('sd'), 10
from unnest(array['owned', 'seeded']) k;
insert into public.downloads (app_id, platform, kind, url) values (md5('sd-seeded')::uuid, 'web', 'web', 'https://example.org');

select results_eq($$ select download_id from public.claim_download_scan() $$, array[md5('sd-f-seeded')::uuid], 'the seeded file is next');
select is((select count(*)::int from public.claim_download_scan()), 0, 'not twice, no links, and no draft that has an owner');
select public.note_download_unseen(md5('sd-f-seeded')::uuid);
select public.record_download_scan(md5('sd-f-seeded')::uuid, 'clean', 0);
select results_eq($$ select scan_status::text, status::text from public.downloads where id = md5('sd-f-seeded')::uuid $$,
  $$ values ('clean', 'draft') $$, 'a clean result is saved and publishes nothing');
select is((select status::text from public.apps where id = md5('sd-seeded')::uuid), 'draft', 'the project stays hidden');
update private.download_scan_results set checked_at = now() - interval '61 minutes' where download_id = md5('sd-f-seeded')::uuid;
update public.downloads set scan_checked_at = now() - interval '61 minutes' where id = md5('sd-f-seeded')::uuid;
select is((select count(*)::int from public.claim_download_scan()), 1, 'a file new to VirusTotal is checked a second time');
select public.record_download_scan(md5('sd-f-seeded')::uuid, 'clean', 0);
select ok(private.download_scan_confirmed(md5('sd-f-seeded')::uuid), 'and then confirmed');

insert into public.downloads (id, app_id, platform, kind, url, arch, format, file_sha256, file_size)
values (md5('sd-f-bad')::uuid, md5('sd-bad')::uuid, 'windows', 'file', 'https://example.org/bad.exe', 'x64', 'exe', md5('bad') || md5('sd'), 10);
select lives_ok($$ select public.record_download_scan(md5('sd-f-bad')::uuid, 'flagged', 5) $$, 'malware is recorded without a post');
select is((select scan_status::text || ' ' || status::text from public.downloads where id = md5('sd-f-bad')::uuid), 'flagged draft', 'and stays hidden');

select * from finish();
rollback;
