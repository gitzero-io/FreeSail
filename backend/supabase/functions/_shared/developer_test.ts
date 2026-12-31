import { assertEquals } from "jsr:@std/assert@1";
import { checkProof, type Claim, hasToken, proofUrl } from "./developer.ts";

const token = "freesail-" + "ab".repeat(16);
const claim = (o: Partial<Claim> = {}): Claim => ({ method: "website", origin: "example.org", token, github_id: "7", ...o });
const seen: { url: string; redirect?: string; auth: string | null }[] = [];
const net = (answers: Record<string, () => Response>) => ((url: string, init?: RequestInit) => {
  seen.push({ url, redirect: init?.redirect, auth: new Headers(init?.headers).get("authorization") });
  const a = answers[url];
  return a ? Promise.resolve(a()) : Promise.reject(new Error("no answer"));
}) as typeof fetch;
const repo = (o = {}) => () => Response.json({ fork: false, owner: { id: 7 }, created_at: "2025-01-01T00:00:00Z", stargazers_count: 3, ...o });
const API = "https://api.github.com/repos/org/app", SITE = "https://example.org/.well-known/freesail.txt";

Deno.test("where the code goes", () => {
  assertEquals(proofUrl(claim()), SITE);
  assertEquals(proofUrl(claim({ method: "repo_file", origin: "org/app" })), `${API}/contents/freesail.txt`);
  for (const origin of ["localhost", "127.0.0.1", "db.internal", "a.org@evil.org", "x.org:8080"]) assertEquals(proofUrl(claim({ origin })), null);
  for (const origin of ["org", "org/app/x", "../users", "org/.."]) assertEquals(proofUrl(claim({ method: "repo_file", origin })), null);
});

Deno.test("the code must be a line of its own", () => {
  assertEquals([hasToken(token, token), hasToken(`hi\r\n  ${token} \r\n`, token), hasToken(`x ${token}`, token), hasToken("", token), hasToken("", "")],
    [true, true, false, false, false]);
});

Deno.test("a website: found, missing, redirected, silent, too long", async () => {
  const at = async (r: () => Response) => { const p = await checkProof(claim(), "secret", net({ [SITE]: r })); return p.reason ?? p.proved; };
  assertEquals(await at(() => new Response(token + "\n")), true);
  assertEquals(await at(() => new Response("nope", { status: 404 })), "developer_code_not_found");
  assertEquals(await at(() => new Response(token, { status: 302, headers: { location: "https://evil.org" } })), "developer_code_not_found");
  assertEquals(await at(() => new Response("x".repeat(9000) + "\n" + token)), "developer_code_not_found");
  assertEquals((await checkProof(claim(), "secret", net({}))).reason, "developer_check_failed");
  assertEquals(seen.every((s) => s.redirect === "manual" && s.auth === null), true, "no redirects, and our GitHub token stays home");
});

Deno.test("a repository's owner, by account number", async () => {
  const own = claim({ method: "github_owner", origin: "org/app" });
  assertEquals(await checkProof(own, undefined, net({ [API]: repo() })),
    { proved: true, facts: { fork: false, fork_of: null, repo_created: "2025-01-01T00:00:00Z", stars: 3 } });
  assertEquals((await checkProof(own, undefined, net({ [API]: repo({ owner: { id: 8 } }) }))).reason, "developer_not_repo_owner");
  assertEquals((await checkProof({ ...own, github_id: null }, undefined, net({ [API]: repo() }))).proved, false);
  const f = await checkProof(own, undefined, net({ [API]: repo({ fork: true, parent: { full_name: "real/app" } }) }));
  assertEquals([f.facts.fork, f.facts.fork_of], [true, "real/app"], "a fork is noted; a person decides");
});

Deno.test("an organization's repository: the code in it", async () => {
  const c = claim({ method: "repo_file", origin: "org/app", github_id: "99" });
  const at = (r: () => Response) => checkProof(c, undefined, net({ [API]: repo(), [`${API}/contents/freesail.txt`]: r }));
  assertEquals((await at(() => new Response(token))).proved, true);
  assertEquals((await at(() => new Response("", { status: 404 }))).reason, "developer_code_not_found");
});

Deno.test("a GitLab project: the code on its main branch, and never our GitHub token", async () => {
  const c = claim({ method: "gitlab_file", origin: "group/sub/app" }), at = "https://gitlab.com/api/v4/projects/group%2Fsub%2Fapp";
  const file = `${at}/repository/files/freesail.txt/raw?ref=HEAD`;
  assertEquals(proofUrl(c), file);
  for (const origin of ["app", "../app", "a/..", "a/b?x=1", "a/b/../c", "a//b"]) assertEquals(proofUrl({ ...c, origin }), null);
  const project = (o = {}) => () => Response.json({ created_at: "2026-01-01T00:00:00Z", star_count: 2, ...o });
  seen.length = 0;
  assertEquals(await checkProof(c, "secret", net({ [at]: project(), [file]: () => new Response(token + "\n") })),
    { proved: true, facts: { fork: false, fork_of: null, repo_created: "2026-01-01T00:00:00Z", stars: 2 } });
  assertEquals(seen.map((s) => [s.url, s.redirect, s.auth]), [[at, "manual", null], [file, "manual", null]]);
  const f = await checkProof(c, undefined, net({ [at]: project({ forked_from_project: { path_with_namespace: "real/app" } }), [file]: () => new Response("", { status: 404 }) }));
  assertEquals([f.reason, f.facts.fork, f.facts.fork_of], ["developer_code_not_found", true, "real/app"]);
  assertEquals((await checkProof(c, undefined, net({ [at]: () => new Response("", { status: 404 }) }))).reason, "developer_check_failed");
});
