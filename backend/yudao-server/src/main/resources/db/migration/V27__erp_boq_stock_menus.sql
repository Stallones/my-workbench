-- =============================================================================
-- V27: BOQ 单维库存菜单 / 权限 / 字典（D-026 v2.1）
-- 说明：
--   * 新增一级目录 31400「项目材料」，挂在 ERP 根 597，sort=15；
--   * 新增页面 31401-31405：项目库存 / 库存批次 / 甲供入库 / 消耗台账 / 甲供退回；
--   * 新增按钮 31410-31424（库存查询、对账、批次、甲供入库/退回增删改审）；
--   * 计量页 31041 新增按钮 31425「消耗维护」（erp:measurement:update-consumption）；
--   * 客户主数据 652 从销售管理 651 迁移到财务管理 31020，保留原按钮；
--   * 下线旧产品/销售/传统库存菜单（仅置 status=1 保留审计，不物理删除），
--     并清理对应 role_menu 授权；仓库信息 618 保留；
--   * 字典：740-745 类型，3300-3348 数据（货主/来源/批次状态/消耗状态/场景/流水类型）；
--   * 授权：role 1（super_admin）14463-14484；role 300（erp）14485-14506；
--   * 可重复执行：菜单/字典 ON CONFLICT (id) DO NOTHING；授权 WHERE NOT EXISTS；
--     下线 UPDATE 带 status<>1 条件；结尾推进 menu/role_menu/dict 序列。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 目录：31400 项目材料
-- ---------------------------------------------------------------------------

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31400, '项目材料', '', 1, 15, 597, 'material', 'ep:box',
        NULL, NULL,
        0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 页面菜单：31401-31405
-- ---------------------------------------------------------------------------

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31401, '项目库存', '', 2, 1, 31400, 'project-stock', 'ep:box',
        'erp/stock/project-stock/index', 'ErpStockProjectStock',
        0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31402, '库存批次', '', 2, 2, 31400, 'stock-batch', 'ep:files',
        'erp/stock/batch/index', 'ErpStockBatch',
        0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31403, '甲供入库', '', 2, 3, 31400, 'owner-supplied-in', 'ep:download',
        'erp/stock/owner-supplied-in/index', 'ErpStockOwnerSuppliedIn',
        0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31404, '消耗台账', '', 2, 4, 31400, 'consumption', 'ep:list',
        'erp/stock/consumption/index', 'ErpStockConsumption',
        0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31405, '甲供退回', '', 2, 5, 31400, 'owner-return', 'ep:upload',
        'erp/stock/owner-return/index', 'ErpStockOwnerReturn',
        0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 3. 按钮权限：31410-31425
-- ---------------------------------------------------------------------------

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31410, '库存查询', 'erp:stock:query', 3, 1, 31401, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31411, '库存对账', 'erp:stock:reconcile', 3, 2, 31401, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31412, '重建库存投影', 'erp:stock:reconcile', 3, 3, 31401, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31413, '批次查询', 'erp:stock:query', 3, 1, 31402, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31414, '甲供入库查询', 'erp:owner-supplied:query', 3, 1, 31403, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31415, '甲供入库新增', 'erp:owner-supplied:create', 3, 2, 31403, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31416, '甲供入库修改', 'erp:owner-supplied:update', 3, 3, 31403, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31417, '甲供入库审批', 'erp:owner-supplied:update-status', 3, 4, 31403, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31418, '甲供入库删除', 'erp:owner-supplied:delete', 3, 5, 31403, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31419, '消耗台账查询', 'erp:stock:query', 3, 1, 31404, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31420, '甲供退回查询', 'erp:owner-return:query', 3, 1, 31405, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31421, '甲供退回新增', 'erp:owner-return:create', 3, 2, 31405, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31422, '甲供退回修改', 'erp:owner-return:update', 3, 3, 31405, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31423, '甲供退回审批', 'erp:owner-return:update-status', 3, 4, 31405, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31424, '甲供退回删除', 'erp:owner-return:delete', 3, 5, 31405, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31425, '消耗维护', 'erp:measurement:update-consumption', 3, 12, 31041, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 4. 客户主数据迁移：652 从销售管理迁到 ERP 根；库存管理更名仓库管理
-- ---------------------------------------------------------------------------

UPDATE system_menu
SET parent_id = 597, sort = 45, path = 'customer',
    component = 'erp/customer/index', component_name = 'ErpCustomer',
    updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 652 AND (parent_id <> 597 OR sort <> 45
    OR component <> 'erp/customer/index' OR component_name <> 'ErpCustomer');

UPDATE system_menu
SET name = '仓库管理', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 617 AND name <> '仓库管理';

-- ---------------------------------------------------------------------------
-- 5. 下线旧产品 / 销售 / 传统库存菜单
--    仅置 status=1，保留历史审计；仓库信息 618 及其按钮保留。
-- ---------------------------------------------------------------------------

UPDATE system_menu
SET status = 1, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id IN (
    -- 产品管理 598 及全部子菜单
    598, 599, 600, 601, 602, 603, 604, 605, 606, 607, 608, 609, 610,
    611, 612, 613, 614, 615, 616,
    -- 销售管理 651（客户 652 已迁出）
    651, 672, 673, 674, 675, 676, 677, 678,
    686, 687, 688, 689, 690, 691, 692,
    693, 694, 695, 696, 697, 698, 699,
    728, 729, 730, 731, 732, 733, 734,
    -- 传统库存：产品库存 / 出入库明细 / 其它出入库 / 调拨 / 盘点
    624, 625, 626, 627, 628, 629,
    630, 631, 632, 633, 634, 635, 643,
    644, 645, 646, 647, 648, 649, 650,
    658, 659, 660, 661, 662, 663, 664,
    665, 666, 667, 668, 669, 670, 671
)
AND status <> 1;

DELETE FROM system_role_menu
WHERE menu_id IN (
    598, 599, 600, 601, 602, 603, 604, 605, 606, 607, 608, 609, 610,
    611, 612, 613, 614, 615, 616,
    651, 672, 673, 674, 675, 676, 677, 678,
    686, 687, 688, 689, 690, 691, 692,
    693, 694, 695, 696, 697, 698, 699,
    728, 729, 730, 731, 732, 733, 734,
    624, 625, 626, 627, 628, 629,
    630, 631, 632, 633, 634, 635, 643,
    644, 645, 646, 647, 648, 649, 650,
    658, 659, 660, 661, 662, 663, 664,
    665, 666, 667, 668, 669, 670, 671
);

-- ---------------------------------------------------------------------------
-- 6. 授权：role 1 = 14463-14484；role 300 = 14485-14506
-- ---------------------------------------------------------------------------

INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 1, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES
    (14463, 31400), (14464, 31401), (14465, 31402), (14466, 31403),
    (14467, 31404), (14468, 31405),
    (14469, 31410), (14470, 31411), (14471, 31412), (14472, 31413),
    (14473, 31414), (14474, 31415), (14475, 31416), (14476, 31417),
    (14477, 31418), (14478, 31419), (14479, 31420), (14480, 31421),
    (14481, 31422), (14482, 31423), (14483, 31424), (14484, 31425)
) AS v(id, menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = v.menu_id
);

INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 300, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES
    (14485, 31400), (14486, 31401), (14487, 31402), (14488, 31403),
    (14489, 31404), (14490, 31405),
    (14491, 31410), (14492, 31411), (14493, 31412), (14494, 31413),
    (14495, 31414), (14496, 31415), (14497, 31416), (14498, 31417),
    (14499, 31418), (14500, 31419), (14501, 31420), (14502, 31421),
    (14503, 31422), (14504, 31423), (14505, 31424), (14506, 31425)
) AS v(id, menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 300 AND rm.menu_id = v.menu_id
);

-- ---------------------------------------------------------------------------
-- 7. 字典类型：740-745
-- ---------------------------------------------------------------------------

INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (740, '库存货主类型', 'erp_stock_owner_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (741, '库存来源类型', 'erp_stock_source_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (742, '库存批次状态', 'erp_stock_batch_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (743, '工程量消耗状态', 'erp_consumption_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (744, '库存流水业务类型', 'erp_stock_biz_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (745, '出入库场景', 'erp_stock_scene', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 8. 字典数据：3300-3348
-- ---------------------------------------------------------------------------

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3300, 1, '甲供', 'A', 'erp_stock_owner_type', 0, 'primary', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3301, 2, '乙自购', 'B', 'erp_stock_owner_type', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3302, 1, '采购入库', 'PURCHASE_IN', 'erp_stock_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3303, 2, '甲供入库', 'OWNER_SUPPLIED', 'erp_stock_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3304, 3, '计量消耗', 'MEASUREMENT', 'erp_stock_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3305, 4, '进度消耗', 'PROGRESS', 'erp_stock_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3306, 5, '采购退货', 'PURCHASE_RETURN', 'erp_stock_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3307, 6, '甲供退回', 'OWNER_RETURN', 'erp_stock_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3308, 7, '期初', 'OPENING', 'erp_stock_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3309, 1, '有效', '20', 'erp_stock_batch_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3310, 2, '已作废', '40', 'erp_stock_batch_status', 0, 'info', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3311, 1, '草稿', '0', 'erp_consumption_status', 0, 'info', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3312, 2, '已过账', '20', 'erp_consumption_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3313, 3, '已冲销', '40', 'erp_consumption_status', 0, 'danger', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3314, 1, '其它出入库（归档）', 'OTHER', 'erp_stock_scene', 0, 'info', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3315, 2, '甲供入库', 'OWNER_SUPPLIED', 'erp_stock_scene', 0, 'primary', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3316, 3, '甲供退回', 'OWNER_RETURN', 'erp_stock_scene', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3317, 1, '其它入库', '10', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3318, 2, '其它入库（作废）', '11', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3319, 3, '其它出库', '20', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3320, 4, '其它出库（作废）', '21', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3321, 5, '调拨入库', '30', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3322, 6, '调拨入库（作废）', '31', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3323, 7, '调拨出库', '32', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3324, 8, '调拨出库（作废）', '33', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3325, 9, '盘盈入库', '40', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3326, 10, '盘盈入库（作废）', '41', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3327, 11, '盘亏出库', '42', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3328, 12, '盘亏出库（作废）', '43', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3329, 13, '销售出库', '50', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3330, 14, '销售出库（作废）', '51', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3331, 15, '销售退货入库', '60', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3332, 16, '销售退货入库（作废）', '61', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3333, 17, '采购入库', '70', 'erp_stock_biz_type', 0, 'primary', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3334, 18, '采购入库（作废）', '71', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3335, 19, '采购退货出库', '80', 'erp_stock_biz_type', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3336, 20, '采购退货出库（作废）', '81', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3337, 21, '甲供入库', '90', 'erp_stock_biz_type', 0, 'primary', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3338, 22, '甲供入库（作废）', '91', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3339, 23, '工程量消耗', '100', 'erp_stock_biz_type', 0, 'danger', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3340, 24, '工程量消耗（作废）', '101', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3341, 25, '进度工程量消耗', '102', 'erp_stock_biz_type', 0, 'danger', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3342, 26, '进度工程量消耗（作废）', '103', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3343, 27, '工程量消耗更正', '104', 'erp_stock_biz_type', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3344, 28, '工程量消耗更正（作废）', '105', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3345, 29, '甲供退回', '110', 'erp_stock_biz_type', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3346, 30, '甲供退回（作废）', '111', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3347, 31, '期初入库', '120', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3348, 32, '期初入库（作废）', '121', 'erp_stock_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 9. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
