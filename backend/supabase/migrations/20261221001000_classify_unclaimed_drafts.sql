-- Posting an app that we seeded as an unpublished draft (owner_id NULL) failed
-- with "Something went wrong on our side": in step 2 of classify_submission,
--   not (ap.status = 'draft' and ap.owner_id = p_user_id)
-- is NULL (not true) when owner_id is NULL, so the seeded draft was skipped,
-- the post was treated as a new app, and the insert hit
-- apps_package_name_cert_sha256_key. Seen in production 2026-12-21 for
-- TizenTube (io.gh.reisxd.tizentube.cobalt).
--
-- Fix: only the poster's own draft is skipped; an unclaimed draft now counts
-- as "another post of this app is waiting" (app_pending_elsewhere).
-- The function is otherwise unchanged from 20261209000600_ingest_rules.sql.
-- CREATE OR REPLACE keeps its grants.

create or replace function public.classify_submission(
  p_package      text,
  p_cert         text,
  p_file_sha256  text,
  p_version_code bigint,
  p_user_id      uuid
)
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  hit      record;
  existing record;
  orig     record;
  max_code bigint;
  reasons  text[] := '{}';
begin
  -- 1. Identical file already on FreeSail -> reject.
  select ver.status as version_status, ap.short_code, ap.status as app_status, ap.is_adult
  into hit
  from public.versions ver
  join public.apps ap on ap.id = ver.app_id
  where ver.file_sha256 = p_file_sha256
    and not private.is_own_draft_version(ver.id, p_user_id);
  if found then
    if hit.version_status = 'draft' then
      return jsonb_build_object('outcome', 'reject', 'reason', 'file_pending_elsewhere');
    end if;
    return jsonb_build_object('outcome', 'reject', 'reason', 'identical_file',
      'existing_code', case when hit.app_status = 'live' and not hit.is_adult then hit.short_code end);
  end if;

  -- 2. Same package + same signing cert -> it's this app: update or duplicate.
  select ap.id, ap.status, ap.owner_id, ap.short_code, ap.is_adult
  into existing
  from public.apps ap
  where ap.package_name = p_package and ap.cert_sha256 = p_cert
    and not coalesce(ap.status = 'draft' and ap.owner_id = p_user_id, false);
  if found then
    if existing.status = 'removed' then
      return jsonb_build_object('outcome', 'reject', 'reason', 'app_removed');
    end if;
    if existing.status = 'draft' then
      return jsonb_build_object('outcome', 'reject', 'reason', 'app_pending_elsewhere');
    end if;

    select max(ver.version_code) into max_code
    from public.versions ver
    where ver.app_id = existing.id and ver.status <> 'rejected'
      and not private.is_own_draft_version(ver.id, p_user_id);

    if max_code is not null and p_version_code <= max_code then
      return jsonb_build_object('outcome', 'reject', 'reason', 'duplicate_version',
        'latest_version_code', max_code,
        'existing_code', case when existing.status = 'live' and not existing.is_adult then existing.short_code end);
    end if;

    if existing.owner_id is distinct from p_user_id then
      reasons := reasons || 'update_by_non_owner'::text;
    end if;
    if existing.status <> 'live' then
      reasons := reasons || 'app_not_live'::text;
    end if;
    return jsonb_build_object('outcome', 'update', 'app_id', existing.id,
                              'review_reasons', to_jsonb(reasons));
  end if;

  -- 3. Same package, different cert -> "Modified version of X", always reviewed.
  --    Point at the original listing, not at another modified one.
  select ap.id, ap.name
  into orig
  from public.apps ap
  where ap.package_name = p_package and ap.status <> 'draft'
  order by (ap.modified_of_app_id is null) desc, ap.created_at
  limit 1;
  if found then
    return jsonb_build_object('outcome', 'modified',
      'modified_of_app_id', orig.id, 'modified_of_name', orig.name,
      'review_reasons', '["modified_version"]'::jsonb);
  end if;

  -- 4. Nothing like it yet.
  return jsonb_build_object('outcome', 'new_app', 'review_reasons', '[]'::jsonb);
end;
$$;
