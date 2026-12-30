-- 'mobile' doesn't count toward an app's three tags (migration 20261230002000).
begin;
create extension if not exists pgtap with schema extensions;
select plan(4);
create function pg_temp.tagged(t text[]) returns text language sql as $$
  select format('insert into public.apps (package_name, cert_sha256, name, developer_name, source_type, status, tags) values (%L, repeat(''d'', 64), ''Zpt'', ''Dev'', ''github'', ''live'', %L)', 'org.pt.a' || md5(t::text), t)
$$;
select lives_ok(pg_temp.tagged('{a,b,c}'), 'three tags');
select lives_ok(pg_temp.tagged('{a,b,c,mobile}'), 'and the phone section');
select throws_ok(pg_temp.tagged('{a,b,c,d}'), '23514', null, 'not four others');
select is((select count(*)::int from public.apps where 'mobile' = any (tags) and category is distinct from private.category_for(array_remove(tags, 'mobile'), is_adult)
           and category = private.category_for(tags, is_adult)), 0, 'and it never decides the category');
select * from finish();
rollback;
