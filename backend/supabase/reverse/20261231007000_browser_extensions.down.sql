-- Undo 20261231007000: the extensions leave the site. Their pages, reviews and codes are kept.
-- Also allows any store address for a browser again; run this before adding other extensions elsewhere.
begin;
update public.apps set status = 'removed'
where id between '5eed0001-0000-4000-8000-000000000184' and '5eed0001-0000-4000-8000-000000000197' and package_name is null;
update public.downloads set status = 'removed' where platform in ('chrome', 'firefox', 'edge', 'safari');
alter table public.downloads drop constraint downloads_browser_store;
commit;
