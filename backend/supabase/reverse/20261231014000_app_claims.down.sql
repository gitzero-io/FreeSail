-- Undo 20261231014000. Apps that were claimed keep their owner; badges proved with GitLab go.
begin;
drop function public.refuse_app_claim(uuid, uuid);
drop function public.approve_app_claim(uuid, uuid);
drop function public.app_claims_waiting();
drop function public.record_app_claim(uuid, uuid, boolean, jsonb);
drop function private.alert_app_claim(uuid, uuid);
drop function public.start_app_claim(uuid, uuid);
drop function public.app_claim(uuid);
drop function private.claim_route(uuid, uuid);
drop table private.app_claims;
create or replace function private.developer_route(p_app_id uuid)
returns table (user_id uuid, cert_sha256 text, method text, origin text)
language sql
stable
security definer
set search_path = ''
as $$
  with a as (
    select a.owner_id, v.cert_sha256::text as cert, v.apk_url, private.github_login(a.owner_id) as login,
           (regexp_match(v.apk_url, '^https://github\.com/([A-Za-z0-9-]+/[A-Za-z0-9._-]+)/', 'i'))[1] as repo,
           lower((regexp_match(v.apk_url, '^https://([A-Za-z0-9.-]+\.[A-Za-z][A-Za-z0-9-]+)/'))[1]) as host
    from public.apps a join public.versions v on v.id = a.latest_version_id and v.status = 'live'
    where a.id = p_app_id and a.status = 'live' and a.modified_of_app_id is null
  )
  select a.owner_id, a.cert,
         case when a.repo is null then 'website' when private.posted_by_repo_owner(p_app_id) then 'github_owner' else 'repo_file' end,
         coalesce(a.repo, a.host)
  from a
  where a.login is not null and coalesce(a.repo, a.host) is not null
    and (a.repo is not null or a.host !~ ('(^|\.)(github\.com|githubusercontent\.com|gitlab\.com|codeberg\.org|bitbucket\.org|sourceforge\.net|'
      || 'supabase\.co|googleapis\.com|google\.com|dropbox\.com|dropboxusercontent\.com|mediafire\.com|mega\.nz|archive\.org|f-droid\.org|'
      || 'apkmirror\.com|apkpure\.com|uptodown\.com|amazonaws\.com|jsdelivr\.net)$'));
$$;
drop function private.proof_place(text);
delete from private.developer_claims where method = 'gitlab_file';
alter table private.developer_claims drop constraint developer_claims_method_check,
  add constraint developer_claims_method_check check (method in ('github_owner', 'repo_file', 'website'));
commit;
