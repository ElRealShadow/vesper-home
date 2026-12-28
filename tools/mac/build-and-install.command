#!/bin/bash
# Builds VesperHome.apk from launcher/, copies it to tools/windows/VesperHome.apk,
# and installs it on the Shield via tools/mac/install-vesper.command (with backups and safe a11y merging).
set -e
M="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$M/.." && pwd)"   # tools/
REPO="$(cd "$ROOT/.." && pwd)"

echo "Building VesperHome.apk…"
"$REPO/launcher/build.sh"
cp "$REPO/launcher/build/VesperHome.apk" "$ROOT/windows/VesperHome.apk"

exec "$M/install-vesper.command" "$ROOT/windows/VesperHome.apk"
