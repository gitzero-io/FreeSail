// Poster-facing text for every error code the pipeline can produce
// (worker, database rules, checks). One place, so wording stays consistent.

export const MESSAGES: Record<string, string> = {
  // worker / download
  url_invalid: "That doesn't look like a valid link.",
  url_not_https: "The APK link must start with https://.",
  url_blocked: "That link points somewhere FreeSail can't download from.",
  download_failed: "We couldn't download the APK from that link. Check that it's public and points straight to the file.",
  timeout: "Downloading the APK took too long. Try again, or use a faster link.",
  too_large: "The APK is too large (the limit is 300 MB).",
  not_an_apk: "The link didn't lead to an Android app (APK) file.",
  signature_invalid: "The APK's signature doesn't check out; the file may be damaged or tampered with.",
  multiple_signers: "This APK is signed with more than one certificate, which FreeSail doesn't support yet.",
  // other systems (decision 0021)
  not_a_file: "That link leads to a web page. Use the link of the file itself.",
  unsupported_file: "FreeSail can't read this kind of file. Use an installer, an app package, or a zip with the app in it.",
  type_mismatch: "The file's name doesn't match what's in it. Check that the link leads to the right file.",
  several_systems: "This file has apps for several systems in it. Post one file for each system.",
  is_android: "This is an Android app. Post it as an Android app instead.",
  arch_needed: "The file doesn't say which processor it's for. Choose it.",
  other_systems_closed: "Posting apps for other systems isn't open yet.",
  files_rate_limited: "You've added 20 files today, which is the limit. Try again tomorrow.",
  too_many_files: "A post can have at most 8 downloads.",
  duplicate_download: "This post already has a download like that.",
  identical_link: "This link is already on FreeSail.",
  project_exists: "This project is already on FreeSail. Add your file to it instead.",
  project_not_found: "That project isn't on FreeSail.",
  release_file_missing: "That file isn't on the project's latest release.",
  busy: "FreeSail is busy reading other apps. Try again in a minute.",
  // GitHub
  github_no_apk: "That GitHub repo has no APK attached to its latest release.",
  github_choose_asset: "That release has several APKs. Pick one.",
  github_unavailable: "GitHub didn't answer. Try again shortly, or paste the APK link directly.",
  // duplicate / fraud rules
  identical_file: "This exact file is already on FreeSail.",
  file_pending_elsewhere: "Someone just submitted this exact file and it's waiting to be confirmed.",
  duplicate_version: "This version (or a newer one) is already on FreeSail. Post a newer version as an update.",
  app_removed: "This app was removed from FreeSail and can't be posted again.",
  app_pending_elsewhere: "Another post of this app is waiting to be confirmed.",
  // codes
  code_invalid: "Codes are 5 to 7 digits.",
  code_reserved: "That code is reserved. Try another.",
  code_taken: "That code is already taken. Try another.",
  custom_code_not_allowed: "You can choose your own code after your first post is approved.",
  code_not_for_updates: "Updates keep the app's existing code.",
  // posting
  rate_limited: "You've reached today's limit of 10 posts. Try again tomorrow.",
  post_not_found: "That post wasn't found, or it has expired. Submit it again.",
  post_not_draft: "That post was already confirmed.",
  malware_flagged: "Security scanners flagged this file as harmful, so it can't be posted.",
  image_nudity: "One of the photos isn't allowed. Replace it and try again.",
  unauthorized: "Sign in to post.",
  pairing_invalid: "This link has expired or was already used on another phone. Open Post an app on your TV again.",
  pairing_rate_limited: "Too many wrong codes. Wait a few minutes, then try again.",
  // notes
  report_not_found: "That report was changed or removed. Press Add a note on your TV again.",
  note_too_long: "Notes can be at most 280 characters.",
  // reviews
  review_app_gone: "That app isn't on FreeSail any more.",
  invalid_stars: "Pick 1 to 5 stars.",
  rating_rate_limited: "Too many ratings just now. Try again later.",
  rating_new_account_limit: "A new TV can rate 10 apps on its first day. Try again tomorrow.",
  review_too_long: "Reviews can be at most 500 characters.",
  review_name_too_long: "Names can be at most 30 characters.",
  review_locked: "A moderator hid this review, so it can't be changed.",
  // Verified Developer (decision 0029)
  claim_sign_in: "Sign in with GitHub to claim an app.",
  claim_taken: "This app already has an owner on FreeSail.",
  claim_no_proof_possible: "We can't check this app by itself: it comes from a shared site.",
  claim_too_many: "That's enough new claims for today. Try again tomorrow.",
  developer_sign_in: "Sign in with GitHub to ask for the Verified Developer badge.",
  developer_not_your_app: "That isn't one of your live apps.",
  developer_no_proof_possible: "We can't check this app by itself: its file is on a shared site. Post it from your own repository or website.",
  developer_rate_limited: "That's enough checks for today. Try again tomorrow.",
  developer_code_not_found: "We couldn't find the code there yet. Check the file's name and place, then try again.",
  developer_not_repo_owner: "Your GitHub account doesn't own that repository any more.",
  developer_check_failed: "That site didn't answer. Try again in a few minutes.",
  name_missing: "This APK has no name in it. Type the app name.",
  internal: "Something went wrong on our side. Try again.",
};

export const message = (code: string, fallback?: string) => MESSAGES[code] ?? fallback ?? MESSAGES.internal;
