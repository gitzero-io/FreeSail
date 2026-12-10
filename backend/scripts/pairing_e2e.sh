#!/usr/bin/env bash
# End-to-end test of posting from a phone through a TV pairing (M4), against
# the local stack. Needs: supabase start, the worker container, and
#   supabase functions serve --env-file supabase/functions/.env.local
# Usage: ./scripts/pairing_e2e.sh
set -euo pipefail
cd "$(dirname "$0")/.."

eval "$(supabase status -o env 2>/dev/null | grep -E '^(API_URL|ANON_KEY)=')"
API=${API_URL:-http://127.0.0.1:54321}
FN="$API/functions/v1/ingest"
pass=0; fail=0
check() { if [ "$2" = "${3:-true}" ]; then echo "  ok   $1"; pass=$((pass+1)); else echo "  FAIL $1 (got: $2)"; fail=$((fail+1)); fi; }
jqp() { python3 -c "import sys,json; d=json.load(sys.stdin); print($1)"; }

# Phone calls: the anon key as JWT plus a pairing header.
phone() { # path header-name header-value json-body
  curl -s -w '\n%{http_code}' -X POST "$FN$1" -H "Authorization: Bearer $ANON_KEY" -H "apikey: $ANON_KEY" \
    -H "content-type: application/json" -H "$2: $3" -d "${4:-{\}}"
}
body() { sed '$d'; }
status() { tail -n1; }

# Remove the test app before and after (local database only), so this and
# ingest_e2e.sh, which posts the same APK, can run in any order.
cleanup() {
  docker exec supabase_db_backend psql -U postgres -qtAc "
    delete from public.posts where app_id in (select id from public.apps where package_name = 'dev.jdtech.jellyfin');
    delete from public.apps where package_name = 'dev.jdtech.jellyfin';
    delete from private.pairing_failures;  -- each run makes 3 deliberate wrong guesses" >/dev/null
}
cleanup; trap cleanup EXIT

echo "1. TV starts a pairing"
TV=$(curl -s -X POST "$API/auth/v1/signup" -H "apikey: $ANON_KEY" -H "content-type: application/json" -d '{}' | jqp 'd["access_token"]')
P=$(curl -s -X POST "$API/rest/v1/rpc/start_post_pairing" -H "apikey: $ANON_KEY" -H "Authorization: Bearer $TV" -H "content-type: application/json" -d '{}')
QR=$(echo "$P" | jqp 'd[0]["token"]'); CODE=$(echo "$P" | jqp 'd[0]["code"]')
check "token and code issued" "$(echo "$QR$CODE" | grep -cE '^[0-9a-f]{64}[0-9]{6}$')" 1

echo "2. Phone pairs by typing the code"
r=$(phone /pair x-freesail-pair-code 000000); check "wrong code rejected" "$(echo "$r" | status)" 401
r=$(phone /pair x-freesail-pair-code "$CODE"); check "right code accepted" "$(echo "$r" | status)" 200
TOK=$(echo "$r" | body | jqp 'd["token"]')
r=$(phone /pair x-freesail-pair-code "$CODE"); check "code works only once" "$(echo "$r" | status)" 401
r=$(phone /pair x-freesail-pair-token "$QR"); check "QR token retired once paired by code" "$(echo "$r" | status)" 401
r=$(phone /pair x-freesail-pair-token "$TOK"); check "phone's own token works" "$(echo "$r" | status)" 200

echo "3. Phone posts with no name (APK label fills it in), edits, posts again"
POST='{"source":{"type":"github","repo":"jarnedemeulemeester/findroid","asset":"findroid-v1.2.1-libre-arm64-v8a.apk"},"name":"","description":"Third-party Jellyfin client.","tags":["media"]}'
r=$(phone "" x-freesail-pair-token "$TOK" "$POST")
check "draft created" "$(echo "$r" | status)" 200
D=$(echo "$r" | body | jqp 'd["draft"]["post_id"]')
check "name taken from the APK" "$(echo "$r" | body | jqp 'd["draft"]["listing"]["name"]')" "Findroid"
r=$(phone /discard x-freesail-pair-token "$TOK" "{\"post_id\":\"$D\"}"); check "Edit discards the draft" "$(echo "$r" | status)" 200
r=$(phone "" x-freesail-pair-token "$TOK" "${POST/\"name\":\"\"/\"name\":\"Findroid TV\"}")
check "same APK can be posted again after discard" "$(echo "$r" | status)" 200
D=$(echo "$r" | body | jqp 'd["draft"]["post_id"]')

echo "4. Publish; the TV sees the result"
r=$(phone /confirm x-freesail-pair-token "$TOK" "{\"post_id\":\"$D\"}")
check "published" "$(echo "$r" | status)" 200
check "first post goes to review" "$(echo "$r" | body | jqp 'd["status"]')" review
S=$(curl -s -X POST "$API/rest/v1/rpc/post_pairing_status" -H "apikey: $ANON_KEY" -H "Authorization: Bearer $TV" -H "content-type: application/json" -d '{}')
check "TV: phone connected" "$(echo "$S" | jqp 'str(d[0]["claimed"]).lower()')"
check "TV: sees the post in review" "$(echo "$S" | jqp 'd[0]["post_status"]')" review
check "TV: sees the app name" "$(echo "$S" | jqp 'd[0]["app_name"]')" "Findroid TV"

echo "5. Browser (CORS)"
# Locally the API gateway answers preflights itself and may send "*"; either
# way the phone page must be allowed, with exactly one allow-origin header.
# (Safety doesn't rest on CORS: every call needs a valid pairing.)
h=$(curl -s -o /dev/null -D - -X OPTIONS "$FN" -H "Origin: https://gitzero-io.github.io" -H "Access-Control-Request-Method: POST" | tr -d '\r')
check "preflight allows the phone page" "$(echo "$h" | grep -ciE '^access-control-allow-origin: (\*|https://gitzero-io.github.io)$')" 1
h=$(curl -s -o /dev/null -D - -X POST "$FN/pair" -H "Origin: https://gitzero-io.github.io" -H "Authorization: Bearer $ANON_KEY" -H "x-freesail-pair-code: 000000" | tr -d '\r')
check "responses carry one allow-origin header" "$(echo "$h" | grep -ci '^access-control-allow-origin')" 1

echo; echo "$pass passed, $fail failed"; [ "$fail" -eq 0 ]
