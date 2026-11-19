-- =============================================================================
-- V19: erp 甲方财务菜单与授权（P2a）
-- 依据：docs/local-business-p2-plan.md §5.1 / §5.2 / §5.3；V18 表结构与字典。
-- 说明：
--   * 目录 31040（甲方结算，挂在 ERP 根 597 下）+ 页面 31041 月度计量、
--     31042 应收台账、31044 质保金；31002 BOQ 清单挂在 31000 项目管理下；
--   * 按钮 31300-31315、31323、31329，严格按 §5.1 权限串；
--   * 本批不插 31043/31045/31046/31047 及 P2b 按钮，避免页面 404；
--   * component 路径必须与前端 views/erp/construction/finance/<page>/index.vue 一致；
--   * role 1（super_admin）与 role 300（erp）各授权 23 条，
--     system_role_menu ID：role 1 14300-14322，role 300 14400-14422；
--   * 可重复执行：菜单 ON CONFLICT (id) DO NOTHING；授权 WHERE NOT EXISTS 判重；
--   * 结尾 setval system_menu_seq / system_role_menu_seq。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 目录与页面菜单（31002 / 31040-31042 / 31044）
-- ---------------------------------------------------------------------------

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31002, 'BOQ 清单', '', 2, 1, 31000, 'boq', 'ep:list',
        'erp/construction/finance/boq/index', 'ErpConstructionFinanceBoq', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31040, '甲方结算', '', 1, 40, 597, 'owner-settle', 'ep:money',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31041, '月度计量', '', 2, 1, 31040, 'measurement', 'ep:document',
        'erp/construction/finance/measurement/index', 'ErpConstructionFinanceMeasurement', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31042, '应收台账', '', 2, 2, 31040, 'receivable', 'ep:tickets',
        'erp/construction/finance/receivable/index', 'ErpConstructionFinanceReceivable', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31044, '质保金', '', 2, 4, 31040, 'retention', 'ep:lock',
        'erp/construction/finance/retention/index', 'ErpConstructionFinanceRetention', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 按钮（31300-31315 / 31323 / 31329）
-- ---------------------------------------------------------------------------

-- BOQ 清单 31002：31300-31303
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31300, 'BOQ 查询', 'erp:boq:query', 3, 1, 31002, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31301, 'BOQ 新增', 'erp:boq:create', 3, 2, 31002, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31302, 'BOQ 修改', 'erp:boq:update', 3, 3, 31002, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31303, 'BOQ 删除', 'erp:boq:delete', 3, 4, 31002, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 月度计量 31041：31304-31310
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31304, '计量查询', 'erp:measurement:query', 3, 1, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31305, '计量新增', 'erp:measurement:create', 3, 2, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31306, '计量修改', 'erp:measurement:update', 3, 3, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31307, '计量删除', 'erp:measurement:delete', 3, 4, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31308, '计量提交', 'erp:measurement:submit', 3, 5, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31309, '计量审定', 'erp:measurement:approve', 3, 6, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31310, '计量作废', 'erp:measurement:void', 3, 7, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 应收台账 31042：31311-31315
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31311, '应收查询', 'erp:receivable:query', 3, 1, 31042, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31312, '应收新增', 'erp:receivable:create', 3, 2, 31042, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31313, '应收修改', 'erp:receivable:update', 3, 3, 31042, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31314, '应收删除', 'erp:receivable:delete', 3, 4, 31042, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31315, '应收作废', 'erp:receivable:void', 3, 5, 31042, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 质保金 31044：31323 查询 / 31329 当月比率维护
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31323, '质保金查询', 'erp:retention:query', 3, 1, 31044, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31329, '当月比率维护', 'erp:retention:rate-update', 3, 2, 31044, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 3. 授权：role 1（super_admin），ID 14300-14322
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 1, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES

    (14300, 31002),
    (14301, 31040),
    (14302, 31041),
    (14303, 31042),
    (14304, 31044),
    (14305, 31300),
    (14306, 31301),
    (14307, 31302),
    (14308, 31303),
    (14309, 31304),
    (14310, 31305),
    (14311, 31306),
    (14312, 31307),
    (14313, 31308),
    (14314, 31309),
    (14315, 31310),
    (14316, 31311),
    (14317, 31312),
    (14318, 31313),
    (14319, 31314),
    (14320, 31315),
    (14321, 31323),
    (14322, 31329)

) AS v(id, menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = v.menu_id
);

-- ---------------------------------------------------------------------------
-- 4. 授权：role 300（erp），ID 14400-14422
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 300, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES

    (14400, 31002),
    (14401, 31040),
    (14402, 31041),
    (14403, 31042),
    (14404, 31044),
    (14405, 31300),
    (14406, 31301),
    (14407, 31302),
    (14408, 31303),
    (14409, 31304),
    (14410, 31305),
    (14411, 31306),
    (14412, 31307),
    (14413, 31308),
    (14414, 31309),
    (14415, 31310),
    (14416, 31311),
    (14417, 31312),
    (14418, 31313),
    (14419, 31314),
    (14420, 31315),
    (14421, 31323),
    (14422, 31329)

) AS v(id, menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 300 AND rm.menu_id = v.menu_id
);

-- ---------------------------------------------------------------------------
-- 5. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
