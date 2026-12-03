#!/usr/bin/env bash
# Simple installer attached to each L11 release: install Settings+ L11 on your projector, no build.
#   bash install-l11.sh <projector IP>[:port] [--alpha]
# It downloads this release's scripts, then runs settingsplus.sh --l11 (finds the ADB port, checks model and firmware,
# downloads the signed APK of the channel, verifies size / SHA-256 / signing key, installs it next to the original
# settings app, grants every permission including "install unknown apps" for in-app updates). Needs adb, curl, tar.
set -euo pipefail
REPO="@REPO@"; TAG="@TAG@"
case "$REPO" in @*) echo "Use the copy attached to a release, or run ./settingsplus.sh <IP> --l11 from a clone." >&2; exit 2;; esac
[ $# -ge 1 ] || { sed -n 2,3p "$0"; exit 2; }
D="$(mktemp -d)"; trap 'rm -rf "$D"' EXIT
curl -fsSL --proto '=https' "https://github.com/$REPO/archive/refs/tags/$TAG.tar.gz" | tar -xz -C "$D" --strip-components=1
SETTINGSPLUS_REPO="$REPO" SETTINGSPLUS_BACKUPS="$PWD/backups" "$D/settingsplus.sh" "$@" --l11
