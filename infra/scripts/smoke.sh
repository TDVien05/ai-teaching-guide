#!/bin/sh
# Smoke test cho stack Docker Compose (không cần OpenRouter key).
#   sh infra/scripts/smoke.sh                 # chạy toàn bộ luồng, tạo user mới
#   BASE_URL=http://localhost:8081 sh infra/scripts/smoke.sh
#   SMOKE_USER=abc SMOKE_PASS=xyz SMOKE_MODE=persist sh infra/scripts/smoke.sh
#       -> chỉ đăng nhập user có sẵn và kiểm tra dữ liệu còn sau `docker compose down && up`
# Yêu cầu: sh, curl, grep, sed (có sẵn trên Linux/macOS/Git Bash).
set -eu

BASE_URL="${BASE_URL:-http://localhost:${APP_PORT:-8080}}"
MODE="${SMOKE_MODE:-full}"
TMP="$(mktemp -d)"
JAR="$TMP/cookies.txt"
trap 'rm -rf "$TMP"' EXIT

pass() { printf '  \033[32m✔\033[0m %s\n' "$1"; }
fail() { printf '  \033[31m✘\033[0m %s\n' "$1"; [ -f "$TMP/body" ] && sed 's/^/      /' "$TMP/body"; exit 1; }

# request METHOD PATH [JSON_BODY] -> in ra HTTP status, body lưu ở $TMP/body
request() {
  method="$1"; path="$2"; data="${3:-}"
  token="$(grep -s 'XSRF-TOKEN' "$JAR" | awk '{print $7}' | tail -1 || true)"
  if [ -n "$data" ]; then
    # Gửi body qua file để giữ nguyên UTF-8 (tránh shell Windows đổi bảng mã của argv).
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

# 2. Status qua Nginx, không cần key
expect 200 "GET /api/v1/system/status" GET /api/v1/system/status
body_has '"status":"ok"'; body_has '"language":"vi-VN"'
LLM_CONFIGURED=false; grep -q '"llmConfigured":true' "$TMP/body" && LLM_CONFIGURED=true
pass "llmConfigured=$LLM_CONFIGURED"

# 3. Actuator không public
code="$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/actuator/health")"
[ "$code" = 404 ] && pass "Actuator không public qua Nginx ($code)" || fail "Actuator lộ ra ngoài ($code)"

# 4. Auth: chưa đăng nhập -> 401 JSON tiếng Việt
expect 401 "GET /me khi chưa đăng nhập" GET /api/v1/me
body_has 'UNAUTHENTICATED'

# 5. CSRF: thiếu token -> 403
code="$(curl -s -o "$TMP/body" -w '%{http_code}' -X POST -H 'Content-Type: application/json' --data '{}' "$BASE_URL/api/v1/auth/login")"
[ "$code" = 403 ] && pass "Ghi không có CSRF token bị chặn ($code)" || fail "CSRF không được kiểm tra ($code)"

# 6. Đăng ký + session cookie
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

# 7. Bài tập: tạo -> xác nhận -> roadmap
expect 201 "Tạo bài tập" POST /api/v1/assignments \
  '{"grade":7,"subject":"Toán","title":"Smoke test","inputType":"TEXT","promptText":"Tìm hai số biết tổng và hiệu của chúng."}'
ASSIGNMENT_ID="$(sed -n 's/.*"id":"\([0-9a-f-]*\)".*/\1/p' "$TMP/body" | head -1)"
[ -n "$ASSIGNMENT_ID" ] || fail "Không đọc được id bài tập"
expect 422 "Roadmap trước khi xác nhận đề" POST "/api/v1/assignments/$ASSIGNMENT_ID/roadmap"
body_has 'INPUT_NEEDS_CONFIRMATION'
expect 200 "Xác nhận đề" PATCH "/api/v1/assignments/$ASSIGNMENT_ID/prompt" \
  '{"promptText":"Tìm hai số biết tổng và hiệu của chúng."}'
body_has '"status":"CONFIRMED"'
expect 503 "Tạo roadmap (Phase 1 chưa gọi AI)" POST "/api/v1/assignments/$ASSIGNMENT_ID/roadmap"
if [ "$LLM_CONFIGURED" = true ]; then body_has 'LLM_NOT_IMPLEMENTED'; else body_has 'LLM_NOT_CONFIGURED'; fi
expect 200 "Danh sách bài tập" GET /api/v1/assignments
body_has "$ASSIGNMENT_ID"
expect 200 "Thống kê" GET /api/v1/me/statistics
body_has '"totalAssignments":1'

# 8. Đăng xuất
expect 204 "Đăng xuất" POST /api/v1/auth/logout
expect 401 "Session bị huỷ sau đăng xuất" GET /api/v1/me

echo "OK — để kiểm tra dữ liệu còn sau khi khởi động lại:"
echo "  docker compose down && docker compose up -d --wait"
echo "  SMOKE_MODE=persist SMOKE_USER=$USERNAME SMOKE_PASS=$PASSWORD sh infra/scripts/smoke.sh"
