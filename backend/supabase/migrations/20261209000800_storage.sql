-- FreeSail M2 / migration 08: storage buckets.
--   app-images  icons and TV banners extracted by the ingest pipeline
--               (written only by the backend; public read for the TV)
--   apks        APKs uploaded by posters (public read so the TV can
--               download them; each user writes only to their own folder)
-- Note: Supabase's free plan caps a single upload at 50 MB.

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types) values
  ('app-images', 'app-images', true, 5 * 1024 * 1024, array['image/png', 'image/webp', 'image/jpeg']),
  ('apks',       'apks',       true, 300 * 1024 * 1024,
   array['application/vnd.android.package-archive', 'application/octet-stream'])
on conflict (id) do nothing;

-- Posters upload into apks/<their user id>/<file>.apk and nowhere else.
create policy apks_upload_own_folder on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'apks'
    and (storage.foldername(name))[1] = (select auth.uid())::text
    and name ~ '^[0-9a-f-]+/[A-Za-z0-9._-]+\.apk$'
  );
