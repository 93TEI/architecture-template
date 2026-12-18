#!/usr/bin/env bash
# Runs ON the remote WAS node (invoked by Jenkins over SSH, one node at a
# time). Takes ONE bundle (app.war + systemd unit + sudoers, built by the
# Jenkinsfile Package stage as architecture-template-deploy.tar.gz) and
# swaps all three in together, then restarts the systemd service and
# polls the health endpoint. Bundling them means a node's WAR version and
# its systemd/sudoers version can never drift apart — they always move
# together as one artifact, closing the gap where Terraform's
# ncloud_init_script only installs those files once at first boot and
# never again (see README.md's "최초 생성 + 지속적 동기화" split: Terraform
# owns the baseline, this script owns every change after that).
#
# A copy of the previous WAR is kept at $BACKUP_WAR for manual recovery;
# automatic rollback-on-failure is intentionally not implemented yet (see
# README.md "범위에 대한 메모" — TODO).
#
# Provisioning preconditions on the WAS node (set up once by Terraform's
# init-was.sh.tftpl, not by this script):
#   1. ${APP_DIR} already exists and is owned by the SSH/app user, so this
#      script never needs root just to create it.
#   2. deploy/systemd/architecture-template-sudoers installed at
#      /etc/sudoers.d/architecture-template, granting the app user
#      passwordless `systemctl restart architecture-template` and
#      `apply-config.sh` with its two fixed arguments only.
#   3. deploy/systemd/apply-config.sh installed at
#      /opt/architecture-template/bin/apply-config.sh (root-owned) — the
#      one script actually allowed to install a new unit/sudoers file.
#
# Usage: remote-deploy.sh <new-bundle-tar-gz-path>
set -euo pipefail

APP_DIR="/opt/architecture-template"
APP_WAR="${APP_DIR}/app.war"
BACKUP_WAR="${APP_DIR}/app.war.bak"
INCOMING_DIR="${APP_DIR}/incoming"
SERVICE_NAME="architecture-template"
HEALTH_URL="http://127.0.0.1:${SERVER_PORT:-8081}/actuator/health"
HEALTH_RETRIES=30
HEALTH_INTERVAL_SECONDS=2

NEW_BUNDLE="${1:?usage: remote-deploy.sh <new-bundle-tar-gz-path>}"

if [[ ! -f "${NEW_BUNDLE}" ]]; then
    echo "New bundle not found at ${NEW_BUNDLE}" >&2
    exit 1
fi

if [[ ! -d "${APP_DIR}" || ! -w "${APP_DIR}" ]]; then
    echo "${APP_DIR} must already exist and be writable by this user — provisioning step was skipped for this node." >&2
    exit 1
fi

# Always the SAME fixed path (not a fresh temp dir per deploy) so that
# the sudoers rule for apply-config.sh can pin its two arguments exactly
# instead of using a wildcard.
rm -rf "${INCOMING_DIR}"
mkdir -p "${INCOMING_DIR}"
tar xzf "${NEW_BUNDLE}" -C "${INCOMING_DIR}"

NEW_WAR="${INCOMING_DIR}/app.war"
NEW_UNIT="${INCOMING_DIR}/architecture-template.service"
NEW_SUDOERS="${INCOMING_DIR}/architecture-template-sudoers"
for f in "${NEW_WAR}" "${NEW_UNIT}" "${NEW_SUDOERS}"; do
    if [[ ! -f "${f}" ]]; then
        echo "Bundle is missing expected file: ${f}" >&2
        exit 1
    fi
done

if [[ -f "${APP_WAR}" ]]; then
    cp -f "${APP_WAR}" "${BACKUP_WAR}"
fi
cp -f "${NEW_WAR}" "${APP_WAR}"

sudo /opt/architecture-template/bin/apply-config.sh "${NEW_UNIT}" "${NEW_SUDOERS}"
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
