// Has somebody proved that they control where an app comes from? (decisions 0029 and 0041)

import { publicUrl } from "./project.ts";

export interface Claim {
  method: "github_owner" | "repo_file" | "gitlab_file" | "website";
  origin: string; // owner/repo, group/project on GitLab, or the website's name; from the listed file, never typed in
  token: string;
  github_id: string | null; // the poster's GitHub account number: names can change hands
}
export interface ProofResult {
  proved: boolean;
  facts: Record<string, unknown>; // for the person who decides
  reason?: "developer_code_not_found" | "developer_check_failed" | "developer_not_repo_owner";
}

const REPO = /^[A-Za-z0-9-]+\/(?!\.{1,2}$)[A-Za-z0-9._-]+$/;
const GITLAB = /^[A-Za-z0-9_][A-Za-z0-9_.-]*(\/[A-Za-z0-9_][A-Za-z0-9_.-]*){1,5}$/;
const gitlabProject = (origin: string) => `https://gitlab.com/api/v4/projects/${encodeURIComponent(origin)}`;
const MAX_BYTES = 4096;

/** Where the file with the code belongs. */
export function proofUrl(c: Pick<Claim, "method" | "origin">): string | null {
  if (c.method === "website") return publicUrl(`https://${c.origin}/.well-known/freesail.txt`);
  // HEAD: the project's own main branch, whatever it is called.
  if (c.method === "gitlab_file") return GITLAB.test(c.origin) ? `${gitlabProject(c.origin)}/repository/files/freesail.txt/raw?ref=HEAD` : null;
  return REPO.test(c.origin) ? `https://api.github.com/repos/${c.origin}/contents/freesail.txt` : null;
}

/** The code on a line of its own; a page that merely mentions it doesn't count. */
export const hasToken = (text: string, token: string) =>
  /^freesail-[0-9a-f]{32}$/.test(token) && text.split(/\r?\n/).some((l) => l.trim() === token);

// The first few KB only: the address belongs to someone else.
async function head(res: Response): Promise<string> {
  const reader = res.body?.getReader();
  if (!reader) return "";
  const parts: Uint8Array[] = [];
  let size = 0;
  while (size < MAX_BYTES) {
    const { done, value } = await reader.read();
    if (done) break;
    parts.push(value);
    size += value.length;
  }
  await reader.cancel().catch(() => {});
  const all = new Uint8Array(size);
  let at = 0;
  for (const p of parts) { all.set(p, at); at += p.length; }
  return new TextDecoder().decode(all.subarray(0, MAX_BYTES));
}

export async function checkProof(c: Claim, githubToken?: string, fetchImpl: typeof fetch = fetch): Promise<ProofResult> {
  const facts: Record<string, unknown> = {};
  const github = (accept: string): Record<string, string> => ({
    accept, "user-agent": "FreeSail-ingest", ...(githubToken ? { authorization: `Bearer ${githubToken}` } : {}),
  });
  try {
    const url = proofUrl(c);
    if (!url) return { proved: false, facts, reason: "developer_check_failed" };

    if (c.method === "gitlab_file") {
      const res = await fetchImpl(gitlabProject(c.origin), {
        headers: { "user-agent": "FreeSail-ingest" }, redirect: "manual", signal: AbortSignal.timeout(10_000),
      });
      if (res.status !== 200) { await res.body?.cancel(); return { proved: false, facts, reason: "developer_check_failed" }; }
      const r = await res.json();
      Object.assign(facts, { fork: r.forked_from_project != null, fork_of: r.forked_from_project?.path_with_namespace ?? null,
        repo_created: r.created_at ?? null, stars: r.star_count ?? null });
    } else if (c.method !== "website") {
      const res = await fetchImpl(`https://api.github.com/repos/${c.origin}`, {
        headers: github("application/vnd.github+json"), signal: AbortSignal.timeout(10_000),
      });
      if (!res.ok) { await res.body?.cancel(); return { proved: false, facts, reason: "developer_check_failed" }; }
      const r = await res.json();
      Object.assign(facts, { fork: r.fork === true, fork_of: r.parent?.full_name ?? null, repo_created: r.created_at ?? null, stars: r.stargazers_count ?? null });
      if (c.method === "github_owner") {
        const owns = r.owner?.id != null && c.github_id != null && String(r.owner.id) === c.github_id;
        return owns ? { proved: true, facts } : { proved: false, facts, reason: "developer_not_repo_owner" };
      }
    }

    // A redirect could lead to a page someone else controls, so it isn't followed.
    const res = await fetchImpl(url, {
      // Our GitHub token goes to GitHub only.
      headers: c.method === "website" || c.method === "gitlab_file" ? { "user-agent": "FreeSail-ingest" } : github("application/vnd.github.raw+json"),
      redirect: "manual", signal: AbortSignal.timeout(10_000),
    });
    if (res.status !== 200) { await res.body?.cancel(); return { proved: false, facts, reason: "developer_code_not_found" }; }
    return hasToken(await head(res), c.token) ? { proved: true, facts } : { proved: false, facts, reason: "developer_code_not_found" };
  } catch {
    return { proved: false, facts, reason: "developer_check_failed" };
  }
}
