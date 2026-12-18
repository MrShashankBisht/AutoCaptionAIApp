#!/usr/bin/env bash
set -euo pipefail

# Idempotent, health-gated, rollback-safe deployment script for VakEdit Server (:server).
# Usage: scripts/deploy-server.sh <dev|staging|prod> [commit_sha]

ENVIRONMENT_RAW="${1:-}"
TARGET_SHA="${2:-}"

if [[ -z "${ENVIRONMENT_RAW}" ]]; then
  echo "Usage: $0 <dev|staging|prod> [commit_sha]" >&2
  exit 2
fi

case "${ENVIRONMENT_RAW}" in
  dev|development)
    ENV_NAME="dev"
    BRANCH="development"
    TARGET_COMPOSE_PROJECT_NAME="vakedit-dev"
    TARGET_HOST_API_PORT="8301"
    PUBLIC_URL="https://dev.vakedit.com"
    ;;
  staging)
    ENV_NAME="staging"
    BRANCH="staging"
    TARGET_COMPOSE_PROJECT_NAME="vakedit-staging"
    TARGET_HOST_API_PORT="8302"
    PUBLIC_URL="https://staging.vakedit.com"
    ;;
  prod|production|main)
    ENV_NAME="prod"
    BRANCH="main"
    TARGET_COMPOSE_PROJECT_NAME="vakedit-prod"
    TARGET_HOST_API_PORT="8303"
    PUBLIC_URL="https://vakedit.com"
    ;;
  *)
    echo "Unknown environment '${ENVIRONMENT_RAW}'. Expected dev|staging|prod." >&2
    exit 2
    ;;
esac

DEPLOY_BASE_DIR="${DEPLOY_BASE_DIR:-${HOME}/deployments/vakedit-server}"
APP_DIR="${DEPLOY_BASE_DIR}/${ENV_NAME}"
COMPOSE_FILE="infrastructure/docker/docker-compose.server.yml"

if [[ ! -d "${APP_DIR}/.git" ]]; then
  echo "Error: Deployment directory '${APP_DIR}' is not initialized as a Git repo." >&2
  exit 1
fi

cd "${APP_DIR}"

if [[ ! -f ".env" ]]; then
  echo "Error: Missing '${APP_DIR}/.env'. Create it from .env.server.example (chmod 600) before deploying." >&2
  exit 1
fi
chmod 600 .env

# Load environment variables while forcing branch-scoped Compose identity & port
set -a
# shellcheck disable=SC1091
source .env
set +a

export APP_ENV="${ENV_NAME}"
export COMPOSE_PROJECT_NAME="${TARGET_COMPOSE_PROJECT_NAME}"
export HOST_API_PORT="${TARGET_HOST_API_PORT}"
export DOCKER_BUILDKIT=1
export COMPOSE_DOCKER_CLI_BUILD=1

compose() {
  docker compose -p "${COMPOSE_PROJECT_NAME}" --env-file "${APP_DIR}/.env" -f "${COMPOSE_FILE}" "$@"
}

PREV_SHA="$(git rev-parse HEAD)"
echo "==> [${ENV_NAME}] Starting VakEdit Server deployment (previous SHA: ${PREV_SHA})"

PREV_STATE_FILE="${APP_DIR}/.last_good_sha"
if [[ -f "${PREV_STATE_FILE}" ]]; then
  ROLLBACK_SHA="$(cat "${PREV_STATE_FILE}")"
else
  ROLLBACK_SHA="${PREV_SHA}"
fi

# Fetch & checkout target commit
git fetch origin "${BRANCH}" --prune
if [[ -n "${TARGET_SHA}" ]]; then
  git checkout --force "${BRANCH}"
  git reset --hard "${TARGET_SHA}"
else
  git checkout --force "${BRANCH}"
  git reset --hard "origin/${BRANCH}"
fi

NEW_SHA="$(git rev-parse --short HEAD)"
export IMAGE_TAG="${NEW_SHA}"
echo "==> [${ENV_NAME}] Deploying branch '${BRANCH}' at SHA ${NEW_SHA} (127.0.0.1:${HOST_API_PORT} -> ${PUBLIC_URL}/)"

rollback() {
  echo "!! [${ENV_NAME}] Deployment failed; rolling back to ${ROLLBACK_SHA}..." >&2
  compose logs --tail=100 server postgres || true
  git reset --hard "${ROLLBACK_SHA}"
  export IMAGE_TAG="$(git rev-parse --short HEAD)"
  compose build
  compose up -d --remove-orphans
  echo "!! [${ENV_NAME}] Rollback complete to ${IMAGE_TAG}." >&2
}

# Build Kotlin/Wasm web marketing bundle unless prebuilt in CI (SKIP_WEB_BUILD=1)
WEB_STAGE_DIR="${APP_DIR}/infrastructure/docker/web-dist"
mkdir -p "${WEB_STAGE_DIR}"
if [[ "${SKIP_WEB_BUILD:-0}" == "1" ]]; then
  if [[ ! -f "${WEB_STAGE_DIR}/index.html" ]]; then
    echo "Error: SKIP_WEB_BUILD=1 was set, but ${WEB_STAGE_DIR}/index.html is missing." >&2
    exit 1
  fi
  echo "==> [${ENV_NAME}] Using prebuilt Kotlin/Wasm web frontend in ${WEB_STAGE_DIR}"
elif [[ -f "${APP_DIR}/composeApp/build.gradle.kts" ]]; then
  if command -v java >/dev/null 2>&1 || [[ -n "${JAVA_HOME:-}" ]]; then
    echo "==> [${ENV_NAME}] Building Kotlin/Wasm web frontend (:composeApp:wasmJsBrowserDistribution)..."
    ./gradlew :composeApp:wasmJsBrowserDistribution --no-daemon
    rm -rf "${WEB_STAGE_DIR:?}"/*
    cp -R "${APP_DIR}/composeApp/build/dist/wasmJs/productionExecutable/." "${WEB_STAGE_DIR}/"
  elif [[ -f "${WEB_STAGE_DIR}/index.html" ]]; then
    echo "==> [${ENV_NAME}] Using pre-staged Kotlin/Wasm web frontend in ${WEB_STAGE_DIR}"
  else
    echo "Error: JAVA_HOME/java not found on host and no prebuilt web-dist/index.html staged." >&2
    exit 1
  fi
fi

# Build server image (only :server module via settings.server.gradle.kts + staged Kotlin/Wasm static bundle)
compose build

# Start Postgres first and wait for healthcheck
compose up -d postgres
echo "==> [${ENV_NAME}] Waiting for PostgreSQL healthcheck..."
for i in $(seq 1 30); do
  PG_OK="$(docker inspect -f '{{.State.Health.Status}}' "$(compose ps -q postgres)" 2>/dev/null || echo "starting")"
  if [[ "${PG_OK}" == "healthy" ]]; then
    break
  fi
  if [[ "${i}" -eq 30 ]]; then
    echo "Error: Postgres failed to become healthy." >&2
    rollback
    exit 1
  fi
  sleep 2
done

# Pre-cutover DB safety backup (best-effort if schema already exists)
mkdir -p "${APP_DIR}/backups"
BACKUP_FILE="${APP_DIR}/backups/pre_deploy_${ENV_NAME}_${NEW_SHA}_$(date -u +%Y%m%dT%H%M%SZ).sql.gz"
if compose exec -T postgres pg_dump -U "${POSTGRES_USER:-vakedit}" "${POSTGRES_DB:-vakedit}" 2>/dev/null | gzip > "${BACKUP_FILE}"; then
  chmod 600 "${BACKUP_FILE}"
  ls -1t "${APP_DIR}/backups"/pre_deploy_*.sql.gz 2>/dev/null | tail -n +11 | xargs -r rm -f
else
  rm -f "${BACKUP_FILE}"
fi

# Start/recreate Spring Boot server (Flyway runs automatically on boot)
echo "==> [${ENV_NAME}] Starting VakEdit Spring Boot server..."
if ! compose up -d --remove-orphans; then
  echo "Error: docker compose up failed." >&2
  rollback
  exit 1
fi

# Health gate: web root, API service info, liveness, readiness (includes DB), and OpenAPI spec
ROOT_URL="http://127.0.0.1:${HOST_API_PORT}/"
INFO_URL="http://127.0.0.1:${HOST_API_PORT}/api/v1/info"
HEALTH_URL="http://127.0.0.1:${HOST_API_PORT}/actuator/health"
READY_URL="http://127.0.0.1:${HOST_API_PORT}/actuator/health/readiness"
OPENAPI_URL="http://127.0.0.1:${HOST_API_PORT}/v3/api-docs"

echo "==> [${ENV_NAME}] Waiting for Spring Boot + Flyway health gate..."
HEALTH_OK=0
for i in $(seq 1 45); do
  if curl -fsS --max-time 3 "${ROOT_URL}" >/dev/null 2>&1 \
    && curl -fsS --max-time 3 "${INFO_URL}" >/dev/null 2>&1 \
    && curl -fsS --max-time 3 "${HEALTH_URL}" >/dev/null 2>&1 \
    && curl -fsS --max-time 5 "${READY_URL}" >/dev/null 2>&1 \
    && curl -fsS --max-time 5 "${OPENAPI_URL}" >/dev/null 2>&1; then
    HEALTH_OK=1
    break
  fi
  sleep 2
done

if [[ "${HEALTH_OK}" -ne 1 ]]; then
  echo "Error: Health gate timed out for ${ENV_NAME}." >&2
  compose ps
  rollback
  exit 1
fi

git rev-parse HEAD > "${PREV_STATE_FILE}"

# Clean up dangling images older than 7 days
docker image prune -f --filter "until=168h" >/dev/null 2>&1 || true

echo "==> [${ENV_NAME}] Deployment succeeded at SHA ${NEW_SHA}"
compose ps
