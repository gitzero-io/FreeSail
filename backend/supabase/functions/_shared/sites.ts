// New versions on developers' own sites (decision 0044). Each rule knows the links of one site and where that site
// says what is newest. A rule answers with the newest version and its link, or null when it can't tell.
// A link no rule knows is only checked for a changed or missing file.

export interface Found {
  version: string;
  url: string;
}
/** Reads a page as text; throws on any trouble. */
export type Get = (url: string) => Promise<string>;
interface Rule {
  link: RegExp;
  find: (m: RegExpMatchArray, get: Get) => Promise<Found | null>;
}

/** Below 0: a is older. Only the numbers count, so "v2.0" and "2.0.0" are the same. */
export function compareVersions(a: string, b: string): number {
  const nums = (v: string) => (v.match(/\d+/g) ?? []).map(Number);
  const x = nums(a), y = nums(b);
  for (let i = 0; i < Math.max(x.length, y.length); i++) {
    const d = (x[i] ?? 0) - (y[i] ?? 0);
    if (d) return d;
  }
  return 0;
}

const highest = (versions: string[]): string | null =>
  versions.reduce<string | null>((top, v) => top === null || compareVersions(v, top) > 0 ? v : top, null);
const all = (text: string, pattern: RegExp) => [...text.matchAll(pattern)].map((m) => m[1]);

/** The listed link with the version in it replaced everywhere. */
const swapped = (m: RegExpMatchArray, version: string | null | undefined): Found | null =>
  version && /^[\w.-]{1,40}$/.test(version) ? { version, url: m[0].split(m[1]).join(version) } : null;

const mozilla = (file: string, key: string) => async (m: RegExpMatchArray, get: Get) =>
  swapped(m, JSON.parse(await get(`https://product-details.mozilla.org/1.0/${file}.json`))[key]);

/** A folder with one folder per version. */
const folders = (index: string, name = /href="(?:[^"]*\/)?(\d+(?:\.\d+)+)\/"/g) => async (m: RegExpMatchArray, get: Get) =>
  swapped(m, highest(all(await get(index), name)));

/** A page that names its files, each with its version. */
const files = (index: string, name: RegExp) => async (m: RegExpMatchArray, get: Get) =>
  swapped(m, highest(all(await get(index), name)));

/** A file on a branch, listed by the commit it was last changed in. */
const branchFile = async (m: RegExpMatchArray, get: Get) => {
  const [, repo, sha, path] = m;
  const commits = JSON.parse(await get(`https://api.github.com/repos/${repo}/commits?path=${path}&per_page=1`));
  const newest = commits[0]?.sha;
  return typeof newest === "string" && /^[0-9a-f]{40}$/.test(newest) ? { version: newest, url: m[0].replace(sha, newest) } : null;
};

const RULES: Rule[] = [
  { link: /^https:\/\/(?:ftp|archive)\.mozilla\.org\/pub\/firefox\/releases\/([\d.]+)\/.*$/, find: mozilla("firefox_versions", "LATEST_FIREFOX_VERSION") },
  { link: /^https:\/\/(?:ftp|archive)\.mozilla\.org\/pub\/thunderbird\/releases\/([\d.]+)\/.*$/, find: mozilla("thunderbird_versions", "LATEST_THUNDERBIRD_VERSION") },
  { link: /^https:\/\/(?:ftp|archive)\.mozilla\.org\/pub\/fenix\/releases\/([\d.]+)\/.*$/, find: mozilla("mobile_versions", "version") },
  { link: /^https:\/\/download\.videolan\.org\/pub\/videolan\/vlc\/([\d.]+)\/.*$/, find: folders("https://download.videolan.org/pub/videolan/vlc/") },
  { link: /^https:\/\/get\.videolan\.org\/vlc-android\/([\d.]+)\/.*$/, find: folders("https://get.videolan.org/vlc-android/") },
  { link: /^https:\/\/buildbot\.libretro\.com\/stable\/([\d.]+)\/.*$/, find: folders("https://buildbot.libretro.com/stable/") },
  // Kodi's file name has the release's name too, and test versions are in the same folder.
  {
    link: /^https:\/\/mirrors\.kodi\.tv\/releases\/android\/arm\/kodi-([\d.]+-[A-Z][a-z]+)-armeabi-v7a\.apk$/,
    find: files("https://mirrors.kodi.tv/releases/android/arm/", /kodi-([\d.]+-[A-Z][a-z]+)-armeabi-v7a\.apk/g),
  },
  {
    link: /^https:\/\/dl\.dolphin-emu\.org\/releases\/(\d+[a-z]?)\/.*$/,
    find: async (m, get) => swapped(m, JSON.parse(await get("https://dolphin-emu.org/update/latest/beta/")).shortrev),
  },
  // The folder and the file can differ (2026.4.0/scummvm-2026.4.1-...), so the newest folder's own list decides.
  {
    link: /^https:\/\/downloads\.scummvm\.org\/frs\/scummvm\/([\d.]+)\/([^/?#]+)$/,
    find: async (m, get) => {
      const index = "https://downloads.scummvm.org/frs/scummvm/";
      const folder = highest(all(await get(index), /href="(?:[^"]*\/)?(\d+(?:\.\d+)+)\/"/g));
      if (!folder) return null;
      const kind = (name: string) => name.replace(/\d+(?:\.\d+)+/, "#").replace(/_debian\d+/, "_debian");
      const same = all(await get(`${index}${folder}/`), /href="(?:[^"]*\/)?([^"/]+)"/g).filter((f) => kind(f) === kind(m[2]));
      const file = highest(same);
      const version = file?.match(/\d+(?:\.\d+)+/)?.[0];
      return file && version ? { version, url: `${index}${folder}/${file}` } : null;
    },
  },
  {
    link: /^https:\/\/www\.ppsspp\.org\/files\/(\d+(?:_\d+)+)\/ppsspp\.apk$/,
    find: files("https://www.ppsspp.org/download/", /\/files\/(\d+(?:_\d+)+)\/ppsspp\.apk/g),
  },
  {
    link: /^https:\/\/auroraoss\.com\/downloads\/AuroraStore\/Release\/AuroraStore-([\d.]+)\.apk$/,
    find: files("https://gitlab.com/api/v4/projects/AuroraOSS%2FAuroraStore/releases?per_page=10", /"tag_name":"(\d+(?:\.\d+)+)"/g),
  },
  {
    link: /^https:\/\/download\.wireguard\.com\/android-client\/com\.wireguard\.android-([\d.]+)\.apk$/,
    find: files("https://download.wireguard.com/android-client/", /com\.wireguard\.android-(\d+(?:\.\d+)+)\.apk/g),
  },
  { link: /^https:\/\/rel\.grayjay\.app\/(\d+)\/.*$/, find: async (m, get) => swapped(m, (await get("https://rel.grayjay.app/version.txt")).trim()) },
  // The build number in the name changes with each version, so the page's own link is taken.
  {
    link: /^https:\/\/dl\.strem\.io\/android\/v([\d.]+)-androidTV\/com\.stremio\.one-[\d.]+-\d+-([a-z0-9_-]+)\.apk$/,
    find: async (m, get) => {
      const page = await get("https://www.stremio.com/downloads");
      const links = [...page.matchAll(/https:\/\/dl\.strem\.io\/android\/v([\d.]+)-androidTV\/com\.stremio\.one-\1-\d+-([a-z0-9_-]+)\.apk/g)].filter((l) => l[2] === m[2]);
      const version = highest(links.map((l) => l[1]));
      return version ? { version, url: links.find((l) => l[1] === version)![0] } : null;
    },
  },
  {
    link: /^https:\/\/www\.lonelycatgames\.com\/download\/(\d+(?:-\d+)+)\?wpdmdl=\d+$/,
    find: async (_m, get) => {
      const links = [...(await get("https://www.lonelycatgames.com/apps/xplore")).matchAll(/\/download\/(\d+(?:-\d+)+)\?wpdmdl=(\d+)/g)];
      const version = highest(links.map((l) => l[1]));
      const link = links.find((l) => l[1] === version);
      return link ? { version: link[1].replaceAll("-", "."), url: `https://www.lonelycatgames.com/download/${link[1]}?wpdmdl=${link[2]}` } : null;
    },
  },
  {
    link: /^https:\/\/api\.sabplayer\.com\/(pc|mac|linux)\/.*$/,
    find: async (m, get) => {
      const list = { pc: "latest.yml", mac: "latest-mac.yml", linux: "latest-linux.yml" }[m[1]]!;
      const version = (await get(`https://api.sabplayer.com/${m[1]}/${list}`)).match(/^version: (\d+(?:\.\d+)+)\s*$/m)?.[1];
      const old = m[0].match(/\d+(?:\.\d+)+/)?.[0];
      return version && old ? { version, url: m[0].split(old).join(version) } : null;
    },
  },
  {
    link: /^https:\/\/gitlab\.com\/api\/v4\/projects\/([\w.%-]+)\/packages\/generic\/([\w.-]+)\/([\d.]+)\/[^/?#]+$/,
    find: async (m, get) => {
      const list = JSON.parse(await get(`https://gitlab.com/api/v4/projects/${m[1]}/packages?package_name=${m[2]}&order_by=created_at&sort=desc&per_page=20`));
      // deno-lint-ignore no-explicit-any
      const version = highest(list.filter((p: any) => p?.name === m[2] && p.status === "default" && /^\d+(\.\d+)+$/.test(p.version)).map((p: any) => p.version));
      return version ? { version, url: m[0].split(m[3]).join(version) } : null;
    },
  },
  {
    link: /^https:\/\/gitlab\.com\/ProfoundBandit86\/smut-tv\/-\/raw\/[\w.-]+\/updates\/Smut-([\d.]+)\.apk$/,
    find: async (_m, get) => {
      const tree = await get("https://gitlab.com/api/v4/projects/ProfoundBandit86%2Fsmut-tv/repository/tree?path=updates&per_page=100");
      const version = highest(all(tree, /"Smut-(\d+(?:\.\d+)+)\.apk"/g));
      return version ? { version, url: `https://gitlab.com/ProfoundBandit86/smut-tv/-/raw/main/updates/Smut-${version}.apk` } : null;
    },
  },
  {
    link: /^https:\/\/raw\.githubusercontent\.com\/([\w.-]+\/[\w.-]+)\/([0-9a-f]{40})\/([\w./-]+)$/,
    find: branchFile,
  },
];

/** Whether a rule knows this link. */
export const knowsSite = (url: string): boolean => RULES.some((r) => r.link.test(url));

/** The newest version behind a listed link. Null: no rule for it, or its page doesn't say. */
export async function newestOnSite(url: string, get: Get): Promise<Found | null> {
  for (const r of RULES) {
    const m = url.match(r.link);
    if (m) return await r.find(m, get);
  }
  return null;
}

/** Reads at most 2 MB of a page. */
export const reader = (f: typeof fetch, signal: AbortSignal, githubToken?: string): Get => async (url) => {
  const github = new URL(url).hostname === "api.github.com";
  const res = await f(url, { headers: { "user-agent": "FreeSail-tracker", ...(github && githubToken ? { authorization: `Bearer ${githubToken}` } : {}) }, signal });
  if (!res.ok || !res.body) {
    await res.body?.cancel();
    throw new SiteError(`site_http_${res.status}`);
  }
  let text = "";
  const decoder = new TextDecoder();
  for await (const part of res.body) {
    text += decoder.decode(part, { stream: true });
    if (text.length > 2_000_000) break;
  }
  return text;
};
export class SiteError extends Error {}
