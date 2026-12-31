-- Browser extensions (migrations 20261231006000 and 20261231007000).
begin;
create extension if not exists pgtap with schema extensions;
select no_plan();

create function pg_temp.app(n int) returns uuid language sql immutable as $$ select ('5eed0001-0000-4000-8000-000000000' || n)::uuid $$;
grant execute on all functions in schema pg_temp to anon;

set local role anon;
select is((select count(*)::int from public.catalog_apps() where id between pg_temp.app(184) and pg_temp.app(197)), 14, 'fourteen new extensions are listed');
select is((select platforms::text from public.catalog_apps() where id = pg_temp.app(185)), '{chrome,firefox,edge,safari}', 'with their browsers');
select is((select count(*)::int from public.catalog_apps('firefox') where id between pg_temp.app(184) and pg_temp.app(197)), 14, 'all of them for Firefox');
select ok((select platforms::text from public.catalog_apps() where id = pg_temp.app(115)) like '{android,%chrome,firefox,edge}', 'Bitwarden''s joins its page');
select ok(not exists (select 1 from public.catalog_apps() where id between pg_temp.app(184) and pg_temp.app(197)
  and (short_code is null or category is null or open_source is not true or icon_url !~ '/seed/ext-[a-z-]+[.]webp$')), 'each has a code, a category and an icon');
select is(jsonb_array_length(public.catalog_app(pg_temp.app(186)) -> 'downloads'), 4, 'a page has a link per browser');
select is((select count(*)::int from public.apps where id between pg_temp.app(184) and pg_temp.app(197)), 0, 'TVs never get one');
select is((select count(*)::int from public.search_apps('ublock')), 0, 'not in their search either');
reset role;

create function pg_temp.dl(p text, k text, u text) returns void language sql as $$
  insert into public.downloads (app_id, platform, kind, url) values (pg_temp.app(184), p::public.platform, k::public.download_kind, u) $$;
select lives_ok($$ select pg_temp.dl('chrome', 'store', 'https://chromewebstore.google.com/detail/x') $$, 'a link to the browser''s store');
select throws_ok(format('select pg_temp.dl(%L, %L, %L)', p, 'store', u), '23514', null, p || ' only through its own store')
from (values ('chrome', 'https://example.org/x'), ('chrome', 'https://chromewebstore.google.com.example.org/detail/x'),
             ('firefox', 'https://chromewebstore.google.com/detail/x'), ('edge', 'https://www.microsoft.com/x'), ('safari', 'https://testflight.apple.com/x')) v(p, u);
select throws_ok($$ select pg_temp.dl('chrome', 'web', 'https://chromewebstore.google.com/detail/x') $$, '23514', null, 'and never as a website');

select * from finish();
rollback;
