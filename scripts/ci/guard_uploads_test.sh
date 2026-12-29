#!/usr/bin/env bash
# Self-tests for scripts/ci/guard_uploads.sh.
#
# Each scenario builds a throwaway git repository in a temporary folder,
# copies in the real protected files from this checkout, commits them as the
# "base", applies one change as the "head" and runs the guard on that range.
# The real repository is never modified.
#
# Usage: scripts/ci/guard_uploads_test.sh      (exit 0 = every scenario behaved as expected)

set -euo pipefail

root=$(git rev-parse --show-toplevel)
guard="$root/scripts/ci/guard_uploads.sh"

# Every scenario passes --base/--head itself. Don't let the CI run's own event
# (e.g. "push" on main) switch the guard into its merged-pull-request lookup.
unset GITHUB_EVENT_NAME
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

MIG=backend/supabase/migrations
STORAGE_MIG=$MIG/20261209000800_storage.sql
OTHER_MIG=$MIG/20261209000100_core_schema.sql
LATER_MIG=$MIG/20261216001000_publish_scanned_iptv_toolbox.sql
INGEST=backend/supabase/functions/ingest/index.ts
VALIDATE=backend/supabase/functions/_shared/validate.ts
CONFIG=backend/supabase/config.jsonc
SNAPSHOT=backend/supabase/tests/apks_bucket_snapshot_test.sql
WORKFLOW=.github/workflows/ci.yml
KOTLIN=tv-app/app/src/main/java/app/freesail/tv/util/Text.kt
SEED=backend/supabase/seed.sql

fixture_files="$STORAGE_MIG $OTHER_MIG $LATER_MIG $INGEST $VALIDATE $CONFIG $SNAPSHOT $WORKFLOW $KOTLIN $SEED
scripts/ci/guard_uploads.sh scripts/ci/guard_uploads_test.sh scripts/ci/protected_paths.txt docs/ci.md"

# Base repository with the real files.
repo="$work/repo"
mkdir -p "$repo"
for f in $fixture_files; do
  [ -f "$root/$f" ] || { echo "self-test: fixture file missing: $f" >&2; exit 2; }
  mkdir -p "$repo/$(dirname "$f")"
  cp "$root/$f" "$repo/$f"
done
cd "$repo"
git init -q -b main
git config user.email "guard-test@example.invalid"
git config user.name "guard self-test"
git config commit.gpgsign false
git add -A
git commit -q -m base
BASE=$(git rev-parse HEAD)

pass=0 fail=0 n=0
report=""

# Edit a file in place with a Perl substitution (same on macOS and Linux).
edit() { perl -0pi -e "$2" "$1"; }

# run_case <number> <title> <expected: pass|fail> <expected rule or -> <approved: "approved" or ""> <setup...>
# The setup is a shell snippet run in the repo on a fresh branch from BASE.
run_case() {
  local num="$1" title="$2" want="$3" rule="$4" approval="$5" setup="$6" extra="${7:-}"
  local flag=""; [ -z "$approval" ] || flag="--approved"
  n=$((n + 1))
  git checkout -q -f -B "case$num" "$BASE"
  git clean -q -fdx
  ( set -e; eval "$setup" ) || { echo "self-test: setup failed for case $num" >&2; exit 2; }
  git add -A
  git commit -q --allow-empty -m "case $num"
  local head out code
  head=$(git rev-parse HEAD)
  set +e
  if [ "$extra" = "missing-paths" ]; then
    out=$(bash "$guard" --base "$BASE" --head "$head" $flag --paths "$repo/does-not-exist.txt" 2>&1)
  elif [ "$extra" = "bad-base" ]; then
    out=$(bash "$guard" --base 0123456789abcdef0123456789abcdef01234567 --head "$head" $flag 2>&1)
  elif [ "$extra" = "orphan" ]; then
    git checkout -q --orphan "orphan$num"
    git commit -q --allow-empty -m "unrelated history"
    head=$(git rev-parse HEAD)
    out=$(bash "$guard" --base "$BASE" --head "$head" $flag 2>&1)
  elif [ "$extra" = "gha" ]; then
    out=$(GITHUB_ACTIONS=true bash "$guard" --base "$BASE" --head "$head" $flag 2>&1)
  else
    out=$(GITHUB_ACTIONS= bash "$guard" --base "$BASE" --head "$head" $flag 2>&1)
  fi
  code=$?
  set -e
  local got="pass"; [ "$code" = 0 ] || got="fail"
  local ok=1
  [ "$got" = "$want" ] || ok=0
  if [ "$want" = fail ] && [ "$rule" = "ERROR" ]; then
    # Fail-closed cases: exit 2 with the fail-closed message.
    [ "$code" = 2 ] || ok=0
    printf '%s' "$out" | grep -q "failing closed" || ok=0
  elif [ "$want" = fail ] && [ "$rule" != "-" ]; then
    # Rule cases: blocked (exit 1) by that exact rule, not by an error.
    [ "$code" = 1 ] || ok=0
    printf '%s' "$out" | grep -qF "[$rule]" || ok=0
  fi
  # In GitHub Actions mode, all output must sit between a stop-commands line
  # and its matching resume line, so file names can't act as workflow commands.
  if [ "$extra" = "gha" ]; then
    local first last tok
    first=$(printf '%s\n' "$out" | head -1); last=$(printf '%s\n' "$out" | tail -1)
    tok="${first#::stop-commands::}"
    { [ "$first" != "$tok" ] && [ -n "$tok" ] && [ "$last" = "::$tok::" ]; } || ok=0
  fi
  # Every scenario except the fail-closed ones must really change something.
  if [ "$rule" != "ERROR" ] && [ -z "$(git diff --name-only "$BASE" "$head")" ]; then ok=0; out="setup changed nothing"; fi
  if [ "$ok" = 1 ]; then
    pass=$((pass + 1)); report="$report$(printf '  ok   %2s  %-66s %s' "$num" "$title" "$got${rule:+ ($rule)}")"$'\n'
  else
    fail=$((fail + 1)); report="$report$(printf '  FAIL %2s  %-66s want %s (%s), got %s (exit %s)' "$num" "$title" "$want" "$rule" "$got" "$code")"$'\n'
    report="$report$(printf '%s\n' "$out" | sed 's/^/          | /')"$'\n'
  fi
}

L="approved"   # the guard-gate passes --approved when the owner approved the head commit

run_case 1  "new migration: update storage.buckets (apks public=false)" fail H2 "" \
  "printf '%s\n' \"update storage.buckets set public = false where id = 'apks';\" > $MIG/20270101000000_x.sql"
run_case 2  "new migration: create policy on storage.objects" fail H2 "" \
  "printf '%s\n' \"create policy p on storage.objects for select to anon using (true);\" > $MIG/20270101000000_x.sql"
run_case 3  "new migration: drop policy apks_upload_own_folder" fail H2 "" \
  "printf '%s\n' 'drop policy apks_upload_own_folder on storage.objects;' > $MIG/20270101000000_x.sql"
run_case 4  "new migration: delete from storage.objects where bucket_id='apks'" fail H2 "" \
  "printf '%s\n' \"delete from storage.objects where bucket_id = 'apks';\" > $MIG/20270101000000_x.sql"
run_case 5  "new migration: \"apks\" in an unrelated statement" fail H2 "$L" \
  "printf '%s\n' \"select 'apks' as label;\" > $MIG/20270101000000_x.sql"
run_case 6  "edit the storage migration (one character), even with approval" fail H1 "$L" \
  "edit $STORAGE_MIG 's/300 \\* 1024/301 * 1024/'"
run_case 7  "delete the storage migration" fail H1 "" \
  "git rm -q $STORAGE_MIG"
run_case 8  "rename the storage migration" fail H1 "" \
  "git mv $STORAGE_MIG $MIG/20261209000801_storage.sql"
run_case 9  "rename an unrelated existing migration (with approval)" fail H7 "$L" \
  "git mv $LATER_MIG $MIG/20261216001001_renamed.sql"
run_case 10 "delete an unrelated existing migration (with approval)" fail H7 "$L" \
  "git rm -q $LATER_MIG"
run_case 11 "edit an unrelated existing migration, no approval" fail R4 "" \
  "printf '%s\n' '-- note' >> $LATER_MIG"
run_case 12 "edit an unrelated existing migration, with approval" pass - "$L" \
  "printf '%s\n' '-- note' >> $LATER_MIG"
run_case 13 "edit the upload branch in ingest (even with approval)" fail H4 "$L" \
  "edit $INGEST 's/if \\(s\\.type === \"upload\"\\) \\{/if (s.type === \"upload\" \\&\\& user) {/'"
run_case 14 "change resolveApkUrl without the word upload (with approval)" fail H4 "$L" \
  "edit $INGEST 's/if \\(!repo\\) throw new Fail\\(422, \"github_no_apk\"/if (repo === null) throw new Fail(422, \"github_no_apk\"/'"
run_case 15 "remove \"upload\" from SourceType in validate.ts (with approval)" fail H5 "$L" \
  "edit $VALIDATE 's/ \\| \"upload\";/;/'"
run_case 16 "change the upload path regex in validate.ts (with approval)" fail H5 "$L" \
  "edit $VALIDATE 's/\\\\.apk\\$\\/\\.test/\\\\.(apk|zip)\\$\\/.test/'"
run_case 17 "unrelated ingest change, no approval" fail R5 "" \
  "edit $INGEST 's/The file reader is offline\\. Try again shortly\\./The file reader is offline. Please try again shortly./'"
run_case 18 "unrelated ingest change, with approval" pass - "$L" \
  "edit $INGEST 's/The file reader is offline\\. Try again shortly\\./The file reader is offline. Please try again shortly./'"
run_case 19 "config.jsonc storage section edited (with approval)" fail H6 "$L" \
  "edit $CONFIG 's/\"file_size_limit\": \"50MiB\"/\"file_size_limit\": \"500MiB\"/'"
run_case 20 "guard script edited, no approval" fail R1 "" \
  "printf '%s\n' '# tweak' >> scripts/ci/guard_uploads.sh"
run_case 21 "guard script edited, with approval" pass - "$L" \
  "printf '%s\n' '# tweak' >> scripts/ci/guard_uploads.sh"
run_case 22 "guard script deleted, no approval" fail R1 "" \
  "git rm -q scripts/ci/guard_uploads.sh"
run_case 23 "snapshot test renamed, no approval" fail R2 "" \
  "git mv $SNAPSHOT backend/supabase/tests/zz_snapshot_test.sql"
run_case 24 "ci.yml edited, no approval" fail R3 "" \
  "printf '%s\n' '# tweak' >> $WORKFLOW"
run_case 25 "binary file added under migrations (with approval)" fail F1 "$L" \
  "printf 'a\\000b\\000c' > $MIG/20270101000000_blob.sql"
run_case 26 "base commit missing" fail ERROR "" \
  "true" bad-base
run_case 27 "unrelated history (no common base)" fail ERROR "" \
  "true" orphan
run_case 28 "protected path list missing" fail ERROR "" \
  "true" missing-paths
run_case 29 "harmless new migration + Kotlin + docs, no approval: held (R7)" fail R7 "" \
  "printf '%s\n' 'create table public.hello (id int primary key);' > $MIG/20270101000000_hello.sql; printf '%s\n' '// note' >> $KOTLIN; printf '%s\n' 'More docs.' >> docs/ci.md"
run_case 30 "migration comment says 'storage' without 'storage.', no approval: held (R7)" fail R7 "" \
  "printf '%s\n' '-- No storage changes here; this only adds a view' 'create view public.v as select 1 as one;' > $MIG/20270101000000_view.sql"
run_case 31 "new migration with 'storage.' mention in a comment (strict)" fail H2 "$L" \
  "printf '%s\n' '-- touches storage.objects? no, but the guard is strict' > $MIG/20270101000000_c.sql"
run_case 32 "function adds a new storage.from(\"apks\") call (with approval)" fail H3 "$L" \
  "printf '%s\n' 'export const x = (db: any) => db.storage.from(\"apks\");' > backend/supabase/functions/_shared/new_helper.ts"

# Hardening: a .gitattributes textconv driver must not hide content from the guard.
# (The driver is configured in the throwaway repo to simulate a hostile setup.)
git config diff.hide.textconv "sed s/storage/xxxxxxx/g"
run_case 33 "textconv driver via .gitattributes can't hide storage lines" fail H2 "$L" \
  "printf '%s\n' '*.sql diff=hide' > .gitattributes; printf '%s\n' 'drop policy apks_upload_own_folder on storage.objects;' > $MIG/20270101000000_x.sql"
git config --unset diff.hide.textconv
run_case 34 "'-diff' attribute can't turn a migration into unchecked binary" fail H2 "$L" \
  "printf '%s\n' '*.sql -diff' > .gitattributes; printf '%s\n' 'drop policy apks_upload_own_folder on storage.objects;' > $MIG/20270101000000_x.sql"
run_case 35 "file named like a workflow command is printed as text" fail R1 "" \
  "printf 'x\n' > 'scripts/ci/::error::pwned'" gha

run_case 36 "harmless new migration + Kotlin + docs, with approval" pass - "$L" \
  "printf '%s\n' 'create table public.hello (id int primary key);' > $MIG/20270101000000_hello.sql; printf '%s\n' '// note' >> $KOTLIN; printf '%s\n' 'More docs.' >> docs/ci.md"
run_case 37 "migration comment says 'storage' without 'storage.', with approval" pass - "$L" \
  "printf '%s\n' '-- No storage changes here; this only adds a view' 'create view public.v as select 1 as one;' > $MIG/20270101000000_view.sql"

# --- The six bypasses found in the PR #2 verification. Each must now be
# blocked by a hard rule even WITH approval, or (where text matching can't
# recognise it) held for the owner's review without approval.
run_case 38 "bypass 1: quoted \"storage\" + \$\$apks\$\$ (with approval)" fail H2 "$L" \
  "printf '%s\n' 'update \"storage\".buckets set public = false where id = \$\$apks\$\$;' > $MIG/20270101000000_q.sql"
run_case 39 "bypass 2: set search_path = storage (with approval)" fail H2 "$L" \
  "printf '%s\n' 'set search_path = storage, public;' 'drop policy apks_upload_own_folder on objects;' > $MIG/20270101000000_sp.sql"
run_case 40 "bypass 3: dynamic SQL execute format(...) (with approval)" fail H2 "$L" \
  "printf '%s\n' 'do \$x\$ begin' \"  execute format('drop policy %I on %I.objects', 'apks_upload_own_folder', 'stor' || 'age');\" 'end \$x\$;' > $MIG/20270101000000_dyn.sql"
run_case 41 "bypass 4: symlink in migrations/ to an unchecked file (with approval)" fail F2 "$L" \
  "mkdir -p docs/x; printf '%s\n' 'drop policy apks_upload_own_folder on storage.objects;' > docs/x/evil.sql; ln -s ../../../docs/x/evil.sql $MIG/20270101000000_ln.sql"
run_case 42 "bypass 5: storage.from(\\\`apks\\\`) with backticks (with approval)" fail H3 "$L" \
  "printf '%s\n' 'export const f = (db: any) => db.storage.from(\`apks\`).remove([\"x\"]);' > backend/supabase/functions/_shared/x.ts"
run_case 43 "bypass 6: bucket name built at run time, no approval: held (R8)" fail R8 "" \
  "printf '%s\n' 'export const f = (db: any) => db.storage.from(\"ap\" + \"ks\").remove([\"x\"]);' > backend/supabase/functions/_shared/y.ts"
run_case 44 "bypass 3 variant: execute of a variable, no approval: H2 + R7" fail H2 "" \
  "printf '%s\n' 'do \$x\$ declare q text := 1; begin execute q; end \$x\$;' > $MIG/20270101000000_v.sql"

# --- Symlinks and submodules anywhere in protected paths fail closed.
run_case 45 "symlink added under functions/ (with approval)" fail F2 "$L" \
  "ln -s ../../../../docs/ci.md backend/supabase/functions/_shared/link.ts"
run_case 46 "existing migration replaced by a symlink (with approval)" fail F2 "$L" \
  "f=\$(ls $MIG/*.sql | grep -v storage | head -1); rm \"\$f\"; ln -s ../../../docs/ci.md \"\$f\""
run_case 47 "submodule (gitlink) added under functions/ (with approval)" fail F2 "$L" \
  "mkdir -p backend/supabase/functions/sub; git update-index --add --cacheinfo 160000,$BASE,backend/supabase/functions/sub"
run_case 48 "symlink outside protected paths is not affected" pass - "" \
  "ln -s ci.md docs/ci-link.md"

# --- The wider tripwires must not fire on patterns this project uses legitimately.
run_case 49 "search_path = '' / grant execute / execute function (with approval)" pass - "$L" \
  "printf '%s\n' 'create function public.f() returns int language sql security definer set search_path = \"\" as \$\$ select 1 \$\$;' 'grant execute on function public.f() to anon;' 'revoke execute on function public.f() from public;' 'create trigger t after insert on public.apps for each row execute function public.f();' > $MIG/20270101000000_ok.sql"
run_case 50 "new unrelated function file, no approval: held (R8)" fail R8 "" \
  "printf '%s\n' '// note' >> backend/supabase/functions/_shared/validate_test.ts"

# --- R7 also covers the database seed (runs on every local and CI reset).
run_case 51 "seed.sql changed, no approval: held (R7)" fail R7 "" \
  "printf '%s\n' '-- seed note' >> $SEED"
run_case 52 "seed.sql changed, with approval" pass - "$L" \
  "printf '%s\n' '-- seed note' >> $SEED"
run_case 53 "seed.sql deleted, no approval: held (R7)" fail R7 "" \
  "git rm -q $SEED"
run_case 54 "seed.sql renamed away, no approval: held (R7)" fail R7 "" \
  "git mv $SEED backend/supabase/seed_old.sql"

echo "guard self-tests: $pass passed, $fail failed (of $n)"
printf '%s' "$report"
[ "$fail" = 0 ]
