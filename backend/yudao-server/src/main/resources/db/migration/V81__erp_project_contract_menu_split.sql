-- =============================================================================
-- V81: 项目管理拆分「项目台账」与「项目合同」平级菜单，项目仓按钮归口「仓库信息」
--
-- 1. 在「项目管理」（parent_id = 31000）下新增页面菜单 31003「项目合同」；
-- 2. 将合同按钮权限 31105–31108（erp:contract:query/create/update/delete）迁至 31003；
-- 3. 将项目仓按钮权限 31112–31114（erp:project-warehouse:query/create/delete）迁至 618（仓库信息）；
-- 4. 幂等将 31003 授予当前持有 31105 或 31001 的有效角色；
-- 5. 重置 system_menu_seq 与 system_role_menu_seq 序列。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 新增「项目合同」菜单 31003（挂在项目管理 31000 下）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31003, '项目合同', '', 2, 1, 31000, 'contract', 'ep:tickets',
        'erp/construction/contract/index', 'ErpConstructionContract', 0, true, true, false,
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
-- 2. 迁移合同按钮权限 31105–31108 至 31003（项目合同）
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET parent_id   = 31003,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id IN (31105, 31106, 31107, 31108)
  AND parent_id <> 31003
  AND EXISTS (SELECT 1 FROM system_menu p WHERE p.id = 31003 AND p.deleted = 0);

-- ---------------------------------------------------------------------------
-- 3. 迁移项目仓按钮权限 31112–31114 至 618（仓库信息）
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET parent_id   = 618,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id IN (31112, 31113, 31114)
  AND parent_id <> 618
  AND EXISTS (SELECT 1 FROM system_menu p WHERE p.id = 618 AND p.deleted = 0);

-- ---------------------------------------------------------------------------
-- 4. 幂等将 31003 授予当前持有 31105 或 31001 的有效角色
-- ---------------------------------------------------------------------------
WITH target_grants AS (
    SELECT DISTINCT rm.role_id, 31003::bigint AS menu_id
    FROM system_role_menu rm
    INNER JOIN system_role sr ON sr.id = rm.role_id AND sr.deleted = 0
    WHERE rm.deleted = 0
      AND rm.menu_id IN (31105, 31001)
      AND EXISTS (SELECT 1 FROM system_menu m WHERE m.id = 31003 AND m.deleted = 0)
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu existing
        WHERE existing.role_id = rm.role_id
          AND existing.menu_id = 31003
          AND existing.deleted = 0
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
-- 5. 重置相关 PostgreSQL 序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31003), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
