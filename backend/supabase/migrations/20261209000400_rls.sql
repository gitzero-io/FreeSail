-- FreeSail M1 / migration 04: row-level security and privileges.
-- Spec: docs/SPEC.md §6 "Access rules (RLS)", §4.6 (18+).
--
-- Two layers, both needed:
--   1. GRANTs decide which tables and COLUMNS a role may touch at all.
--      RLS can only filter rows, not columns, so "clients can't write
--      like_count / status / codes" is enforced here.
--   2. RLS policies decide which ROWS a role sees or writes.
--
-- Roles (Supabase): anon = no sign-in, authenticated = signed in,
-- service_role = backend/Edge Functions (bypasses RLS; untouched here).
-- Moderators are authenticated users with users.role in (moderator, admin):
-- they can READ everything through RLS. Their writes (approve, remove, edit
-- word lists) go through backend functions, because column grants apply to
-- the whole authenticated role and must stay tight for ordinary users.
--
-- Phase 1: 18+ apps are visible only to moderators (and their owner).
--
-- Policies use (select auth.uid()) rather than auth.uid(): Postgres then
-- evaluates it once per query instead of once per row.

-- ---------------------------------------------------------------------------
-- Start from nothing
-- ---------------------------------------------------------------------------

revoke all on all tables in schema public from anon, authenticated;

-- Supabase's defaults would grant everything on FUTURE tables and functions
-- too. Make every later grant explicit instead.
alter default privileges for role postgres in schema public
  revoke all on tables from anon, authenticated;
alter default privileges for role postgres in schema public
  revoke execute on functions from anon, authenticated;
-- "Every role may execute new functions" is a GLOBAL Postgres default; it can
-- only be removed globally (a per-schema revoke silently does nothing).
alter default privileges for role postgres
  revoke execute on functions from public;

-- Nothing in `private` is callable by clients.
revoke execute on all functions in schema private from public, anon, authenticated;
alter default privileges for role postgres in schema private
  revoke execute on functions from public;

-- Internal helpers in public that clients have no reason to call.
revoke execute on function public.handle_new_auth_user()     from public, anon, authenticated;
revoke execute on function public.short_codes_immutable()    from public, anon, authenticated;
revoke execute on function public.touch_updated_at()         from public, anon, authenticated;
revoke execute on function public.is_pattern_code(text)      from public;
revoke execute on function public.is_reserved_code(text)     from public;
grant  execute on function public.is_pattern_code(text)      to anon, authenticated;
grant  execute on function public.is_reserved_code(text)     to anon, authenticated;

-- ---------------------------------------------------------------------------
-- Moderator check
-- ---------------------------------------------------------------------------
-- SECURITY DEFINER so it can read users.role without going through the users
-- policies (which would otherwise call it again: infinite recursion).
create function public.is_moderator()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.users u
    where u.id = (select auth.uid()) and u.role in ('moderator', 'admin')
  );
$$;
revoke execute on function public.is_moderator() from public;
grant execute on function public.is_moderator() to anon, authenticated;

-- "Publicly visible app": the one rule every read and write path shares.
create function public.is_public_app(p_app_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.apps a
    where a.id = p_app_id and a.status = 'live' and not a.is_adult
  );
$$;
revoke execute on function public.is_public_app(uuid) from public;
grant execute on function public.is_public_app(uuid) to anon, authenticated;

-- ---------------------------------------------------------------------------
-- Grants
-- ---------------------------------------------------------------------------

-- Catalog: readable by everyone (rows filtered by RLS below).
grant select on public.apps, public.versions, public.stacks, public.stack_apps
  to anon, authenticated;

-- Everything else: signed-in only, rows filtered by RLS (own rows, or all
-- rows for moderators).
grant select on public.users, public.likes, public.reports, public.posts,
                public.installs, public.short_codes, public.reserved_codes,
                public.filter_terms
  to authenticated;

-- Writes clients may make directly. Note the column lists: created_at is set
-- by trigger, counters/status/codes are not listed anywhere.
grant update (display_name) on public.users to authenticated;

grant insert (user_id, app_id), delete on public.likes to authenticated;

grant insert (user_id, app_id, version_id, kind, reason, note, device_model, android_sdk),
      update (kind, reason, note, device_model, android_sdk),
      delete
  on public.reports to authenticated;

grant insert (user_id, device_id, app_id, version_id) on public.installs to anon, authenticated;

-- posts, apps, versions, stacks, short codes: no client writes at all. Posting
-- and editing drafts go through the M2 endpoint, which runs the content
-- filter first; a direct table write would skip it.

-- ---------------------------------------------------------------------------
-- Policies
-- ---------------------------------------------------------------------------

-- users ---------------------------------------------------------------------
create policy users_read_own on public.users
  for select to authenticated
  using (id = (select auth.uid()) or (select public.is_moderator()));

create policy users_update_own on public.users
  for update to authenticated
  using (id = (select auth.uid()))
  with check (id = (select auth.uid()));

-- apps ----------------------------------------------------------------------
create policy apps_read on public.apps
  for select to anon, authenticated
  using (
    (status = 'live' and not is_adult)
    or owner_id = (select auth.uid())
    or (select public.is_moderator())
  );

-- versions ------------------------------------------------------------------
create policy versions_read on public.versions
  for select to anon, authenticated
  using (
    (status = 'live' and public.is_public_app(app_id))
    or exists (select 1 from public.apps a
               where a.id = app_id and a.owner_id = (select auth.uid()))
    or (select public.is_moderator())
  );

-- stacks / stack_apps -------------------------------------------------------
create policy stacks_read on public.stacks
  for select to anon, authenticated
  using (
    status = 'live'
    or owner_id = (select auth.uid())
    or (select public.is_moderator())
  );

-- A stack entry is visible when you can see both the stack and the app
-- (these subqueries are themselves filtered by the policies above), so an
-- 18+ or removed app never shows up inside a public stack.
create policy stack_apps_read on public.stack_apps
  for select to anon, authenticated
  using (
    exists (select 1 from public.stacks s where s.id = stack_id)
    and exists (select 1 from public.apps a where a.id = app_id)
  );

-- likes ---------------------------------------------------------------------
create policy likes_read_own on public.likes
  for select to authenticated
  using (user_id = (select auth.uid()) or (select public.is_moderator()));

create policy likes_insert_own on public.likes
  for insert to authenticated
  with check (user_id = (select auth.uid()) and public.is_public_app(app_id));

create policy likes_delete_own on public.likes
  for delete to authenticated
  using (user_id = (select auth.uid()));

-- reports -------------------------------------------------------------------
-- Other people's reports are shown on the app page through a function in
-- migration 05 that leaves out user_id; the table itself stays private.
create policy reports_read_own on public.reports
  for select to authenticated
  using (user_id = (select auth.uid()) or (select public.is_moderator()));

create policy reports_insert_own on public.reports
  for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and public.is_public_app(app_id)
    and (version_id is null or exists (
      select 1 from public.versions v where v.id = version_id and v.status = 'live'))
  );

create policy reports_update_own on public.reports
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));

create policy reports_delete_own on public.reports
  for delete to authenticated
  using (user_id = (select auth.uid()));

-- posts ---------------------------------------------------------------------
create policy posts_read_own on public.posts
  for select to authenticated
  using (user_id = (select auth.uid()) or (select public.is_moderator()));

-- installs ------------------------------------------------------------------
-- Anyone may record an install of a public app; only moderators read them.
create policy installs_insert on public.installs
  for insert to anon, authenticated
  with check (
    (user_id is null or user_id = (select auth.uid()))
    and public.is_public_app(app_id)
  );

create policy installs_read_moderator on public.installs
  for select to authenticated
  using ((select public.is_moderator()));

-- support tables: moderators only ------------------------------------------
create policy short_codes_read_moderator on public.short_codes
  for select to authenticated using ((select public.is_moderator()));

create policy reserved_codes_read_moderator on public.reserved_codes
  for select to authenticated using ((select public.is_moderator()));

create policy filter_terms_read_moderator on public.filter_terms
  for select to authenticated using ((select public.is_moderator()));
