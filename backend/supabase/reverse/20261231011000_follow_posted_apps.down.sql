-- Undo 20261231011000. Sources already added stay; they can be switched off with enabled = false.
begin;
drop trigger apps_follow on public.apps;
drop function private.apps_follow();
drop function private.follow_app(uuid);
commit;
