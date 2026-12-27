-- Reverses 20261227002000_verified_badges.sql. The TV and the website then show no badges.
-- app_reviews: run its drop, create, revoke and grant from 20261224005000 again.
drop function if exists public.app_badge(uuid), public.developer_candidates(), public.verify_developer(uuid), public.unverify_developer(uuid);
drop function if exists private.posted_by_repo_owner(uuid), private.github_owner(text);
drop table if exists private.verified_developers;
-- After app_reviews is back: drop function if exists private.github_login(uuid);
