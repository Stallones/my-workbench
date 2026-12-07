#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"
ENV_FILE="${REPO_DIR}/.local/prod/workbench.env"

if [ ! -f "${ENV_FILE}" ]; then
  echo "Missing ${ENV_FILE}" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
source "${ENV_FILE}"
set +a

CONFIG_JSON="$(printf '{"@class":"cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig","endpoint":"http://prod-minio:9000","domain":"http://127.0.0.1:29000/%s","bucket":"%s","accessKey":"%s","accessSecret":"%s","enablePathStyleAccess":true,"enablePublicAccess":false,"region":"us-east-1"}' \
  "${MINIO_BUCKET}" "${MINIO_BUCKET}" "${MINIO_ACCESS_KEY}" "${MINIO_SECRET_KEY}")"

docker exec -i -e PGPASSWORD="${DB_PASSWORD}" prod-postgres \
  psql -U "${DB_USERNAME}" -d "${DB_NAME}" -v ON_ERROR_STOP=1 -v cfg_json="${CONFIG_JSON}" <<'SQL'
BEGIN;

UPDATE infra_file_config
SET master = FALSE,
    updater = 'prod-init',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND name <> 'prod-minio' AND master = TRUE;

UPDATE infra_file_config
SET storage = 20,
    remark = '生产 MinIO 隔离桶',
    master = TRUE,
    config = :'cfg_json',
    updater = 'prod-init',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0 AND name = 'prod-minio';

INSERT INTO infra_file_config (id, name, storage, remark, master, config, creator, create_time, updater, update_time, deleted)
SELECT
  nextval('infra_file_config_seq'),
  'prod-minio',
  20,
  '生产 MinIO 隔离桶',
  TRUE,
  :'cfg_json',
  'prod-init',
  CURRENT_TIMESTAMP,
  'prod-init',
  CURRENT_TIMESTAMP,
  0
WHERE NOT EXISTS (
  SELECT 1 FROM infra_file_config WHERE deleted = 0 AND name = 'prod-minio'
);

COMMIT;
SQL

if docker ps --format '{{.Names}}' | grep -qx 'prod-workbench-redis'; then
  docker exec -e REDISCLI_AUTH="${REDIS_PASSWORD}" prod-workbench-redis \
    sh -c "redis-cli --scan --pattern 'file_config*' | xargs -r redis-cli del >/dev/null" || true
fi

echo "[seed-minio] infra_file_config 'prod-minio' set as master."
