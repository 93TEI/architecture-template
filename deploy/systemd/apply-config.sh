#!/usr/bin/env bash
# Runs AS ROOT (via the fixed-argument sudo rule in
# architecture-template-sudoers — never run directly by the app user
# without sudo, and never with arbitrary arguments: the sudoers rule
# whitelists this exact two-argument form only, so this script does not
# need to re-validate who is calling it or re-parse free-form input).
#
# Installed once at first boot by Terraform's init-was.sh.tftpl (same
# file(), single-source-of-truth pattern already used for the systemd
# unit/sudoers files themselves). After that, it is never re-copied by a
# deploy — only its two arguments (the new unit file / new sudoers file)
# change on every deploy, which is the whole point: this one root-owned
# script is the fixed, narrow privilege boundary that the app user's
# every-deploy bundle swap goes through, instead of granting the app
# user broad `cp`/`visudo` sudo rights directly.
#
# Usage: apply-config.sh <new-unit-file> <new-sudoers-file>
set -euo pipefail

UNIT_PATH="/etc/systemd/system/architecture-template.service"
SUDOERS_PATH="/etc/sudoers.d/architecture-template"

NEW_UNIT="${1:?usage: apply-config.sh <new-unit-file> <new-sudoers-file>}"
NEW_SUDOERS="${2:?usage: apply-config.sh <new-unit-file> <new-sudoers-file>}"

# Validate the incoming sudoers file BEFORE it ever touches
# /etc/sudoers.d — a syntactically broken sudoers file would otherwise
# break sudo itself (including the very rule that let this script run),
# locking out any further automated fix.
visudo -cf "${NEW_SUDOERS}"

unit_changed=false
if ! cmp -s "${NEW_UNIT}" "${UNIT_PATH}" 2>/dev/null; then
    install -m 0644 "${NEW_UNIT}" "${UNIT_PATH}"
    unit_changed=true
fi

if ! cmp -s "${NEW_SUDOERS}" "${SUDOERS_PATH}" 2>/dev/null; then
    install -m 0440 "${NEW_SUDOERS}" "${SUDOERS_PATH}"
fi

# Only reload systemd's unit cache if the unit file itself actually
# changed — an unconditional daemon-reload on every single deploy is
# harmless but unnecessary.
if [[ "${unit_changed}" == true ]]; then
    systemctl daemon-reload
fi
