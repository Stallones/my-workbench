-- =============================================================================
-- 本地开发：固定 id=4（数据库存储）为唯一主文件存储器
-- 背景：本地没有 MinIO / 云 OSS，主配置若指向不可用的存储器，合同附件上传会失败。
-- 说明：可重复执行；执行后需重启后端，FileConfigServiceImpl 的本地缓存才会刷新。
-- =============================================================================

BEGIN;

-- 1. 先将其它存储器全部降级，避免存在多个 master
UPDATE infra_file_config
SET master = false,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id <> 4
  AND master = true;

-- 2. 确保 id=4 使用数据库存储、可用且为唯一 master
INSERT INTO infra_file_config
(id, name, storage, remark, master, config, creator, create_time, updater, update_time, deleted)
VALUES (
  4,
  '数据库存储（本地）',
  1,
  '本地开发：文件内容存数据库，域名 http://127.0.0.1:48080',
  true,
  $json${"@class":"cn.iocoder.yudao.module.infra.framework.file.core.client.db.DBFileClientConfig","domain":"http://127.0.0.1:48080"}$json$,
  'flyway',
  CURRENT_TIMESTAMP,
  'flyway',
  CURRENT_TIMESTAMP,
  0
)
ON CONFLICT (id) DO UPDATE
SET storage = 1,
    master = true,
    config = EXCLUDED.config,
    deleted = 0,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP;

-- 3. 校验：有且仅有 id=4 一个 master
DO $$
DECLARE
  master_count integer;
BEGIN
  SELECT count(*) INTO master_count FROM infra_file_config WHERE master = true;
  IF master_count <> 1 THEN
    RAISE EXCEPTION 'infra_file_config master 数量应为 1，实际为 %', master_count;
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM infra_file_config WHERE id = 4 AND master = true AND deleted = 0
  ) THEN
    RAISE EXCEPTION 'id=4 未成为可用的主文件存储器';
  END IF;
END $$;

COMMIT;
