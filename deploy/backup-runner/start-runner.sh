#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
STATE_DIR="${BACKUP_RUNNER_STATE_DIR:-${REPO_ROOT}/.local/backup-runner}"
ENV_FILE="${STATE_DIR}/runner.env"

mkdir -p "${STATE_DIR}"
chmod 700 "${STATE_DIR}"

if [[ ! -f "${ENV_FILE}" ]]; then
  RAND_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
  umask 077
  cat > "${ENV_FILE}" <<EOF
# my-workbench Layered Backup & Sync Runner configuration (0600)
RUNNER_TOKEN=${RAND_TOKEN}
RUNNER_HOST=127.0.0.1
RUNNER_PORT=18990
RUNNER_ALLOWED_IPS=127.0.0.1,::1,172.16.0.0/12,192.168.0.0/16

# Source (READ-ONLY) - production stack
PROD_PG_CONTAINER=prod-postgres
PROD_PG_DB=my_workbench
PROD_MINIO_ENDPOINT=http://127.0.0.1:29000
PROD_MINIO_BUCKET=my-workbench
PROD_WORKBENCH_CONTAINER=prod-workbench-backend
PROD_AI_MEMORY_PATH=/data/ai-memory
PROD_INFRA_ENV_FILE=/home/marcus/project/infra-prod/.secrets/infra.env

# Target (WRITE) - local common stack mirror & dev
COMMON_PG_CONTAINER=postgresql
COMMON_MIRROR_DB=my_workbench_prod_mirror
COMMON_DEV_DB=my-workbench
COMMON_MINIO_CONTAINER=minio
COMMON_MINIO_ENDPOINT=http://127.0.0.1:9000
COMMON_MIRROR_BUCKET=my-workbench-prod-mirror
COMMON_DEV_BUCKET=my-workbench
COMMON_REDIS_CONTAINER=redis
COMMON_MINIO_ENV_FILE=${REPO_ROOT}/.local/common-stack-20261118/minio.env
EOF
  chmod 600 "${ENV_FILE}"
  echo "[backup-runner] Generated template config at ${ENV_FILE} (mode 0600)." >&2
  echo "[backup-runner] Please review paths/credentials before starting prod backups." >&2
fi

export BACKUP_RUNNER_STATE_DIR="${STATE_DIR}"
export PYTHONPATH="${SCRIPT_DIR}${PYTHONPATH:+:${PYTHONPATH}}"

exec python3 -m backup_runner
