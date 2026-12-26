#!/usr/bin/env bash
# Slingshot 2.0.26: CI check of the bug upload path against the real bug report repo.
# This check uses the repository secret values from CI only. They never reach the APK.
# It uploads a tiny PNG, creates an issue with the screenshot in the body, checks the body,
# then closes the issue. It never prints the token.
set -euo pipefail

REPO="${SLINGSHOT_BUG_REPORT_REPO:-}"
TOKEN="${SLINGSHOT_BUG_REPORT_TOKEN:-}"
if [ -z "$TOKEN" ] || [ -z "$REPO" ]; then
  echo "BUG UPLOAD CHECK FAIL: SLINGSHOT_BUG_REPORT_TOKEN and SLINGSHOT_BUG_REPORT_REPO must be set"
  exit 1
fi

TMP="$(mktemp -d)"
cleanup() { rm -rf "$TMP"; }
trap cleanup EXIT
CONFIG="$TMP/curl.cfg"
umask 077
{
  echo 'header = "Authorization: Bearer '"$TOKEN"'"'
  echo 'header = "Accept: application/vnd.github+json"'
  echo 'header = "X-GitHub-Api-Version: 2022-11-28"'
  echo 'header = "User-Agent: Slingshot-CI-Bug-Check"'
} > "$CONFIG"

api() { # method url body-file out-file -> prints http code
  local method="$1" url="$2" body="${3:-}" out="$4"
  if [ -n "$body" ]; then
    curl -sS --config "$CONFIG" -X "$method" -H "Content-Type: application/json" \
      --data-binary "@$body" -o "$out" -w '%{http_code}' "$url"
  else
    curl -sS --config "$CONFIG" -X "$method" -o "$out" -w '%{http_code}' "$url"
  fi
}

print_github_message() {
  python3 - "$1" <<'PY' || true
import json, sys
try:
    data = json.load(open(sys.argv[1]))
    message = data.get("message", "")
    if message:
        print("GitHub says:", message)
except Exception:
    pass
PY
}

echo "== Bug upload check for the bug report repo"
REPO_JSON="$TMP/repo.json"
CODE="$(api GET "https://api.github.com/repos/$REPO" "" "$REPO_JSON")"
if [ "$CODE" != "200" ]; then
  echo "BUG UPLOAD CHECK FAIL: cannot read the bug report repo (HTTP $CODE). Check SLINGSHOT_BUG_REPORT_REPO and the token repo access."
  print_github_message "$REPO_JSON"
  exit 1
fi
REPO_ID="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("id",0))' "$REPO_JSON")"
if [ -z "$REPO_ID" ] || [ "$REPO_ID" = "0" ]; then
  echo "BUG UPLOAD CHECK FAIL: bug report repo has no numeric id"
  exit 1
fi

# 1x1 orange PNG.
base64 -d > "$TMP/ci-bug-check.png" <<'PNG'
iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==
PNG
FILE_NAME="ci-bug-check-${GITHUB_RUN_NUMBER:-local}.png"
UPLOAD_JSON="$TMP/upload.json"
UPLOAD_CODE="$(curl -sS --config "$CONFIG" -X POST \
  -H "Accept: application/json" -H "Content-Type: image/png" \
  --data-binary "@$TMP/ci-bug-check.png" \
  -o "$UPLOAD_JSON" -w '%{http_code}' \
  "https://uploads.github.com/user-attachments/assets?name=${FILE_NAME}&content_type=image%2Fpng&repository_id=${REPO_ID}")"
if [ "$UPLOAD_CODE" != "201" ]; then
  echo "BUG UPLOAD CHECK FAIL: screenshot upload failed (HTTP $UPLOAD_CODE). The token needs write access to the bug report repo for screenshot attachments."
  print_github_message "$UPLOAD_JSON"
  exit 1
fi
ASSET_URL="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("url",""))' "$UPLOAD_JSON")"
case "$ASSET_URL" in
  https://github.com/user-attachments/assets/*) ;;
  *)
    echo "BUG UPLOAD CHECK FAIL: upload returned no asset URL"
    exit 1
    ;;
esac
echo "Screenshot uploaded to the GitHub attachment store."

TITLE="[CI] Bug upload check run ${GITHUB_RUN_NUMBER:-local}"
BODY_FILE="$TMP/issue.json"
python3 - "$BODY_FILE" "$TITLE" "$ASSET_URL" <<'PY'
import json, sys
# python3 - <body-file> <title> <asset-url> sets sys.argv[1:] to those values.
body = "\n".join([
    "Automated Slingshot CI check of the debug bug capture upload.",
    "",
    "Note: CI smoke test",
    "Time: CI",
    "Phone: GitHub Actions runner",
    "App: Slingshot CI check",
    "Screenshot:",
    "",
    f"![Screenshot]({sys.argv[3]})",
])
json.dump({"title": sys.argv[2], "body": body}, open(sys.argv[1], "w"))
PY
ISSUE_JSON="$TMP/issue-out.json"
ISSUE_CODE="$(api POST "https://api.github.com/repos/$REPO/issues" "$BODY_FILE" "$ISSUE_JSON")"
if [ "$ISSUE_CODE" != "201" ]; then
  echo "BUG UPLOAD CHECK FAIL: issue create failed (HTTP $ISSUE_CODE)"
  print_github_message "$ISSUE_JSON"
  exit 1
fi
ISSUE_NUMBER="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("number",0))' "$ISSUE_JSON")"
ISSUE_URL="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("html_url",""))' "$ISSUE_JSON")"
ISSUE_BODY="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("body",""))' "$ISSUE_JSON")"
if ! printf '%s' "$ISSUE_BODY" | grep -qF "$ASSET_URL"; then
  echo "BUG UPLOAD CHECK FAIL: created issue body does not contain the screenshot link"
  exit 1
fi
echo "Issue created with the screenshot link: $ISSUE_URL"

# Close the smoke issue so it does not clutter the bug list.
CLOSE_FILE="$TMP/close.json"
printf '{"state":"closed"}' > "$CLOSE_FILE"
CLOSE_CODE="$(api PATCH "https://api.github.com/repos/$REPO/issues/$ISSUE_NUMBER" "$CLOSE_FILE" "$TMP/close-out.json")" || CLOSE_CODE="000"
if [ "$CLOSE_CODE" = "200" ]; then
  echo "Smoke issue closed."
else
  echo "BUG UPLOAD CHECK WARN: could not close the smoke issue (HTTP $CLOSE_CODE). Close it by hand."
fi
echo "BUG UPLOAD CHECK PASSED"
