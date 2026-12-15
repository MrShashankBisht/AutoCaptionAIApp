#!/usr/bin/env bash
set -euo pipefail

# Applies the unified Nginx configuration (preserving Portfolio, pgAdmin, Ollama,
# Whisper Studio, and adding VakEdit dev/staging/prod upstreams & locations).
# Usage: sudo bash scripts/apply-nginx.sh [path_to_nginx_conf]

if [[ "${EUID}" -ne 0 ]]; then
  echo "Please run with sudo: sudo bash $0" >&2
  exit 1
fi

SCRIPT_PATH="$(readlink -f "${BASH_SOURCE[0]}")"
SCRIPT_DIR="$(cd "$(dirname "${SCRIPT_PATH}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
NGINX_SRC="${1:-${REPO_ROOT}/infrastructure/nginx/shashankbisht.com.nginx.conf}"
NGINX_DEST="/etc/nginx/nginx.conf"
BACKUP="/etc/nginx/nginx.conf.bak.$(date -u +%Y%m%dT%H%M%SZ)"

if [[ ! -f "${NGINX_SRC}" ]]; then
  echo "Error: Nginx config source '${NGINX_SRC}' not found." >&2
  exit 1
fi

cp -a "${NGINX_DEST}" "${BACKUP}"
cp -f "${NGINX_SRC}" "${NGINX_DEST}"

if ! nginx -t; then
  echo "Error: nginx -t failed; restoring backup ${BACKUP}" >&2
  cp -f "${BACKUP}" "${NGINX_DEST}"
  exit 1
fi

systemctl reload nginx
echo "Nginx validated and reloaded successfully (backup saved at ${BACKUP})."
