#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"
ENV_FILE="${REPO_DIR}/.local/prod/workbench.env"
COMPOSE_FILE="${REPO_DIR}/deploy/docker-compose.prod.yaml"

if [ ! -f "${ENV_FILE}" ]; then
  echo "Missing ${ENV_FILE}" >&2
  exit 1
fi

echo "[1/3] Building backend JAR (JDK target 17)..."
cd "${REPO_DIR}/backend"
mvn -pl yudao-server -am -Dmaven.test.skip=true -Dmaven.compiler.release=17 package

echo "[2/3] Building frontend production bundle (@vben/web-antd)..."
cd "${REPO_DIR}/frontend"
pnpm --filter @vben/web-antd build

echo "[3/3] Rebuilding and starting prod-workbench containers..."
TMP_DCFG="$(mktemp -d)"
trap 'rm -rf "${TMP_DCFG}"' EXIT
DOCKER_CONFIG="${TMP_DCFG}" docker compose --env-file "${ENV_FILE}" -f "${COMPOSE_FILE}" up -d --build --wait

echo "[deploy] prod-workbench deployed successfully."
