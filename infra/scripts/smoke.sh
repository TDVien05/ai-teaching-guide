#!/bin/sh
# Smoke test for the Docker Compose stack (no OpenRouter key needed).
#   sh infra/scripts/smoke.sh                 # run the whole flow with a new user
#   BASE_URL=http://localhost:8081 sh infra/scripts/smoke.sh
#   SMOKE_USER=abc SMOKE_PASS=xyz SMOKE_MODE=persist sh infra/scripts/smoke.sh
#       -> only log in as an existing user and check data survives `docker compose down && up`
# Requires: sh, curl, grep, sed (available on Linux/macOS/Git Bash).
set -eu

BASE_URL="${BASE_URL:-http://localhost:${APP_PORT:-8080}}"
MODE="${SMOKE_MODE:-full}"
TMP="$(mktemp -d)"
JAR="$TMP/cookies.txt"
trap 'rm -rf "$TMP"' EXIT

pass() { printf '  \033[32m✔\033[0m %s\n' "$1"; }
fail() { printf '  \033[31m✘\033[0m %s\n' "$1"; [ -f "$TMP/body" ] && sed 's/^/      /' "$TMP/body"; exit 1; }

# request METHOD PATH [JSON_BODY] -> prints the HTTP status, body is saved to $TMP/body
request() {
  method="$1"; path="$2"; data="${3:-}"
  token="$(grep -s 'XSRF-TOKEN' "$JAR" | awk '{print $7}' | tail -1 || true)"
  if [ -n "$data" ]; then
    # Send the body from a file to keep UTF-8 intact (Windows shells may change the argv encoding).
    printf '%s' "$data" > "$TMP/request.json"
    curl -s -o "$TMP/body" -w '%{http_code}' -b "$JAR" -c "$JAR" -X "$method" \
      -H 'Content-Type: application/json; charset=utf-8' -H "X-XSRF-TOKEN: ${token}" \
      --data-binary "@$TMP/request.json" "$BASE_URL$path"
  else
    curl -s -o "$TMP/body" -w '%{http_code}' -b "$JAR" -c "$JAR" -X "$method" \
      -H "X-XSRF-TOKEN: ${token}" "$BASE_URL$path"
  fi
}

expect() { # expect STATUS DESCRIPTION METHOD PATH [BODY]
  want="$1"; desc="$2"; shift 2
  got="$(request "$@")"
  [ "$got" = "$want" ] && pass "$desc ($got)" || fail "$desc: mong đợi $want, nhận $got"
}

body_has() { grep -q "$1" "$TMP/body" || fail "Response thiếu: $1"; }

echo "Smoke test: $BASE_URL (mode=$MODE)"

if [ "$MODE" = "persist" ]; then
  : "${SMOKE_USER:?Cần SMOKE_USER}" "${SMOKE_PASS:?Cần SMOKE_PASS}"
  expect 204 "Lấy CSRF token" GET /api/v1/auth/csrf
  expect 200 "Đăng nhập user có sẵn" POST /api/v1/auth/login "{\"username\":\"$SMOKE_USER\",\"password\":\"$SMOKE_PASS\"}"
  expect 200 "Danh sách bài tập" GET /api/v1/assignments
  grep -q '"totalItems":0' "$TMP/body" && fail "Dữ liệu bài tập đã mất sau khi khởi động lại"
  pass "Dữ liệu tài khoản + bài tập còn nguyên"
  expect 200 "Thống kê" GET /api/v1/me/statistics
  body_has '"stepsCompletedByStudent"'
  echo "OK"; exit 0
fi

# 1. Frontend + SPA fallback
code="$(curl -s -o "$TMP/body" -w '%{http_code}' "$BASE_URL/")"; [ "$code" = 200 ] && pass "GET / ($code)" || fail "GET / -> $code"
body_has '<div id="root">'
code="$(curl -s -o "$TMP/body" -w '%{http_code}' "$BASE_URL/assignments/khong-ton-tai/steps/x")"
[ "$code" = 200 ] && pass "Refresh route SPA không 404 ($code)" || fail "SPA fallback -> $code"

# 2. Status through Nginx, no key needed
expect 200 "GET /api/v1/system/status" GET /api/v1/system/status
body_has '"status":"ok"'; body_has '"language":"vi-VN"'
LLM_CONFIGURED=false; grep -q '"llmConfigured":true' "$TMP/body" && LLM_CONFIGURED=true
pass "llmConfigured=$LLM_CONFIGURED"

# 3. Actuator is not public
code="$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/actuator/health")"
[ "$code" = 404 ] && pass "Actuator không public qua Nginx ($code)" || fail "Actuator lộ ra ngoài ($code)"

# 4. Auth: not signed in -> 401 JSON in Vietnamese
expect 401 "GET /me khi chưa đăng nhập" GET /api/v1/me
body_has 'UNAUTHENTICATED'

# 5. CSRF: missing token -> 403
code="$(curl -s -o "$TMP/body" -w '%{http_code}' -X POST -H 'Content-Type: application/json' --data '{}' "$BASE_URL/api/v1/auth/login")"
[ "$code" = 403 ] && pass "Ghi không có CSRF token bị chặn ($code)" || fail "CSRF không được kiểm tra ($code)"

# 6. Registration + session cookie
expect 204 "Lấy CSRF token" GET /api/v1/auth/csrf
grep -q 'XSRF-TOKEN' "$JAR" || fail "Không nhận được cookie XSRF-TOKEN"
USERNAME="smoke_$(date +%s)"
PASSWORD="smoke-pass-123"
expect 201 "Đăng ký $USERNAME" POST /api/v1/auth/register \
  "{\"username\":\"$USERNAME\",\"displayName\":\"Smoke\",\"password\":\"$PASSWORD\",\"grade\":7,\"guardianAcknowledged\":true}"
grep -q 'SG_SESSION' "$JAR" || fail "Không có session cookie"
grep 'SG_SESSION' "$JAR" | grep -q '#HttpOnly_' && pass "Session cookie HttpOnly" || fail "Session cookie không HttpOnly"
expect 200 "GET /me" GET /api/v1/me
body_has "\"username\":\"$USERNAME\""

# 7. Assignments: create -> confirm -> roadmap
expect 201 "Tạo bài tập" POST /api/v1/assignments \
  '{"grade":7,"subject":"Ngữ văn","title":"Smoke test","inputType":"TEXT","promptText":"Nêu cảm nghĩ của em về tình cảm gia đình trong ca dao."}'
ASSIGNMENT_ID="$(sed -n 's/.*"id":"\([0-9a-f-]*\)".*/\1/p' "$TMP/body" | head -1)"
[ -n "$ASSIGNMENT_ID" ] || fail "Không đọc được id bài tập"
expect 422 "Roadmap trước khi xác nhận đề" POST "/api/v1/assignments/$ASSIGNMENT_ID/roadmap"
body_has 'INPUT_NEEDS_CONFIRMATION'
expect 200 "Xác nhận đề" PATCH "/api/v1/assignments/$ASSIGNMENT_ID/prompt" \
  '{"promptText":"Đọc hai câu ca dao sau rồi nêu cảm nghĩ của em về tình cảm gia đình: Công cha như núi Thái Sơn, Nghĩa mẹ như nước trong nguồn chảy ra."}'
body_has '"status":"CONFIRMED"'
if [ "$LLM_CONFIGURED" = true ]; then
  # One real (paid) model call.
  expect 200 "Tạo roadmap bằng AI" POST "/api/v1/assignments/$ASSIGNMENT_ID/roadmap"
  body_has '"status":"ROADMAP_READY"'; body_has '"guidingQuestion":"'
else
  expect 503 "Tạo roadmap khi chưa cấu hình AI" POST "/api/v1/assignments/$ASSIGNMENT_ID/roadmap"
  body_has 'LLM_NOT_CONFIGURED'
fi
expect 200 "Danh sách bài tập" GET /api/v1/assignments
body_has "$ASSIGNMENT_ID"
expect 200 "Thống kê" GET /api/v1/me/statistics
body_has "\"totalAssignments\":1"

# 8. Upload + ingest + search (PDF with a text layer: no AI needed)
FIXTURES="$(dirname "$0")/fixtures"
upload() { # upload ASSIGNMENT_ID FILE -> HTTP status
  token="$(grep -s 'XSRF-TOKEN' "$JAR" | awk '{print $7}' | tail -1 || true)"
  curl -s -o "$TMP/body" -w '%{http_code}' -b "$JAR" -c "$JAR" -H "X-XSRF-TOKEN: ${token}" \
    -F "file=@$2" "$BASE_URL/api/v1/assignments/$1/attachments"
}
await_extraction() { # await_extraction ASSIGNMENT_ID
  i=0
  while [ $i -lt 60 ]; do
    request GET "/api/v1/assignments/$1/extraction" >/dev/null
    grep -q '"processing":false' "$TMP/body" && return 0
    i=$((i + 1)); sleep 1
  done
  fail "Hết thời gian chờ đọc tệp"
}
expect 201 "Tạo bài tập từ PDF" POST /api/v1/assignments '{"grade":8,"subject":"Ngữ văn","title":"Smoke PDF","inputType":"PDF"}'
PDF_ID="$(sed -n 's/.*"id":"\([0-9a-f-]*\)".*/\1/p' "$TMP/body" | head -1)"
code="$(upload "$PDF_ID" "$FIXTURES/sample-text.pdf")"
[ "$code" = 202 ] && pass "Upload PDF qua Nginx ($code)" || fail "Upload PDF -> $code"
await_extraction "$PDF_ID"
body_has '"extractionStatus":"DONE"'; body_has '"kind":"TEXT"'; body_has 'dien tich mieng dat'
pass "PDF được đọc và ingest theo trang"
expect 200 "Tìm kiếm nội dung tệp (không dấu)" GET "/api/v1/search?q=h%C3%ACnh%20thang"
body_has "$PDF_ID"; body_has '"source":"ATTACHMENT"'
code="$(upload "$PDF_ID" "$0")"
[ "$code" = 415 ] && pass "Tệp không phải ảnh/PDF bị từ chối ($code)" || fail "Tệp lạ được nhận ($code)"
if [ "$LLM_CONFIGURED" = false ]; then
  expect 201 "Tạo bài tập từ ảnh" POST /api/v1/assignments '{"grade":7,"inputType":"IMAGE"}'
  IMG_ID="$(sed -n 's/.*"id":"\([0-9a-f-]*\)".*/\1/p' "$TMP/body" | head -1)"
  code="$(upload "$IMG_ID" "$FIXTURES/sample-photo.png")"
  [ "$code" = 202 ] && pass "Upload ảnh ($code)" || fail "Upload ảnh -> $code"
  await_extraction "$IMG_ID"
  body_has '"extractionStatus":"NEEDS_MANUAL_INPUT"'
  pass "Chưa có AI: ảnh yêu cầu học sinh tự gõ, không bịa nội dung"
else
  pass "Bỏ qua upload ảnh (đã cấu hình AI, tránh tốn phí khi smoke test)"
fi

# 9. The admin workspace is closed to students
expect 403 "Học sinh không vào được kho tài liệu admin" GET /api/v1/admin/documents

# 10. Log out
expect 204 "Đăng xuất" POST /api/v1/auth/logout
expect 401 "Session bị huỷ sau đăng xuất" GET /api/v1/me

echo "OK — để kiểm tra dữ liệu còn sau khi khởi động lại:"
echo "  docker compose down && docker compose up -d --wait"
echo "  SMOKE_MODE=persist SMOKE_USER=$USERNAME SMOKE_PASS=$PASSWORD sh infra/scripts/smoke.sh"
