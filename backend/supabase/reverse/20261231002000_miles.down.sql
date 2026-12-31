-- Undoes 20261231002000_miles.sql. Everything earned is lost.
select cron.unschedule('freesail-miles');
drop function public.my_miles();
drop function private.award_miles();
drop function private.miles_rank(bigint);
drop table private.miles;
