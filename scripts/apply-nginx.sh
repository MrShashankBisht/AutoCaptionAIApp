#!/usr/bin/env bash
set -euo pipefail

# Applies the modular Nginx configuration:
#   - /etc/nginx/nginx.conf
#   - /etc/nginx/conf.d/upstreams.conf
#   - /etc/nginx/snippets/*.conf
#   - /etc/nginx/sites-available/*.conf
#   - /etc/nginx/sites-enabled/*.conf (symlinks -> ../sites-available/*.conf)
#
# Usage: sudo bash scripts/apply-nginx.sh [path_to_nginx_dir]

if [[ "${EUID}" -ne 0 ]]; then
  echo "Please run with sudo: sudo bash $0" >&2
  exit 1
fi

SCRIPT_PATH="$(readlink -f "${BASH_SOURCE[0]}")"
SCRIPT_DIR="$(cd "$(dirname "${SCRIPT_PATH}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
NGINX_SRC_DIR="${1:-${REPO_ROOT}/infrastructure/nginx}"
NGINX_ETC_DIR="/etc/nginx"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
BACKUP_DIR="/etc/nginx/backups/${TIMESTAMP}"

if [[ ! -f "${NGINX_SRC_DIR}/nginx.conf" ]]; then
  echo "Error: Nginx config source '${NGINX_SRC_DIR}/nginx.conf' not found." >&2
  exit 1
fi

mkdir -p "${BACKUP_DIR}"
for item in nginx.conf conf.d snippets sites-available sites-enabled; do
  if [[ -e "${NGINX_ETC_DIR}/${item}" ]]; then
    cp -a "${NGINX_ETC_DIR}/${item}" "${BACKUP_DIR}/${item}"
  fi
done

restore_backup() {
  echo "Error: nginx -t failed; restoring backup from ${BACKUP_DIR}" >&2
  if [[ -f "${BACKUP_DIR}/nginx.conf" ]]; then
    cp -af "${BACKUP_DIR}/nginx.conf" "${NGINX_ETC_DIR}/nginx.conf"
  fi
  for dir in conf.d snippets sites-available sites-enabled; do
    if [[ -d "${BACKUP_DIR}/${dir}" ]]; then
      rm -rf "${NGINX_ETC_DIR:?}/${dir}"
      cp -a "${BACKUP_DIR}/${dir}" "${NGINX_ETC_DIR}/${dir}"
    fi
  done
}

mkdir -p \
  "${NGINX_ETC_DIR}/conf.d" \
  "${NGINX_ETC_DIR}/snippets" \
  "${NGINX_ETC_DIR}/sites-available" \
  "${NGINX_ETC_DIR}/sites-enabled"

cp -f "${NGINX_SRC_DIR}/nginx.conf" "${NGINX_ETC_DIR}/nginx.conf"
cp -f "${NGINX_SRC_DIR}/conf.d/"*.conf "${NGINX_ETC_DIR}/conf.d/"
cp -f "${NGINX_SRC_DIR}/snippets/"*.conf "${NGINX_ETC_DIR}/snippets/"
cp -f "${NGINX_SRC_DIR}/sites-available/"*.conf "${NGINX_ETC_DIR}/sites-available/"

# Refresh sites-enabled symlinks to match repository sites-enabled/
for link in "${NGINX_SRC_DIR}/sites-enabled/"*; do
  site_name="$(basename "${link}")"
  if [[ -f "${NGINX_ETC_DIR}/sites-available/${site_name}" ]]; then
    ln -sfn "../sites-available/${site_name}" "${NGINX_ETC_DIR}/sites-enabled/${site_name}"
  fi
done

# Remove stock Ubuntu default site symlink if present so it does not conflict on :80
if [[ -L "${NGINX_ETC_DIR}/sites-enabled/default" ]]; then
  rm -f "${NGINX_ETC_DIR}/sites-enabled/default"
fi

if ! nginx -t; then
  restore_backup
  exit 1
fi

systemctl reload nginx
echo "Modular Nginx config validated and reloaded successfully (backup saved at ${BACKUP_DIR})."
