#!/usr/bin/env bash
# Runs ON the remote WAS node (invoked by Jenkins over SSH, one node at a
# time). Swaps in the new WAR, restarts the systemd service, and polls the
# health endpoint. A copy of the previous WAR is kept at $BACKUP_WAR for
# manual recovery; automatic rollback-on-failure is intentionally not
# implemented yet (see README.md "범위에 대한 메모" — TODO).
#
# Provisioning preconditions on the WAS node (not set up by this script —
# do this once per node, e.g. via Terraform user_data / cloud-init when
# item 3 of the plan lands):
#   1. ${APP_DIR} already exists and is owned by the SSH/app user, so this
#      script never needs root just to create it.
#   2. deploy/systemd/architecture-template-sudoers installed at
#      /etc/sudoers.d/architecture-template, granting the app user
#      passwordless `systemctl restart architecture-template` only.
#
# Usage: remote-deploy.sh <new-war-path>
set -euo pipefail

APP_DIR="/opt/architecture-template"
APP_WAR="${APP_DIR}/app.war"
BACKUP_WAR="${APP_DIR}/app.war.bak"
SERVICE_NAME="architecture-template"
HEALTH_URL="http://127.0.0.1:${SERVER_PORT:-8081}/actuator/health"
HEALTH_RETRIES=30
HEALTH_INTERVAL_SECONDS=2

NEW_WAR="${1:?usage: remote-deploy.sh <new-war-path>}"

if [[ ! -f "${NEW_WAR}" ]]; then
    echo "New WAR not found at ${NEW_WAR}" >&2
    exit 1
fi

if [[ ! -d "${APP_DIR}" || ! -w "${APP_DIR}" ]]; then
    echo "${APP_DIR} must already exist and be writable by this user — provisioning step was skipped for this node." >&2
    exit 1
fi

if [[ -f "${APP_WAR}" ]]; then
    cp -f "${APP_WAR}" "${BACKUP_WAR}"
fi

cp -f "${NEW_WAR}" "${APP_WAR}"
sudo systemctl restart "${SERVICE_NAME}"

wait_for_health() {
    for ((i = 1; i <= HEALTH_RETRIES; i++)); do
        if curl -sf -o /dev/null "${HEALTH_URL}"; then
            echo "Health check passed after ${i} attempt(s)."
            return 0
        fi
        sleep "${HEALTH_INTERVAL_SECONDS}"
    done
    return 1
}

if wait_for_health; then
    echo "Deploy succeeded: ${NEW_WAR}"
    exit 0
fi

echo "Health check failed after ${HEALTH_RETRIES} attempts." >&2
echo "Previous WAR kept at ${BACKUP_WAR} for manual recovery:" >&2
echo "  cp ${BACKUP_WAR} ${APP_WAR} && sudo systemctl restart ${SERVICE_NAME}" >&2
exit 1
