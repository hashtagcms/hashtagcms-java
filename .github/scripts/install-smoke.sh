#!/usr/bin/env bash
# Install HashtagCMS on the database in SPRING_DATASOURCE_URL, start the app, then check that the site,
# the API, the admin login and every admin module's list page answer. CI runs it once per database
# (SQLite, MySQL, MariaDB, PostgreSQL). Usage: install-smoke.sh <path to hashtagcms-app jar>
set -euo pipefail

JAR="$1"
PORT="${SERVER_PORT:-8082}"
export SERVER_PORT="$PORT"
ROOT="http://127.0.0.1:${PORT}"
BASE="${ROOT}/hashtag-cms"
EMAIL="ci-admin@example.com"
PASSWORD="Ci-Secret-123!"
LOG="${RUNNER_TEMP:-/tmp}/hashtagcms-server.log"

out=$(java -jar "$JAR" cms:install --admin-email "$EMAIL" --admin-password "$PASSWORD" --site-domain "$ROOT" 2>&1) || { echo "$out"; exit 1; }
echo "$out" | grep -E '^(Seed|Site|Admin|Install)' || true
echo "$out" | grep -q 'Install complete.' || { echo "$out" | tail -40; echo "FAIL cms:install did not complete"; exit 1; }
context=$(echo "$out" | sed -n 's/.*(context \([^)]*\)).*/\1/p' | head -n1)

java -jar "$JAR" > "$LOG" 2>&1 &
SERVER=$!
trap 'kill $SERVER 2>/dev/null || true' EXIT
for _ in $(seq 1 90); do curl -s -o /dev/null "$BASE/login" && break; sleep 1; done

fail=0
check() { # check <expected status> <path> [text the page must contain]
  local body status
  body=$(mktemp)
  status=$(curl -s -o "$body" -w '%{http_code}' "$BASE$2")
  if [ "$status" != "$1" ]; then
    echo "FAIL $2: HTTP $status (expected $1)"; head -c 600 "$body"; echo; fail=1
  elif [ -n "${3:-}" ] && ! grep -q "$3" "$body"; then
    echo "FAIL $2: page does not contain '$3'"; fail=1
  else
    echo "ok   $2 ($status)"
  fi
  rm -f "$body"
}

check 200 "/"
check 200 "/api/hashtagcms/public/configs/v1/site-configs?site=${context}" '"site"'
check 200 "/login"
check 404 "/this-page-does-not-exist-$RANDOM"

# Log in as the admin, then open the list page of every admin module (runs each module's queries here).
jar=$(mktemp)
csrf=$(curl -s -c "$jar" "$BASE/login" | grep -o 'name="_csrf" value="[^"]*"' | head -n1 | sed 's/.*value="//;s/"$//' || true)
curl -s -b "$jar" -c "$jar" -o /dev/null \
  --data-urlencode "_csrf=$csrf" --data-urlencode "email=$EMAIL" --data-urlencode "password=$PASSWORD" "$BASE/login"
page=$(mktemp)
read -r s url < <(curl -s -L -b "$jar" -o "$page" -w '%{http_code} %{url_effective}\n' "$BASE/admin/dashboard")
if [ "$s" = "200" ] && [[ "$url" != */login* ]]; then echo "ok   admin login + /admin/dashboard"; else echo "FAIL admin login: HTTP $s at $url"; fail=1; fi

modules=$(grep -o 'controller_name&quot;:&quot;[a-z_-]*' "$page" | sed 's/.*&quot;//' | sort -u)
[ -n "$modules" ] || { echo "FAIL no admin modules found on the dashboard"; fail=1; }
for m in $modules; do
  read -r s url < <(curl -s -L -b "$jar" -o /dev/null -w '%{http_code} %{url_effective}\n' "$BASE/admin/$m")
  if [ "$s" = "200" ] && [[ "$url" != */login* ]]; then echo "ok   /admin/$m"; else echo "FAIL /admin/$m: HTTP $s at $url"; fail=1; fi
done

if grep -E '^[0-9TZ:. -]+ *ERROR' "$LOG" > /dev/null; then
  echo "Errors in the server log:"; grep -E -A5 '^[0-9TZ:. -]+ *ERROR' "$LOG" | head -60; fail=1
fi
exit $fail
