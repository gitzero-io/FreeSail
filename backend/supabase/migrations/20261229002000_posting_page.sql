-- What the posting page and My posts read (decision 0021, step 3). Both only read.

-- May the caller post for other systems? The page stays hidden until this says yes.
create function public.other_systems_open()
returns boolean language sql stable security definer set search_path = '' as $$
  select public.is_moderator() or coalesce((select s.other_systems from private.post_settings s), false);
$$;
revoke execute on function public.other_systems_open() from public;
grant execute on function public.other_systems_open() to anon, authenticated, service_role;

-- The caller's own posts. The apps table never returns projects without an Android version,
-- not even to their owner (0019), so their names come from here.
create function public.my_posts(p_limit int default 100)
returns table (
  id uuid, status public.listing_status, kind public.post_kind, review_reasons text[], rejection_reasons text[],
  created_at timestamptz, name text, short_code text, icon_url text, app_status public.listing_status,
  platforms public.platform[]
)
language sql stable security definer set search_path = '' as $$
  select p.id, p.status, p.kind, p.review_reasons, p.rejection_reasons, p.created_at,
         a.name, a.short_code::text, a.icon_url, a.status,
         case when p.version_id is not null then array['android'::public.platform]
           else (select coalesce(array_agg(distinct d.platform order by d.platform), '{}')
                 from public.downloads d where d.post_id = p.id) end
  from public.posts p
  left join public.apps a on a.id = p.app_id
  where p.user_id = auth.uid() and p.status <> 'draft'
  order by p.created_at desc, p.id
  limit least(greatest(coalesce(p_limit, 100), 1), 100);
$$;
revoke execute on function public.my_posts(int) from public, anon;
grant execute on function public.my_posts(int) to authenticated, service_role;
