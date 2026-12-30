-- One category per app, tidy tags and facts (decision 0023).
begin;
-- The versions below are not about scanning (decision 0027).
alter table public.versions disable trigger versions_need_scan_insert, disable trigger versions_need_scan_update;
create extension if not exists pgtap with schema extensions;
select no_plan();
insert into auth.users (id) values (md5('ct-owner')::uuid);
create function pg_temp.app(k text) returns uuid language sql as $$ select md5('ct-' || k)::uuid $$;
create function pg_temp.add(k text, tg text[], cat text default null) returns void language sql as $$
  insert into public.apps (id, package_name, cert_sha256, name, developer_name, tags, category, source_type, status, owner_id)
  values (pg_temp.app(k), 'ct.' || k, repeat(md5(k), 2), 'Zct ' || k, 'Ct', tg, cat, 'apk_url', 'draft', md5('ct-owner')::uuid);
  insert into public.versions (id, app_id, version_code, version_name, min_sdk, apk_url, file_sha256, file_size, cert_sha256, scan_status, status)
  values (md5('ctv-' || k)::uuid, pg_temp.app(k), 1, '1', 21, 'https://example.com/a.apk', repeat(md5(k), 2), 1, repeat(md5(k), 2), 'clean', 'live');
  update public.apps set latest_version_id = md5('ctv-' || k)::uuid, status = 'live' where id = pg_temp.app(k);
$$;
create function pg_temp.of(cat text) returns text[] language sql as $$
  select coalesce(array_agg(name order by name), '{}') from public.search_apps('Zct', cat, 'name', 60) where name like 'Zct %' $$;

select is(private.clean_tags(array['Players', 'player', 'Home screen', 'utilities', 'Mine']), array['player', 'launcher', 'tools', 'Mine'], 'one spelling, no doubles, in order');
select is(private.clean_tags('{}'), '{}', 'no tags stay no tags');
select is(private.category_for(tg::text[]), want, tg || ' -> ' || coalesce(want, 'nothing')) from (values
  ('{media,players,live tv}', 'live_tv'), ('{tools,vpn}', 'network'), ('{ad-free}', null), ('{media}', 'players'), ('{Music,Tools}', 'music'),
  ('{Emulators}', 'games'), ('{media server,video}', 'servers'), ('{tools}', 'utilities'), ('{kids,games}', 'kids')) x (tg, want);
select is((select count(*)::int from (select distinct private.category_for(array[t]) c from unnest(array['Media','Launchers','Players','Launcher','Player','Emulator','Sports','Live TV','Music','Games','Emulators','Browser','VPN','Utilities','Tools','Kids','Productivity','Developer tools','Photos','Streaming','Media server','Files','Privacy','Smart home','Screensaver','App store']) t) x where c is null), 0, 'every tag on the posting pages leads to a category');

select pg_temp.add('film', '{Players}'); select pg_temp.add('server', '{video}', 'servers'); select pg_temp.add('tidy', '{utilities}'); select pg_temp.add('none', '{ad-free}');
select is((select category from public.apps where id = pg_temp.app('film')), 'players', 'a new app gets its category from its tags');
select is((select tags from public.apps where id = pg_temp.app('film')), array['player'], 'and tidy tags');
select is((select category from public.apps where id = pg_temp.app('server')), 'servers', 'a chosen category stays');
select is(pg_temp.of('video'), array['Zct film', 'Zct server'], 'a group has all its categories, as TV versions ask for it');
select is(pg_temp.of('servers'), array['Zct server'], 'and one category just its own');
select is(pg_temp.of('tools'), array['Zct tidy'], 'tools has its categories too');
select is(pg_temp.of(null), array['Zct film', 'Zct none', 'Zct server', 'Zct tidy'], 'an app without a category is still in the full list');
select lives_ok(format('select * from public.search_apps(null, %L)', c), c || ' is known') from unnest(array['video','music','games','live_tv','browsers','network','launchers','tools','kids']) c;
update public.apps set tags = '{music}' where id in (pg_temp.app('film'), pg_temp.app('server'));
select results_eq($$ select category from public.apps where id in (pg_temp.app('film'), pg_temp.app('server')) order by 1 $$, array['music', 'servers'], 'new tags move an app, but not out of a chosen category');
update public.apps set tags = '{player}' where id = pg_temp.app('film');
update public.apps set tags = '{kids,player}' where id = pg_temp.app('film');
select is((select category from public.apps where id = pg_temp.app('film')), 'kids', 'for kids');
update public.apps set is_adult = true where id = pg_temp.app('film');
select is((select category from public.apps where id = pg_temp.app('film')), 'players', 'an app that becomes 18+ leaves Kids');
update public.apps set is_adult = false, tags = '{player}' where id = pg_temp.app('film');
select throws_ok($$ update public.apps set category = 'nope' where id = pg_temp.app('film') $$, '23503', null, 'an unknown category is refused');
select throws_ok($$ update public.apps set price = 'cheap' where id = pg_temp.app('film') $$, '23514', null, 'and an unknown price');

update public.apps set open_source = true, price = 'free', needs_account = false where id = pg_temp.app('film');
grant execute on function pg_temp.app(text) to anon;
set local role anon;
select results_eq($$ select category, category_group, open_source, price, needs_account, updated_at is not null from public.catalog_apps() where name = 'Zct film' $$,
  $$ values ('players', 'video', true, 'free', false, true) $$, 'the website gets the facts');
select results_eq($$ select open_source, price, needs_account from public.catalog_apps() where name = 'Zct tidy' $$, $$ values (null::boolean, null::text, null::boolean) $$, 'what nobody knows stays unknown');
select is(public.catalog_app(pg_temp.app('film')) ->> 'price', 'free', 'also on its own page');
-- Filters: Zct film is open source, free and needs no account; nobody knows about the others.
select results_eq(format($$ select name from public.search_apps('Zct', p_sort => 'name', p_only => %L) where name like 'Zct %%' $$, o), array['Zct film'], o || ' only') from unnest(array['{open}', '{free}', '{noaccount}', '{open,free,noaccount}']) o;
select is((select count(*)::int from public.search_apps('Zct', p_only => '{open,tv}') where name like 'Zct %'), 0, 'all filters must fit; unknown is not yes');
select is((select count(*)::int from public.search_apps('Zct', p_only => '{}') where name like 'Zct %'), 4, 'no filter');
select results_eq($$ select name from public.search_apps('Zct', 'players', 'name', 60, p_only => '{open}') $$, array['Zct film'], 'with a category');
select throws_ok($$ select * from public.search_apps(p_only => '{cheap}') $$, 'P0001', 'invalid_filter', 'an unknown filter is refused');
select throws_ok('select * from private.categories', '42501', null, 'visitors cannot read the table');
reset role;

-- The sample apps. On a new database they come after the migration, so only the tags sort them.
select is((select count(*)::int from public.apps where status = 'live' and category is null and name not like 'Zct %' and id::text like '5eed0001%'), 0, 'every seeded app has a category');
select is((select count(*)::int from public.apps where tags && array['players', 'launchers', 'utilities', 'home screen']), 0, 'no doubled spellings left');
select * from finish();
rollback;
