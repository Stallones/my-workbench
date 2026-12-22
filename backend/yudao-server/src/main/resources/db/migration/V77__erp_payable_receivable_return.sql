-- =============================================================================
-- V77: 应付退回（erp:payable:return）与应收退回（erp:receivable:return）按钮权限
--
-- 1. 在「应付管理」（parent_id = 31651）下新增按钮 31754「应付退回」；
-- 2. 在「应收管理」（parent_id = 31650）下新增按钮 31755「应收退回」；
-- 3. 授权范围：
--    - 31754 授予持有 erp:payment:create 的活跃角色及 super_admin/tenant_admin（显式排除 ai_operator）；
--    - 31755 授予持有 erp:owner-receipt:create 的活跃角色及 super_admin/tenant_admin（显式排除 ai_operator）；
-- 4. 重置 system_menu_seq 与 system_role_menu_seq 序列。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 按钮权限：31754 / 31755
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31754, '应付退回', 'erp:payable:return', 3, 2, 31651, '', '',
   NULL, NULL, 0, true, true, true,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31755, '应收退回', 'erp:receivable:return', 3, 6, 31650, '', '',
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
-- 2. 幂等授权（显式排除 AI 操作员角色）
-- ---------------------------------------------------------------------------
WITH target_grants AS (
    SELECT DISTINCT r.id AS role_id, 31754::bigint AS menu_id
    FROM system_role r
    WHERE r.deleted = 0
      AND r.id <> 301
      AND r.code <> 'ai_operator'
      AND (
          r.id IN (1, 111)
          OR EXISTS (
              SELECT 1
              FROM system_role_menu rm
              JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = 0
              WHERE rm.role_id = r.id
                AND rm.deleted = 0
                AND m.permission = 'erp:payment:create'
          )
      )
      AND NOT EXISTS (
          SELECT 1 FROM system_role_menu existing
          WHERE existing.role_id = r.id AND existing.menu_id = 31754 AND existing.deleted = 0
      )
    UNION ALL
    SELECT DISTINCT r.id AS role_id, 31755::bigint AS menu_id
    FROM system_role r
    WHERE r.deleted = 0
      AND r.id <> 301
      AND r.code <> 'ai_operator'
      AND (
          r.id IN (1, 111)
          OR EXISTS (
              SELECT 1
              FROM system_role_menu rm
              JOIN system_menu m ON m.id = rm.menu_id AND m.deleted = 0
              WHERE rm.role_id = r.id
                AND rm.deleted = 0
                AND m.permission = 'erp:owner-receipt:create'
          )
      )
      AND NOT EXISTS (
          SELECT 1 FROM system_role_menu existing
          WHERE existing.role_id = r.id AND existing.menu_id = 31755 AND existing.deleted = 0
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
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31755), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
