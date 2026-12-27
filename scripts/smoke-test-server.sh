#!/usr/bin/env bash
set -euo pipefail

# End-to-end live verification script for a deployed VakEdit Server environment.
# Usage: scripts/smoke-test-server.sh <dev|staging|prod> [--with-db-e2e]

ENV_RAW="${1:-}"
WITH_DB_E2E="${2:-}"

case "${ENV_RAW}" in
  dev|development)
    ENV_NAME="dev"
    HOST_PORT="8301"
    PUBLIC_HOST="dev.vakedit.com"
    COMPOSE_PROJECT="vakedit-dev"
    ;;
  staging)
    ENV_NAME="staging"
    HOST_PORT="8302"
    PUBLIC_HOST="staging.vakedit.com"
    COMPOSE_PROJECT="vakedit-staging"
    ;;
  prod|production|main)
    ENV_NAME="prod"
    HOST_PORT="8303"
    PUBLIC_HOST="vakedit.com"
    COMPOSE_PROJECT="vakedit-prod"
    ;;
  *)
    echo "Usage: $0 <dev|staging|prod> [--with-db-e2e]" >&2
    exit 2
    ;;
esac

BASE_URL="http://127.0.0.1:${HOST_PORT}"

assert_status() {
  local expected="$1"
  local method="$2"
  local path="$3"
  shift 3
  local code
  code="$(curl -sS -o /tmp/vakedit_smoke_body.txt -w "%{http_code}" -X "${method}" "$@" "${BASE_URL}${path}")"
  if [[ "${code}" != "${expected}" ]]; then
    echo "FAIL [${ENV_NAME}] ${method} ${path} -> expected HTTP ${expected}, got ${code}" >&2
    cat /tmp/vakedit_smoke_body.txt >&2 || true
    exit 1
  fi
  echo "PASS [${ENV_NAME}] ${method} ${path} -> HTTP ${code}"
}

echo "==> Running HTTP & Reverse-Proxy Smoke Tests against ${BASE_URL} (host: https://${PUBLIC_HOST})"

assert_status "200" GET "/"
grep -q "vakeditApp.js" /tmp/vakedit_smoke_body.txt
assert_status "200" GET "/vakeditApp.js"

assert_status "200" GET "/privacy-policy"
grep -q "VakEdit Privacy Policy" /tmp/vakedit_smoke_body.txt
assert_status "200" GET "/privacy"

assert_status "200" GET "/delete-account"
grep -q "Delete Your VakEdit Account" /tmp/vakedit_smoke_body.txt
assert_status "200" GET "/delete-account.html"
assert_status "200" GET "/account-deletion"

assert_status "200" GET "/api/v1/info"
grep -q '"service":"vakedit-server"' /tmp/vakedit_smoke_body.txt

assert_status "200" GET "/actuator/health"
assert_status "200" GET "/actuator/health/liveness"
assert_status "200" GET "/actuator/health/readiness"
assert_status "200" GET "/actuator/info"

# Swagger UI & OpenAPI with forwarded domain headers (mounted at / on vakedit.com subdomains)
assert_status "200" GET "/swagger-ui/index.html"
assert_status "200" GET "/v3/api-docs" \
  -H "X-Forwarded-Proto: https" \
  -H "X-Forwarded-Host: ${PUBLIC_HOST}" \
  -H "X-Forwarded-Port: 443"
grep -q "https://${PUBLIC_HOST}" /tmp/vakedit_smoke_body.txt
echo "PASS [${ENV_NAME}] OpenAPI server URL reflects https://${PUBLIC_HOST}"

# Security & RFC 7807 ProblemDetail negative cases
assert_status "401" GET "/api/v1/users/me"
assert_status "401" GET "/api/v1/projects"
assert_status "401" POST "/api/v1/projects" -H "Content-Type: application/json" -d '{"title":"x","projectJson":"{}"}'
assert_status "400" POST "/api/v1/auth/oauth/github" -H "Content-Type: application/json" -d '{"token":"abc"}'
assert_status "400" POST "/api/v1/auth/oauth/google" -H "Content-Type: application/json" -d '{"token":""}'
assert_status "401" POST "/api/v1/auth/oauth/google" -H "Content-Type: application/json" -d '{"token":"invalid-token-123"}'
assert_status "401" POST "/api/v1/auth/refresh" -H "Content-Type: application/json" -d '{"refreshToken":"invalid-refresh"}'
assert_status "204" POST "/api/v1/auth/logout" -H "Content-Type: application/json" -d '{"refreshToken":"nonexistent"}'

# CORS preflight
CORS_HEADERS="$(curl -sS -D - -o /dev/null -X OPTIONS "${BASE_URL}/api/v1/projects" \
  -H "Origin: https://${PUBLIC_HOST}" \
  -H "Access-Control-Request-Method: GET" \
  -H "Access-Control-Request-Headers: Authorization,Content-Type")"
echo "${CORS_HEADERS}" | grep -qi "Access-Control-Allow-Origin: https://${PUBLIC_HOST}"
echo "PASS [${ENV_NAME}] CORS preflight verified for https://${PUBLIC_HOST}"

if [[ "${WITH_DB_E2E}" == "--with-db-e2e" ]]; then
  DEPLOY_DIR="${HOME}/deployments/vakedit-server/${ENV_NAME}"
  ENV_FILE="${DEPLOY_DIR}/.env"
  if [[ ! -f "${ENV_FILE}" ]]; then
    echo "Missing ${ENV_FILE} for --with-db-e2e" >&2
    exit 1
  fi
  set -a
  # shellcheck disable=SC1090
  source "${ENV_FILE}"
  set +a

  echo "==> Running Authenticated PostgreSQL E2E CRUD + Optimistic Lock + Cascade Cleanup (${ENV_NAME})"
  USER_ID="$(cat /proc/sys/kernel/random/uuid)"
  EMAIL="smoke-${USER_ID}@vakedit.app"
  NOW_ISO="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

  docker compose -p "${COMPOSE_PROJECT}" -f "${DEPLOY_DIR}/infrastructure/docker/docker-compose.server.yml" exec -T postgres \
    psql -U "${POSTGRES_USER:-vakedit}" -d "${POSTGRES_DB:-vakedit}" -v ON_ERROR_STOP=1 -c \
    "INSERT INTO users (id, email, display_name, created_at, updated_at) VALUES ('${USER_ID}', '${EMAIL}', 'Smoke Test User', '${NOW_ISO}', '${NOW_ISO}');" >/dev/null

  TOKEN="$(python3 - "${USER_ID}" "${EMAIL}" "${JWT_SECRET}" "${JWT_ISSUER:-vakedit-server}" <<'PY'
import base64, hashlib, hmac, json, sys, time
uid, email, secret, issuer = sys.argv[1:5]
def b64u(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()
now = int(time.time())
header = b64u(json.dumps({"alg": "HS256", "typ": "JWT"}, separators=(",", ":")).encode())
payload = b64u(json.dumps({"iss": issuer, "sub": uid, "iat": now, "exp": now + 300, "email": email, "name": "Smoke Test User"}, separators=(",", ":")).encode())
key = secret.encode()
if len(key) < 32:
    key = hashlib.sha256(key).digest()
sig = b64u(hmac.new(key, f"{header}.{payload}".encode(), hashlib.sha256).digest())
print(f"{header}.{payload}.{sig}")
PY
)"

  AUTH_HDR="Authorization: Bearer ${TOKEN}"
  assert_status "200" GET "/api/v1/users/me" -H "${AUTH_HDR}"
  assert_status "200" PATCH "/api/v1/users/me" -H "${AUTH_HDR}" -H "Content-Type: application/json" -d '{"displayName":"Updated Smoke","bio":"Live E2E"}'

  # Invalid projectJson -> 400 ProblemDetail
  assert_status "400" POST "/api/v1/projects" -H "${AUTH_HDR}" -H "Content-Type: application/json" \
    -d '{"title":"Bad JSON","projectJson":"{not-json"}'

  # Valid project creation -> 201
  assert_status "201" POST "/api/v1/projects" -H "${AUTH_HDR}" -H "Content-Type: application/json" \
    -d '{"title":"Smoke Project","projectJson":"{\"id\":\"smoke\",\"clips\":[]}","assets":[{"assetType":"VIDEO","localStoragePath":"/local/smoke.mp4"}]}'
  PROJECT_ID="$(python3 -c 'import json; print(json.load(open("/tmp/vakedit_smoke_body.txt"))["id"])')"

  assert_status "200" GET "/api/v1/projects/${PROJECT_ID}" -H "${AUTH_HDR}"
  assert_status "400" GET "/api/v1/projects/not-a-uuid" -H "${AUTH_HDR}"
  assert_status "200" GET "/api/v1/projects?page=0&size=10" -H "${AUTH_HDR}"

  # Optimistic lock update 0 -> 1, then stale 0 -> 409
  assert_status "200" PUT "/api/v1/projects/${PROJECT_ID}" -H "${AUTH_HDR}" -H "Content-Type: application/json" \
    -d '{"title":"Smoke Project v2","projectJson":"{\"id\":\"smoke\",\"v\":2}","expectedVersion":0,"assets":[]}'
  assert_status "409" PUT "/api/v1/projects/${PROJECT_ID}" -H "${AUTH_HDR}" -H "Content-Type: application/json" \
    -d '{"title":"Stale","projectJson":"{\"id\":\"smoke\",\"v\":99}","expectedVersion":0,"assets":[]}'

  # Soft delete -> 204, GET -> 404
  assert_status "204" DELETE "/api/v1/projects/${PROJECT_ID}" -H "${AUTH_HDR}"
  assert_status "404" GET "/api/v1/projects/${PROJECT_ID}" -H "${AUTH_HDR}"

  # Custom text style CRUD -> 201, 200, 200, 204
  assert_status "201" POST "/api/v1/text-styles" -H "${AUTH_HDR}" -H "Content-Type: application/json" \
    -d '{"name":"Smoke Style","fontId":"oswald","fontSizeSp":30.0,"textColorArgb":4294967295,"borderColorArgb":4278190080,"hasShadow":true}'
  STYLE_ID="$(python3 -c 'import json; print(json.load(open("/tmp/vakedit_smoke_body.txt"))["id"])')"
  assert_status "200" GET "/api/v1/text-styles" -H "${AUTH_HDR}"
  assert_status "200" PUT "/api/v1/text-styles/${STYLE_ID}" -H "${AUTH_HDR}" -H "Content-Type: application/json" \
    -d '{"name":"Smoke Style v2","fontId":"poppins","fontSizeSp":28.0,"textColorArgb":4294967295}'
  assert_status "204" DELETE "/api/v1/text-styles/${STYLE_ID}" -H "${AUTH_HDR}"

  # Transcriptions listing -> 200
  assert_status "200" GET "/api/v1/transcriptions?page=0&size=10" -H "${AUTH_HDR}"

  # Delete smoke user (cascades project row) -> 204, GET -> 404
  assert_status "204" DELETE "/api/v1/users/me" -H "${AUTH_HDR}"
  assert_status "404" GET "/api/v1/users/me" -H "${AUTH_HDR}"
fi

rm -f /tmp/vakedit_smoke_body.txt
echo "==> All smoke checks passed for ${ENV_NAME}!"
