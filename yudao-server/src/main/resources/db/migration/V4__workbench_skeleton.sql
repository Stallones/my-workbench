-- =============================================================================
-- V4: 工作台空白骨架（菜单 + 授权）
-- =============================================================================
-- 依据：docs/plan.md §3.3；docs/decision-log.md D-006 / D-009；P-03（菜单 30000 段）。
-- 说明：
--   * 根菜单 30000（/workbench，type=1）+ 页面 30001（index，component workbench/index）。
--   * component 必须命中 frontend/apps/web-antd/src/views/workbench/index.vue，
--     否则前端回退 404 并打印 route component is invalid。
--   * 授权 role 1 与 role 300 各 2 条，id 取 13400/13500 段（13000-13339 已被 V2 占用）。
--   * 可重复执行：菜单 ON CONFLICT (id) DO NOTHING；授权按 (role_id, menu_id) 判重。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 菜单
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (30000, '工作台', '', 1, 1, 0, '/workbench', 'ep:home-filled',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (30001, '工作台', '', 2, 0, 30000, 'index', 'ep:home-filled',
        'workbench/index', 'Workbench', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 授权：role 1（super_admin）与 role 300（erp）
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 13400, 1, 30000, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu WHERE role_id = 1 AND menu_id = 30000
);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 13401, 1, 30001, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu WHERE role_id = 1 AND menu_id = 30001
);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 13500, 300, 30000, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu WHERE role_id = 300 AND menu_id = 30000
);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 13501, 300, 30001, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu WHERE role_id = 300 AND menu_id = 30001
);
