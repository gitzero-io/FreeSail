-- Undo 20261231010000. Pictures already added stay; to take those off too, first run the line below.
--   update public.apps a set preview_urls = '{}' from private.screenshot_checks c where c.app_id = a.id and c.outcome = 'found' and a.preview_urls = c.urls;
begin;
select cron.unschedule('freesail-screenshots');
drop function private.request_screenshots();
drop function private.remove_auto_screenshots(text);
drop function public.record_screenshots(uuid, text, text, text[]);
drop function public.claim_screenshots(int);
drop function private.screenshot_candidates();
drop table private.screenshot_checks;
commit;
