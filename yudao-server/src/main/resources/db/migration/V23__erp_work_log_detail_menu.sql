-- =============================================================================
-- V23: erp 工单详情菜单（只读）
-- 说明：
--   * 只读页面：仅新增页面菜单 31018「工单详情」（type=2），挂在目录 31010
--     （劳务管理）下；不新增按钮权限，查询权限复用 erp:work-log:query；
--   * 页面：path=work-log-detail，icon=ep:document，
--     component=erp/construction/labor/work-log-detail/index，
--     component_name=ErpConstructionLaborWorkLogDetail；
--   * 排序调整：为让只读「工单详情」紧邻「每日签到」，按 id 重排劳务管理下
--     页面顺序为 31011=1、31013=2、31014=3、31018=4、31012=5、31015=6、
--     31016=7、31017=8；只改 sort，不改名称、父级与组件
--     （31013/31014 的名称沿用 V21，不做改动）；
--   * role 1（super_admin）与 role 300（erp）各授权 1 条，
--     system_role_menu ID 分别为 14451、14452；
--   * 可重复执行：菜单 ON CONFLICT (id) DO NOTHING；排序 UPDATE 仅在该行
--     sort 不同时执行；授权 WHERE NOT EXISTS 按 role_id + menu_id 判重；
--   * 结尾 setval system_menu_seq / system_role_menu_seq。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 页面菜单：31018 工单详情
-- ---------------------------------------------------------------------------

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31018, '工单详情', '', 2, 4, 31010, 'work-log-detail', 'ep:document',
        'erp/construction/labor/work-log-detail/index', 'ErpConstructionLaborWorkLogDetail',
        0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 排序调整（按 id，可重复执行）
--    最终顺序：工人档案 / 工种管理 / 每日签到 / 工单详情 / 班组管理 /
--              月工资 / 借支台账 / 工人车船杂费
-- ---------------------------------------------------------------------------

UPDATE system_menu
SET sort = 1, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31011 AND sort <> 1;

UPDATE system_menu
SET sort = 2, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31013 AND sort <> 2;

UPDATE system_menu
SET sort = 3, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31014 AND sort <> 3;

UPDATE system_menu
SET sort = 4, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31018 AND sort <> 4;

UPDATE system_menu
SET sort = 5, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31012 AND sort <> 5;

UPDATE system_menu
SET sort = 6, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31015 AND sort <> 6;

UPDATE system_menu
SET sort = 7, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31016 AND sort <> 7;

UPDATE system_menu
SET sort = 8, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31017 AND sort <> 8;

-- ---------------------------------------------------------------------------
-- 3. 授权：role 1（super_admin）14451；role 300（erp）14452
-- ---------------------------------------------------------------------------

INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 14451, 1, 31018, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = 31018
);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 14452, 300, 31018, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 300 AND rm.menu_id = 31018
);

-- ---------------------------------------------------------------------------
-- 4. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
