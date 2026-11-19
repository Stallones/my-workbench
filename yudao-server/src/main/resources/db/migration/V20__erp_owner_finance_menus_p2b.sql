-- =============================================================================
-- V20: erp 甲方财务菜单与授权（P2b）
-- 依据：docs/local-business-p2-plan.md §5.1 / §5.2 / §5.3；V18 表结构。
-- 说明：
--   * 新增页面菜单 31043 甲方收款、31045 付款计划、31046 甲方对账、31047 应收账龄，
--     均挂在目录 31040（甲方结算）下；不重复插入 P2a 菜单；
--   * 新增按钮 31316-31322（收款）、31324-31328（质保金释放/调整）、
--     31330-31334（付款计划）、31335-31340（对账）、31341（账龄）；
--   * 本批共 28 条菜单（4 页面 + 24 按钮）；
--   * component 路径必须与前端 views/erp/construction/finance/<page>/index.vue 一致；
--   * role 1（super_admin）与 role 300（erp）各授权 28 条，
--     system_role_menu ID：role 1 14323-14350，role 300 14423-14450；
--   * 可重复执行：菜单 ON CONFLICT (id) DO NOTHING；授权 WHERE NOT EXISTS 判重；
--   * 结尾 setval system_menu_seq / system_role_menu_seq。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 页面菜单（31043 / 31045 / 31046 / 31047）
-- ---------------------------------------------------------------------------

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31043, '甲方收款', '', 2, 3, 31040, 'owner-receipt', 'ep:wallet',
        'erp/construction/finance/owner-receipt/index', 'ErpConstructionFinanceOwnerReceipt', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31045, '付款计划', '', 2, 5, 31040, 'payment-plan', 'ep:calendar',
        'erp/construction/finance/payment-plan/index', 'ErpConstructionFinancePaymentPlan', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31046, '甲方对账', '', 2, 6, 31040, 'reconciliation', 'ep:files',
        'erp/construction/finance/reconciliation/index', 'ErpConstructionFinanceReconciliation', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31047, '应收账龄', '', 2, 7, 31040, 'receivable-aging', 'ep:data-line',
        'erp/construction/finance/receivable-aging/index', 'ErpConstructionFinanceReceivableAging', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 按钮（31316-31322 / 31324-31328 / 31330-31334 / 31335-31340 / 31341）
-- ---------------------------------------------------------------------------

-- 甲方收款 31043：31316-31322
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31316, '收款查询', 'erp:owner-receipt:query', 3, 1, 31043, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31317, '收款新增', 'erp:owner-receipt:create', 3, 2, 31043, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31318, '收款修改', 'erp:owner-receipt:update', 3, 3, 31043, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31319, '收款删除', 'erp:owner-receipt:delete', 3, 4, 31043, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31320, '收款过账', 'erp:owner-receipt:post', 3, 5, 31043, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31321, '收款作废', 'erp:owner-receipt:void', 3, 6, 31043, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31322, '收款核销', 'erp:owner-receipt:allocate', 3, 7, 31043, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 质保金 31044：31324-31328（31323 查询、31329 比率维护已在 V19）
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31324, '质保金新增', 'erp:retention:create', 3, 3, 31044, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31325, '质保金修改', 'erp:retention:update', 3, 4, 31044, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31326, '质保金删除', 'erp:retention:delete', 3, 5, 31044, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31327, '质保金审批', 'erp:retention:approve', 3, 6, 31044, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31328, '质保金作废', 'erp:retention:void', 3, 7, 31044, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 付款计划 31045：31330-31334
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31330, '计划查询', 'erp:payment-plan:query', 3, 1, 31045, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31331, '计划新增', 'erp:payment-plan:create', 3, 2, 31045, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31332, '计划修改', 'erp:payment-plan:update', 3, 3, 31045, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31333, '计划删除', 'erp:payment-plan:delete', 3, 4, 31045, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31334, '计划生成应收', 'erp:payment-plan:generate', 3, 5, 31045, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 甲方对账 31046：31335-31340
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31335, '对账查询', 'erp:reconciliation:query', 3, 1, 31046, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31336, '对账新增', 'erp:reconciliation:create', 3, 2, 31046, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31337, '对账修改', 'erp:reconciliation:update', 3, 3, 31046, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31338, '对账删除', 'erp:reconciliation:delete', 3, 4, 31046, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31339, '对账确认', 'erp:reconciliation:confirm', 3, 5, 31046, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31340, '对账作废', 'erp:reconciliation:void', 3, 6, 31046, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 应收账龄 31047：31341
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31341, '账龄查询', 'erp:receivable-aging:query', 3, 1, 31047, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 3. 授权：role 1（super_admin），ID 14323-14350，共 28 条
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 1, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES

    (14323, 31043),
    (14324, 31045),
    (14325, 31046),
    (14326, 31047),
    (14327, 31316),
    (14328, 31317),
    (14329, 31318),
    (14330, 31319),
    (14331, 31320),
    (14332, 31321),
    (14333, 31322),
    (14334, 31324),
    (14335, 31325),
    (14336, 31326),
    (14337, 31327),
    (14338, 31328),
    (14339, 31330),
    (14340, 31331),
    (14341, 31332),
    (14342, 31333),
    (14343, 31334),
    (14344, 31335),
    (14345, 31336),
    (14346, 31337),
    (14347, 31338),
    (14348, 31339),
    (14349, 31340),
    (14350, 31341)

) AS v(id, menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = v.menu_id
);

-- ---------------------------------------------------------------------------
-- 4. 授权：role 300（erp），ID 14423-14450，共 28 条
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 300, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES

    (14423, 31043),
    (14424, 31045),
    (14425, 31046),
    (14426, 31047),
    (14427, 31316),
    (14428, 31317),
    (14429, 31318),
    (14430, 31319),
    (14431, 31320),
    (14432, 31321),
    (14433, 31322),
    (14434, 31324),
    (14435, 31325),
    (14436, 31326),
    (14437, 31327),
    (14438, 31328),
    (14439, 31330),
    (14440, 31331),
    (14441, 31332),
    (14442, 31333),
    (14443, 31334),
    (14444, 31335),
    (14445, 31336),
    (14446, 31337),
    (14447, 31338),
    (14448, 31339),
    (14449, 31340),
    (14450, 31341)

) AS v(id, menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 300 AND rm.menu_id = v.menu_id
);

-- ---------------------------------------------------------------------------
-- 5. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
