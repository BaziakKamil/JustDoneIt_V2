#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../../.." && pwd)"
OUTPUT_DIR="${MAESTRO_OUTPUT_DIR:-${REPO_ROOT}/clients/build/reports/maestro}"
DEMO_PASSWORD="${DEMO_PASSWORD:-asdf123!@#}"

if ! command -v maestro >/dev/null 2>&1; then
  echo "Error: maestro CLI is not installed or not on PATH." >&2
  echo "Install on macOS: brew tap mobile-dev-inc/tap && brew install mobile-dev-inc/tap/maestro" >&2
  exit 1
fi

mkdir -p "${OUTPUT_DIR}/debug"

DEVICE_ARGS=()
if [ -n "${ANDROID_SERIAL:-}" ]; then
  DEVICE_ARGS=(--device "${ANDROID_SERIAL}")
fi

MAESTRO_CLI_NO_ANALYTICS=1 MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED=true maestro test \
  ${DEVICE_ARGS[@]+"${DEVICE_ARGS[@]}"} \
  --env "DEMO_PASSWORD=${DEMO_PASSWORD}" \
  --format junit \
  --output "${OUTPUT_DIR}/maestro-junit.xml" \
  --debug-output "${OUTPUT_DIR}/debug" \
  "${SCRIPT_DIR}"
