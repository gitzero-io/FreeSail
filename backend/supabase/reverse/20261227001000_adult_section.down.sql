-- Reverses 20261227001000_adult_section.sql. TVs with the 18+ section then show "couldn't load" there.
-- report_app: run its definition from 20261224004000_report_app.sql again (create or replace).
drop function if exists public.adult_apps();
drop function if exists public.adult_app(uuid);
