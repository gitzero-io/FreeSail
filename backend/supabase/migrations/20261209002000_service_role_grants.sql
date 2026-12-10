-- The ingest Edge Function connects as service_role. The local Supabase image
-- grants service_role every new function and table by default; hosted projects
-- don't, so posting failed there with "permission denied". Grant exactly what
-- the function uses, explicitly, so both behave the same.

grant execute on function public.classify_submission(text, text, text, bigint, uuid) to service_role;
grant execute on function public.create_draft(uuid, jsonb) to service_role;
grant execute on function public.confirm_post(uuid, uuid) to service_role;
grant execute on function public.discard_own_draft(uuid, uuid) to service_role;
grant execute on function public.record_rejected_post(uuid, text[]) to service_role;
grant execute on function public.resolve_post_pairing(text, text, text) to service_role;
grant execute on function public.record_pairing_post(uuid, uuid) to service_role;

-- The content filter reads its word list.
grant select on public.filter_terms to service_role;
