#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
FIXTURES_DIR="${SCRIPT_DIR}/fixtures"

if [[ ! -d "${FIXTURES_DIR}" ]] || [[ -z "$(ls -A "${FIXTURES_DIR}" 2>/dev/null || true)" ]]; then
  python3 "${SCRIPT_DIR}/generate_fixtures.py"
fi

exec python3 "${SCRIPT_DIR}/server.py" "$@"
