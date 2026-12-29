// Input for posting an app for Windows, macOS, Linux, iOS or the web (decision 0021).

import { type FieldError, type PostInput, validatePost } from "./validate.ts";

export const PLATFORMS = ["windows", "macos", "linux", "ios", "web"] as const;
export type Platform = typeof PLATFORMS[number];
export type Arch = "universal" | "x64" | "arm64" | "x86";

export interface DownloadInput {
  kind: "file" | "store" | "web";
  url: string;
  platform?: Platform; // links only: a file says it itself
  arch?: Arch; // used only when the file doesn't say
  version_name?: string;
}

export interface ProjectInput extends Omit<PostInput, "source"> {
  app_id?: string;
  source_url: string;
  icon_url?: string;
  separate: boolean;
  download: DownloadInput;
}

// Links to a store are listed only for stores that check what they publish or are run by the system's maker.
const STORES: Record<string, string[]> = {
  windows: ["apps.microsoft.com", "store.steampowered.com"],
  macos: ["apps.apple.com", "store.steampowered.com"],
  linux: ["flathub.org", "snapcraft.io", "store.steampowered.com"],
  ios: ["apps.apple.com", "testflight.apple.com"],
};

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (v: unknown): v is string => typeof v === "string" && UUID.test(v);
const str = (v: unknown) => (typeof v === "string" ? v.trim() : "");

/** A public https address in its normal form, or null. */
export function publicUrl(v: unknown): string | null {
  const s = str(v);
  if (!s || s.length > 2000) return null;
  let u: URL;
  try {
    u = new URL(s);
  } catch {
    return null;
  }
  if (u.protocol !== "https:" || u.username || u.password || u.port) return null;
  // A name with a real ending; never an IP address or a name inside someone's network.
  if (!/^([a-z0-9-]+\.)+[a-z][a-z0-9-]+$/i.test(u.hostname) || /\.(local|internal|localhost|lan|home|arpa|test)$/i.test(u.hostname)) return null;
  return u.href.length <= 2000 && !/[\s@]/.test(u.href.slice(8).split("/")[0]) ? u.href : null;
}

export function githubRepo(url: string): string | null {
  const m = url.match(/^https:\/\/github\.com\/([A-Za-z0-9-]+\/[A-Za-z0-9._-]+)(?:[/?#]|$)/i);
  return m ? m[1].replace(/\.git$/, "") : null;
}

/** v1.2.3 in ".../releases/download/v1.2.3/App.exe" is version 1.2.3. */
export function versionFromUrl(url: string): string | null {
  const m = url.match(/^https:\/\/github\.com\/[^/]+\/[^/]+\/releases\/download\/([^/]+)\//i);
  if (!m) return null;
  try {
    return cleanVersion(decodeURIComponent(m[1]));
  } catch {
    return null;
  }
}

// Shown on the page as it is, so no words of its own: "1.2.3", "2026.1-beta.2".
export function cleanVersion(v: string): string | null {
  const s = v.trim().replace(/^v(?=\d)/i, "");
  return /^\d[0-9A-Za-z.+_-]{0,29}$/.test(s) ? s : null;
}

export function validateDownload(raw: unknown): { download?: DownloadInput; errors: FieldError[] } {
  const d = (raw ?? {}) as Record<string, unknown>;
  const errors: FieldError[] = [];
  const err = (field: string, code: string, message: string) => errors.push({ field: `download.${field}`, code, message });

  const kind = d.kind as DownloadInput["kind"];
  if (!["file", "store", "web"].includes(kind)) {
    err("kind", "download_kind_invalid", "Choose a file, a store page or a website.");
    return { errors };
  }
  const url = publicUrl(d.url);
  if (!url) err("url", "url_not_https", "The link must be a full, public https:// address.");

  let platform: Platform | undefined;
  if (kind === "web") platform = "web";
  if (kind === "store") {
    platform = d.platform as Platform;
    const hosts = typeof platform === "string" && Object.hasOwn(STORES, platform) ? STORES[platform] : null;
    if (!hosts) err("platform", "platform_invalid", "Choose the system this store page is for.");
    else if (url && !hosts.includes(new URL(url).hostname)) {
      err("url", "store_not_supported", `For this system, use a link to ${hosts.join(" or ")}.`);
    }
  }
  const arch = str(d.arch);
  if (arch && !["universal", "x64", "arm64", "x86"].includes(arch)) err("arch", "arch_invalid", "Choose the processor from the list.");
  const typed = str(d.version_name);
  const version = typed ? cleanVersion(typed) : null;
  if (typed && !version) err("version_name", "version_invalid", "Type the version as numbers, like 1.2.3.");

  if (errors.length) return { errors };
  return {
    errors,
    download: {
      kind, url: url!, platform,
      arch: kind === "file" && arch ? arch as Arch : undefined,
      version_name: version ?? undefined,
    },
  };
}

export function validateProject(body: unknown): { input?: ProjectInput; errors: FieldError[] } {
  const b = (body ?? {}) as Record<string, unknown>;
  const { download, errors: downloadErrors } = validateDownload(b.download);
  // The details follow the same limits as an Android post's; only the source differs.
  const base = validatePost({ ...b, source: { type: "apk_url", url: "https://example.org/" } });
  const errors = [...downloadErrors, ...base.errors];
  const err = (field: string, code: string, message: string) => errors.push({ field, code, message });

  const adding = b.app_id !== undefined && b.app_id !== null && b.app_id !== "";
  if (adding && !isUuid(b.app_id)) err("app_id", "project_not_found", "That project isn't on FreeSail.");
  if (!adding && !str(b.name)) err("name", "name_length", "The app name must be 1 to 80 characters.");
  if (!adding && !str(b.description)) err("description", "description_missing", "Say in a sentence what the app does.");

  let source: string | null = null;
  if (str(b.project_url)) {
    source = publicUrl(b.project_url);
    if (!source) err("project_url", "url_not_https", "The project's page must be a full, public https:// address.");
  } else if (download) {
    source = download.url;
  }
  const icon = str(b.icon_url) ? publicUrl(b.icon_url) : undefined;
  if (icon === null) err("icon_url", "icon_url_invalid", "The icon must be an https:// link.");

  if (errors.length || !base.input || !download || !source) return { errors };
  const repo = githubRepo(source);
  const { source: _, ...details } = base.input;
  return {
    errors,
    input: {
      ...details, download, app_id: adding ? b.app_id as string : undefined,
      source_url: repo ? `https://github.com/${repo}` : source,
      icon_url: icon ?? undefined, separate: b.separate === true,
    },
  };
}
