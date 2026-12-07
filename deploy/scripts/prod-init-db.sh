#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"
ENV_FILE="${REPO_DIR}/.local/prod/workbench.env"
INIT_SVC="/home/marcus/project/infra-prod/scripts/init-service.sh"

if [ ! -f "${ENV_FILE}" ]; then
  echo "Missing ${ENV_FILE}" >&2
  exit 1
fi

if [ ! -x "${INIT_SVC}" ]; then
  echo "Missing or non-executable ${INIT_SVC}" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
source "${ENV_FILE}"
set +a

"${INIT_SVC}" \
  "${DB_NAME}" \
  "${DB_USERNAME}" \
  "${DB_PASSWORD}" \
  "${MINIO_BUCKET}" \
  "${MINIO_ACCESS_KEY}" \
  "${MINIO_SECRET_KEY}"

# 检查库是否为空（尚未导入官方基线表）
TABLE_EXISTS="$(docker exec -e PGPASSWORD="${DB_PASSWORD}" prod-postgres \
  psql -U "${DB_USERNAME}" -d "${DB_NAME}" -tAc \
  "SELECT 1 FROM information_schema.tables WHERE table_schema='public' AND table_name='system_users';")"

if [ "${TABLE_EXISTS}" != "1" ]; then
  echo "[init-db] Empty database '${DB_NAME}' detected; importing official PostgreSQL baseline as '${DB_USERNAME}'..."
  docker exec -i -e PGPASSWORD="${DB_PASSWORD}" prod-postgres \
    psql -U "${DB_USERNAME}" -d "${DB_NAME}" -v ON_ERROR_STOP=1 \
    < "${REPO_DIR}/backend/sql/postgresql/ruoyi-vue-pro.sql"
  docker exec -i -e PGPASSWORD="${DB_PASSWORD}" prod-postgres \
    psql -U "${DB_USERNAME}" -d "${DB_NAME}" -v ON_ERROR_STOP=1 \
    < "${REPO_DIR}/backend/sql/postgresql/quartz.sql"
  echo "[init-db] Baseline SQL imported successfully."
else
  echo "[init-db] Table 'system_users' already exists in '${DB_NAME}'; skipping baseline SQL import."
fi
