-- Undo 20261231012000. TVs go back to the version's own file.
begin;
select cron.unschedule('freesail-builds');
drop function private.request_builds();
drop function public.record_build_scan(uuid, public.scan_status, integer);
drop function public.note_build_unseen(uuid);
drop function public.claim_build_scan();
drop function public.record_build_read(uuid, jsonb, text, boolean);
drop function public.claim_build_read();
drop function public.record_build_look(uuid, jsonb, text);
drop function public.claim_build_looks(integer);
drop function private.builds_to_look_at();
drop table private.build_work;
drop table private.build_looks;
drop table public.version_builds;
commit;
