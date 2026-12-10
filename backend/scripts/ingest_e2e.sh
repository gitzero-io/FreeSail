#!/usr/bin/env bash
# End-to-end check of the posting pipeline against the LOCAL stack:
# Edge Function -> worker container -> database rules -> draft -> confirm.
# Needs: supabase start, the worker container, and
#   supabase functions serve --env-file supabase/functions/.env.local
# Creates a throwaway test user each run. Run from backend/.
set -euo pipefail

API=http://127.0.0.1:54321
eval "$(supabase status -o env 2>/dev/null | grep -E '^(ANON_KEY|SERVICE_ROLE_KEY)=')"
FN="$API/functions/v1/ingest"
pass=0; fail=0
check() { # name, condition-result
  if [ "$2" = "true" ]; then echo "  ok   $1"; pass=$((pass+1)); else echo "  FAIL $1"; fail=$((fail+1)); fi
}
jqp() { python3 -c "import json,sys; d=json.load(sys.stdin); print($1)"; }

email="e2e-$(date +%s)@example.test"
curl -sf -X POST "$API/auth/v1/admin/users" -H "apikey: $SERVICE_ROLE_KEY" -H "Authorization: Bearer $SERVICE_ROLE_KEY" \
  -H 'content-type: application/json' -d "{\"email\":\"$email\",\"password\":\"e2e-password-123\",\"email_confirm\":true}" >/dev/null
TOKEN=$(curl -sf -X POST "$API/auth/v1/token?grant_type=password" -H "apikey: $ANON_KEY" -H 'content-type: application/json' \
  -d "{\"email\":\"$email\",\"password\":\"e2e-password-123\"}" | jqp 'd["access_token"]')

post() { curl -s -X POST "$FN$1" -H "Authorization: Bearer $TOKEN" -H 'content-type: application/json' -d "$2"; }

echo "1. Not signed in"
r=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$FN" -H 'content-type: application/json' -d '{}')
check "refused without sign-in ($r)" "$([ "$r" = 401 ] && echo true)"

echo "2. Bad input"
r=$(post "" '{"source":{"type":"apk_url","url":"http://x/a.apk"},"name":"'"$(printf 'n%.0s' $(seq 81))"'","tags":["a","b","c","d"]}')
check "all field errors reported" "$(echo "$r" | jqp 'str(len(d["errors"])>=3).lower()')"

echo "3. Identical file (Moonlight 12.2 is seeded)"
r=$(post "" '{"source":{"type":"apk_url","url":"https://github.com/moonlight-stream/moonlight-android/releases/download/v12.2/app-nonRoot-release.apk"},"name":"Moonlight","description":"x","tags":[]}')
echo "     $(echo "$r" | jqp 'd["errors"][0]["message"]')"
check "rejected as identical_file with its code" "$(echo "$r" | jqp 'str(d["errors"][0]["code"]=="identical_file" and "code" in d["errors"][0]["message"]).lower()')"

echo "4. GitHub repo with several APKs"
r=$(post "" '{"source":{"type":"github","repo":"moonlight-stream/moonlight-android"},"name":"Moonlight","description":"x","tags":[]}')
check "asks which APK, with options" "$(echo "$r" | jqp 'str(d["errors"][0]["code"]=="github_choose_asset" and len(d["details"]["options"])==2).lower()')"

echo "5. New app from GitHub: Findroid"
r=$(post "" '{"source":{"type":"github","repo":"jarnedemeulemeester/findroid","asset":"findroid-v1.2.1-libre-arm64-v8a.apk"},"name":"Findroid","description":"Third-party Jellyfin client.","tags":["media"]}')
echo "     $(echo "$r" | jqp 'd.get("errors") or {k: d["draft"].get(k) for k in ["kind","review_reasons"]} | {"pkg": d["draft"]["apk"]["package_name"], "icon": bool(d["draft"]["listing"]["icon_url"])}' 2>/dev/null || echo "$r")"
POST_ID=$(echo "$r" | jqp 'd["draft"]["post_id"]' 2>/dev/null || true)
check "draft created" "$([ -n "$POST_ID" ] && echo true)"

echo "6. Same APK, blocked wording"
r=$(post "" '{"source":{"type":"github","repo":"jarnedemeulemeester/findroid","asset":"findroid-v1.2.1-libre-arm64-v8a.apk"},"name":"FR33 M0V!ES","description":"10,000+ live channels","tags":[]}')
echo "     $(echo "$r" | jqp '[e["code"] for e in d["errors"]]')"
check "blocked by the content filter" "$(echo "$r" | jqp 'str(any(e["code"].startswith("blocked_") for e in d["errors"])).lower()')"

echo "7. Confirm the draft"
r=$(post "/confirm" "{\"post_id\":\"$POST_ID\"}")
echo "     $(echo "$r" | jqp '{k: d.get(k) for k in ["status","short_code","review_reasons"]}' 2>/dev/null || echo "$r")"
check "first post goes to review with a code" "$(echo "$r" | jqp 'str(d.get("status")=="review" and len(d.get("short_code") or "")>=5).lower()')"
r=$(post "/confirm" "{\"post_id\":\"$POST_ID\"}")
check "cannot confirm twice" "$(echo "$r" | jqp 'str(d["errors"][0]["code"]=="post_not_draft").lower()')"

echo; echo "passed $pass, failed $fail"
[ "$fail" = 0 ]
