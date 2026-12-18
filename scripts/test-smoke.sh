#!/usr/bin/env bash
set -euo pipefail

if (( $# > 1 )); then
  echo "Usage: scripts/test-smoke.sh [path-to-existing-release.zip]" >&2
  exit 2
fi

root="$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)"

if (( $# == 1 )); then
  exec "$root/smoke/run" "$1"
fi

cd -- "$root"
sbt 'Universal / packageBin'
exec "$root/smoke/run" "$root/target/universal/octopus-converter.zip"
