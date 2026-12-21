-- =============================================================================
-- V75: 分层数据备份与同步菜单及按钮权限（仅授予 super_admin）
--
-- 1. 在「AI 管理」（parent_id = 31700）下新增菜单 31704「数据备份」；
-- 2. 新增按钮权限：31750（备份查询）、31751（备份配置）、31752（触发备份）、31753（刷新开发库）；
-- 3. 严格最小权限：仅幂等授予角色 1（super_admin），不授予普通业务角色或 AI 网关角色；
-- 4. 重置 system_menu_seq 与 system_role_menu_seq 序列。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 菜单与按钮：31704 / 31750–31753
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31704, '数据备份', 'erp:backup:query', 2, 4, 31700, 'backup', 'ep:cloudy',
   'erp/ai/backup/index', 'ErpAiBackup', 0, true, true, false,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31750, '备份查询', 'erp:backup:query', 3, 1, 31704, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31751, '备份配置', 'erp:backup:config', 3, 2, 31704, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31752, '触发备份', 'erp:backup:run', 3, 3, 31704, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31753, '刷新开发库', 'erp:backup:refresh-dev', 3, 4, 31704, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO UPDATE
SET name           = EXCLUDED.name,
    permission     = EXCLUDED.permission,
    type           = EXCLUDED.type,
    sort           = EXCLUDED.sort,
    parent_id      = EXCLUDED.parent_id,
    path           = EXCLUDED.path,
    icon           = EXCLUDED.icon,
    component      = EXCLUDED.component,
    component_name = EXCLUDED.component_name,
    status         = 0,
    visible        = EXCLUDED.visible,
    keep_alive     = EXCLUDED.keep_alive,
    always_show    = EXCLUDED.always_show,
    deleted        = 0,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP;

-- ---------------------------------------------------------------------------
-- 2. 仅授予角色 1（super_admin）
-- ---------------------------------------------------------------------------
WITH target_grants AS (
    SELECT r.role_id, m.id AS menu_id
    FROM (VALUES (1::bigint)) AS r(role_id)
    CROSS JOIN system_menu m
    WHERE m.id IN (31704, 31750, 31751, 31752, 31753)
      AND m.deleted = 0
      AND EXISTS (SELECT 1 FROM system_role sr WHERE sr.id = r.role_id AND sr.deleted = 0)
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = r.role_id AND rm.menu_id = m.id AND rm.deleted = 0
      )
),
ordered_grants AS (
    SELECT role_id, menu_id, ROW_NUMBER() OVER (ORDER BY role_id, menu_id) AS seq
    FROM target_grants
),
id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + ordered_grants.seq,
       ordered_grants.role_id,
       ordered_grants.menu_id,
       'flyway',
       CURRENT_TIMESTAMP,
       'flyway',
       CURRENT_TIMESTAMP,
       0,
       1
FROM ordered_grants
CROSS JOIN id_base;

-- ---------------------------------------------------------------------------
-- 3. 重置相关 PostgreSQL 序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31753), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
