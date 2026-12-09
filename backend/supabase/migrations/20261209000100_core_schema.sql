-- FreeSail M1 / migration 01: core schema.
-- Source of truth: docs/SPEC.md §6 (data model).
--
-- RLS is switched ON for every table here, with no policies yet. Supabase
-- exposes the public schema over its REST API, so a table without RLS would be
-- readable and writable by anyone holding the anon key. "RLS on, no policies"
-- means deny-all until migration 04 adds the real policies.

-- ---------------------------------------------------------------------------
-- Types
-- ---------------------------------------------------------------------------

create type public.user_role      as enum ('user', 'moderator', 'admin');
create type public.listing_status as enum ('draft', 'review', 'live', 'rejected', 'removed');
create type public.post_kind      as enum ('new_app', 'update', 'modified');
create type public.report_kind    as enum ('working', 'broken', 'abuse');
create type public.abuse_reason   as enum ('malware', 'illegal_content', 'impersonation', 'other');
create type public.scan_status    as enum ('pending', 'clean', 'flagged', 'unknown');
create type public.source_type    as enum ('apk_url', 'github', 'upload');
create type public.code_kind      as enum ('app', 'stack');
create type public.filter_category as enum ('block', 'review', 'adult');
create type public.filter_match   as enum ('substring', 'word', 'regex');

-- Short codes: 5-7 digits, kept as text because leading zeros matter.
create domain public.short_code as text
  check (value ~ '^[0-9]{5,7}$');

-- Lowercase hex SHA-256 (64 chars), used for file hashes and cert fingerprints.
create domain public.sha256_hex as text
  check (value ~ '^[0-9a-f]{64}$');

-- ---------------------------------------------------------------------------
-- Short code registry (support tables)
-- ---------------------------------------------------------------------------

-- Every code ever handed out. Rows are never deleted (see trigger below), so a
-- removed app's code stays retired forever.
create table public.short_codes (
  code        public.short_code primary key,
  kind        public.code_kind not null,
  ref_id      uuid not null,          -- apps.id or stacks.id, depending on kind
  is_custom   boolean not null default false,
  assigned_at timestamptz not null default now(),
  retired_at  timestamptz
);
create unique index short_codes_ref_idx on public.short_codes (kind, ref_id);

-- Explicit never-assign list. Pattern rules (repeated digits, runs) live in a
-- function in migration 02; this table holds the one-off "fun" numbers.
create table public.reserved_codes (
  code public.short_code primary key,
  note text
);

create function public.short_codes_immutable()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if tg_op = 'DELETE' then
    raise exception 'short_codes rows are never deleted (code %)', old.code;
  end if;
  if new.code <> old.code or new.kind <> old.kind or new.ref_id <> old.ref_id then
    raise exception 'short code %: only retired_at may change', old.code;
  end if;
  if old.retired_at is not null and new.retired_at is distinct from old.retired_at then
    raise exception 'short code % is retired and cannot be reactivated', old.code;
  end if;
  return new;
end;
$$;

create trigger short_codes_immutable
  before update or delete on public.short_codes
  for each row execute function public.short_codes_immutable();

-- ---------------------------------------------------------------------------
-- Users (profile row per auth.users row)
-- ---------------------------------------------------------------------------

create table public.users (
  id                  uuid primary key references auth.users (id) on delete cascade,
  display_name        text not null check (char_length(display_name) between 1 and 50),
  approved_post_count integer not null default 0 check (approved_post_count >= 0),
  role                public.user_role not null default 'user',
  created_at          timestamptz not null default now()
);

-- Create the profile automatically on sign-up. SECURITY DEFINER lets the
-- trigger write to public.users even though the auth service role can't;
-- search_path = '' stops it from resolving names through a hijacked schema.
create function public.handle_new_auth_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.users (id, display_name)
  values (
    new.id,
    coalesce(
      nullif(left(trim(new.raw_user_meta_data ->> 'display_name'), 50), ''),
      'user-' || left(new.id::text, 8)
    )
  );
  return new;
end;
$$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_auth_user();

-- ---------------------------------------------------------------------------
-- Apps and versions
-- ---------------------------------------------------------------------------

create table public.apps (
  id                 uuid primary key default gen_random_uuid(),
  short_code         public.short_code unique references public.short_codes (code),
  package_name       text not null
                     check (package_name ~ '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$'),
  cert_sha256        public.sha256_hex not null,
  name               text not null check (char_length(name) between 1 and 80),
  description        text not null default '' check (char_length(description) <= 300),
  tags               text[] not null default '{}' check (cardinality(tags) <= 3),
  developer_name     text not null check (char_length(developer_name) between 1 and 80),
  owner_id           uuid references public.users (id) on delete set null,  -- NULL = unclaimed
  cover_url          text,
  preview_urls       text[] not null default '{}' check (cardinality(preview_urls) <= 6),
  icon_url           text,
  status             public.listing_status not null default 'draft',
  is_adult           boolean not null default false,
  modified_of_app_id uuid references public.apps (id),
  latest_version_id  uuid,            -- FK added after versions exists
  like_count         integer not null default 0 check (like_count >= 0),
  working_pct        numeric(5, 2) check (working_pct between 0 and 100),  -- NULL = not enough reports
  source_type        public.source_type not null,
  source_url         text,
  created_at         timestamptz not null default now(),
  updated_at         timestamptz not null default now(),
  unique (package_name, cert_sha256),
  check (modified_of_app_id is null or modified_of_app_id <> id)
);
create index apps_package_idx on public.apps (package_name);
create index apps_status_idx  on public.apps (status) where status = 'live';
create index apps_owner_idx   on public.apps (owner_id);

create table public.versions (
  id              uuid primary key default gen_random_uuid(),
  app_id          uuid not null references public.apps (id) on delete cascade,
  version_code    bigint not null check (version_code > 0),
  version_name    text,
  min_sdk         integer check (min_sdk between 1 and 100),
  apk_url         text not null,
  file_sha256     public.sha256_hex not null unique,
  file_size       bigint check (file_size > 0),
  cert_sha256     public.sha256_hex not null,
  apk_label       text,
  permissions     text[] not null default '{}',
  scan_status     public.scan_status not null default 'pending',
  scan_checked_at timestamptz,
  status          public.listing_status not null default 'draft',
  created_at      timestamptz not null default now(),
  unique (app_id, version_code)
);

alter table public.apps
  add constraint apps_latest_version_fk
  foreign key (latest_version_id) references public.versions (id) on delete set null;

-- Keep updated_at honest.
create function public.touch_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

create trigger apps_touch_updated_at
  before update on public.apps
  for each row execute function public.touch_updated_at();

-- ---------------------------------------------------------------------------
-- Posts (audit trail of submissions + moderation outcome)
-- ---------------------------------------------------------------------------

create table public.posts (
  id                uuid primary key default gen_random_uuid(),
  user_id           uuid not null references public.users (id) on delete cascade,
  app_id            uuid references public.apps (id) on delete set null,      -- NULL if rejected before an app existed
  version_id        uuid references public.versions (id) on delete set null,
  kind              public.post_kind,                                          -- NULL if rejected before it was classified
  status            public.listing_status not null default 'draft',
  review_reasons    text[] not null default '{}',
  rejection_reasons text[] not null default '{}',
  reviewed_by       uuid references public.users (id) on delete set null,
  reviewed_at       timestamptz,
  created_at        timestamptz not null default now()
);
create index posts_user_idx on public.posts (user_id, created_at desc);
create index posts_review_queue_idx on public.posts (created_at) where status = 'review';

-- ---------------------------------------------------------------------------
-- Likes and reports
-- ---------------------------------------------------------------------------

create table public.likes (
  user_id    uuid not null references public.users (id) on delete cascade,
  app_id     uuid not null references public.apps (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, app_id)
);
-- Leaderboard windows ("likes in the last 7 days") scan by app + time.
create index likes_app_time_idx on public.likes (app_id, created_at);

create table public.reports (
  id           uuid primary key default gen_random_uuid(),
  user_id      uuid not null references public.users (id) on delete cascade,
  app_id       uuid not null references public.apps (id) on delete cascade,
  version_id   uuid references public.versions (id) on delete cascade,
  kind         public.report_kind not null,
  reason       public.abuse_reason,
  note         text check (char_length(note) <= 280),
  device_model text check (char_length(device_model) <= 100),
  android_sdk  integer check (android_sdk between 1 and 100),
  created_at   timestamptz not null default now(),
  -- working/broken reports are about a specific version; abuse needs a reason.
  check (kind = 'abuse' or version_id is not null),
  check ((kind = 'abuse') = (reason is not null))
);
-- One active working/broken report per user per version; a new one replaces it
-- (the client upserts on this index). Abuse reports are not limited here.
create unique index reports_one_status_per_version
  on public.reports (user_id, app_id, version_id)
  where kind <> 'abuse';
create index reports_app_version_time_idx on public.reports (app_id, version_id, created_at);

-- ---------------------------------------------------------------------------
-- Stacks (data model only in phase 1)
-- ---------------------------------------------------------------------------

create table public.stacks (
  id          uuid primary key default gen_random_uuid(),
  short_code  public.short_code unique references public.short_codes (code),
  owner_id    uuid references public.users (id) on delete set null,
  title       text not null check (char_length(title) between 1 and 80),
  description text not null default '' check (char_length(description) <= 300),
  status      public.listing_status not null default 'draft',
  created_at  timestamptz not null default now()
);

create table public.stack_apps (
  stack_id uuid not null references public.stacks (id) on delete cascade,
  app_id   uuid not null references public.apps (id) on delete cascade,
  position integer not null check (position >= 0),
  primary key (stack_id, app_id)
);

-- ---------------------------------------------------------------------------
-- Installs (anonymous-friendly analytics)
-- ---------------------------------------------------------------------------

create table public.installs (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid references public.users (id) on delete set null,
  device_id  uuid not null,  -- random per-install id generated by the TV app, never a hardware id
  app_id     uuid not null references public.apps (id) on delete cascade,
  version_id uuid references public.versions (id) on delete set null,
  created_at timestamptz not null default now()
);
create index installs_app_time_idx on public.installs (app_id, created_at);

-- ---------------------------------------------------------------------------
-- Content filter word list (populated in M2)
-- ---------------------------------------------------------------------------

create table public.filter_terms (
  id         bigint generated always as identity primary key,
  term       text not null check (char_length(term) between 1 and 200),
  category   public.filter_category not null,
  match_type public.filter_match not null default 'substring',
  note       text,
  created_at timestamptz not null default now(),
  unique (term, category, match_type)
);

-- ---------------------------------------------------------------------------
-- Deny-all until migration 04 adds policies.
-- ---------------------------------------------------------------------------

alter table public.short_codes    enable row level security;
alter table public.reserved_codes enable row level security;
alter table public.users          enable row level security;
alter table public.apps           enable row level security;
alter table public.versions       enable row level security;
alter table public.posts          enable row level security;
alter table public.likes          enable row level security;
alter table public.reports        enable row level security;
alter table public.stacks         enable row level security;
alter table public.stack_apps     enable row level security;
alter table public.installs       enable row level security;
alter table public.filter_terms   enable row level security;
