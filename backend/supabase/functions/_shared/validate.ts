// Input validation for a new post (SPEC §4.1). Returns all problems at once
// so the poster can fix everything in one go.

export type SourceType = "apk_url" | "github" | "upload";

export interface PostInput {
  source: { type: SourceType; url?: string; repo?: string; asset?: string; path?: string };
  name: string;
  description: string;
  tags: string[];
  developer_name?: string;
  cover_url?: string;
  preview_urls: string[];
  requested_code?: string;
}

export interface FieldError {
  code: string;
  field: string;
  message: string;
}

const isHttpsUrl = (s: unknown): s is string => {
  if (typeof s !== "string" || s.length > 2048) return false;
  try {
    return new URL(s).protocol === "https:";
  } catch {
    return false;
  }
};

const str = (v: unknown) => (typeof v === "string" ? v.trim() : "");

export function validatePost(body: unknown): { input?: PostInput; errors: FieldError[] } {
  const b = (body ?? {}) as Record<string, unknown>;
  const errors: FieldError[] = [];
  const err = (field: string, code: string, message: string) => errors.push({ field, code, message });

  const src = (b.source ?? {}) as Record<string, unknown>;
  const type = src.type as SourceType;
  if (!["apk_url", "github", "upload"].includes(type)) {
    err("source", "source_invalid", "Choose an APK link, a GitHub repo or an uploaded file.");
  } else if (type === "apk_url" && !isHttpsUrl(src.url)) {
    err("source.url", "url_not_https", "The APK link must be a full https:// address.");
  } else if (type === "github" && !/^[\w.-]+\/[\w.-]+$|^https:\/\/github\.com\/[\w.-]+\/[\w.-]+/.test(str(src.repo))) {
    err("source.repo", "github_repo_invalid", "Enter the GitHub repo as owner/name or its github.com link.");
  } else if (type === "upload" && !/^[\w-]+\/[\w.-]+\.apk$/.test(str(src.path))) {
    err("source.path", "upload_invalid", "The uploaded file wasn't found.");
  }

  // Empty is allowed: the Edge Function then uses the APK's own label.
  const name = str(b.name);
  if (name.length > 80) err("name", "name_length", "The app name must be 1 to 80 characters.");

  const description = str(b.description);
  if (description.length > 300) err("description", "description_length", "The description can be at most 300 characters.");

  const tags = Array.isArray(b.tags) ? b.tags.map(str).filter(Boolean) : [];
  if (tags.length > 3) err("tags", "too_many_tags", "Pick at most 3 tags.");
  if (tags.some((t) => t.length > 30)) err("tags", "tag_length", "Tags can be at most 30 characters.");

  const developer = str(b.developer_name);
  if (developer.length > 80) err("developer_name", "developer_length", "The developer name can be at most 80 characters.");

  const cover = str(b.cover_url);
  if (cover && !isHttpsUrl(cover)) err("cover_url", "cover_url_invalid", "The cover photo must be an https:// link.");

  const previews = Array.isArray(b.preview_urls) ? b.preview_urls.map(str).filter(Boolean) : [];
  if (previews.length > 6) err("preview_urls", "too_many_previews", "Add at most 6 preview photos.");
  if (previews.some((u) => !isHttpsUrl(u))) err("preview_urls", "preview_url_invalid", "Preview photos must be https:// links.");

  const code = str(b.requested_code);
  if (code && !/^\d{5,7}$/.test(code)) err("requested_code", "code_invalid", "Codes are 5 to 7 digits.");

  if (errors.length) return { errors };
  return {
    errors,
    input: {
      source: { type, url: str(src.url), repo: str(src.repo), asset: str(src.asset) || undefined, path: str(src.path) },
      name,
      description,
      tags: [...new Set(tags.map((t) => t.toLowerCase()))],
      developer_name: developer || undefined,
      cover_url: cover || undefined,
      preview_urls: previews,
      requested_code: code || undefined,
    },
  };
}
