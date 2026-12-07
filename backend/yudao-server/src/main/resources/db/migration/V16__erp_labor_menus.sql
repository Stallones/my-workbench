-- =============================================================================
-- V16: erp 劳务菜单与授权
-- 依据：docs/local-business-p0-plan.md §3.1 / §3.2；D-112。
-- 说明：
--   * 目录 31010（劳务管理，挂在 ERP 根 597 下）+ 页面 31011-31016
--     （工人档案 / 班组管理 / 工种与工价 / 记工日 / 月工资 / 借支台账）；
--   * 按钮 31118-31152，按 §3.2：工人 query/create/update/delete/export/sensitive；
--     班组、工种、工价 query/create/update/delete；记工 query/create/update/delete/confirm/void；
--     工资 query/create/update/delete/confirm/export；借支 query/create/update/delete/pay；
--   * 本批只插入已实现的 6 个页面；31017 工人车船杂费留待 P1b，
--     erp:payroll:pay 留待 P1b 付款模块；
--   * component 必须是 erp/construction/labor/...；
--   * role 1（super_admin）与 role 300（erp）各授权 42 条，system_role_menu ID 14040 起；
--   * 可重复执行：菜单 ON CONFLICT (id) DO NOTHING；授权 WHERE NOT EXISTS 判重；
--   * 结尾 setval system_menu_seq / system_role_menu_seq。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 菜单：目录 31010，页面 31011-31016
-- ---------------------------------------------------------------------------

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31010, '劳务管理', '', 1, 10, 597, 'labor', 'ep:user',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31011, '工人档案', '', 2, 1, 31010, 'worker', 'ep:user-filled',
        'erp/construction/labor/worker/index', 'ErpConstructionLaborWorker', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31012, '班组管理', '', 2, 2, 31010, 'team', 'ep:connection',
        'erp/construction/labor/team/index', 'ErpConstructionLaborTeam', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31013, '工种与工价', '', 2, 3, 31010, 'work-type', 'ep:price-tag',
        'erp/construction/labor/work-type/index', 'ErpConstructionLaborWorkType', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31014, '记工日', '', 2, 4, 31010, 'work-log', 'ep:calendar',
        'erp/construction/labor/work-log/index', 'ErpConstructionLaborWorkLog', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31015, '月工资', '', 2, 5, 31010, 'payroll', 'ep:money',
        'erp/construction/labor/payroll/index', 'ErpConstructionLaborPayroll', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31016, '借支台账', '', 2, 6, 31010, 'loan', 'ep:wallet',
        'erp/construction/labor/loan/index', 'ErpConstructionLaborLoan', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 按钮（31118-31152）
-- ---------------------------------------------------------------------------

-- 工人档案 31011：31118-31123
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31118, '工人查询', 'erp:worker:query', 3, 1, 31011, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31119, '工人创建', 'erp:worker:create', 3, 2, 31011, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31120, '工人更新', 'erp:worker:update', 3, 3, 31011, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31121, '工人删除', 'erp:worker:delete', 3, 4, 31011, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31122, '工人导出', 'erp:worker:export', 3, 5, 31011, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31123, '敏感字段', 'erp:worker:sensitive', 3, 6, 31011, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 班组管理 31012：31124-31127
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31124, '班组查询', 'erp:team:query', 3, 1, 31012, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31125, '班组创建', 'erp:team:create', 3, 2, 31012, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31126, '班组更新', 'erp:team:update', 3, 3, 31012, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31127, '班组删除', 'erp:team:delete', 3, 4, 31012, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 工种与工价 31013：工种 31128-31131，工价 31132-31135
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31128, '工种查询', 'erp:work-type:query', 3, 1, 31013, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31129, '工种创建', 'erp:work-type:create', 3, 2, 31013, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31130, '工种更新', 'erp:work-type:update', 3, 3, 31013, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31131, '工种删除', 'erp:work-type:delete', 3, 4, 31013, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31132, '工价查询', 'erp:work-rate:query', 3, 5, 31013, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31133, '工价创建', 'erp:work-rate:create', 3, 6, 31013, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31134, '工价更新', 'erp:work-rate:update', 3, 7, 31013, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31135, '工价删除', 'erp:work-rate:delete', 3, 8, 31013, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 记工日 31014：31136-31141
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31136, '记工查询', 'erp:work-log:query', 3, 1, 31014, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31137, '记工创建', 'erp:work-log:create', 3, 2, 31014, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31138, '记工更新', 'erp:work-log:update', 3, 3, 31014, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31139, '记工删除', 'erp:work-log:delete', 3, 4, 31014, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31140, '记工确认', 'erp:work-log:confirm', 3, 5, 31014, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31141, '记工作废', 'erp:work-log:void', 3, 6, 31014, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 月工资 31015：31142-31147
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31142, '工资查询', 'erp:payroll:query', 3, 1, 31015, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31143, '工资生成', 'erp:payroll:create', 3, 2, 31015, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31144, '工资更新', 'erp:payroll:update', 3, 3, 31015, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31145, '工资删除', 'erp:payroll:delete', 3, 4, 31015, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31146, '工资确认', 'erp:payroll:confirm', 3, 5, 31015, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31147, '工资导出', 'erp:payroll:export', 3, 6, 31015, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 借支台账 31016：31148-31152
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31148, '借支查询', 'erp:loan:query', 3, 1, 31016, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31149, '借支创建', 'erp:loan:create', 3, 2, 31016, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31150, '借支更新', 'erp:loan:update', 3, 3, 31016, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31151, '借支删除', 'erp:loan:delete', 3, 4, 31016, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31152, '借支放款', 'erp:loan:pay', 3, 5, 31016, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 3. 授权：role 1（super_admin），ID 14040-14081
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 1, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES

    (14040, 31010),
    (14041, 31011),
    (14042, 31012),
    (14043, 31013),
    (14044, 31014),
    (14045, 31015),
    (14046, 31016),
    (14047, 31118),
    (14048, 31119),
    (14049, 31120),
    (14050, 31121),
    (14051, 31122),
    (14052, 31123),
    (14053, 31124),
    (14054, 31125),
    (14055, 31126),
    (14056, 31127),
    (14057, 31128),
    (14058, 31129),
    (14059, 31130),
    (14060, 31131),
    (14061, 31132),
    (14062, 31133),
    (14063, 31134),
    (14064, 31135),
    (14065, 31136),
    (14066, 31137),
    (14067, 31138),
    (14068, 31139),
    (14069, 31140),
    (14070, 31141),
    (14071, 31142),
    (14072, 31143),
    (14073, 31144),
    (14074, 31145),
    (14075, 31146),
    (14076, 31147),
    (14077, 31148),
    (14078, 31149),
    (14079, 31150),
    (14080, 31151),
    (14081, 31152)

) AS v(id, menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = v.menu_id
);

-- ---------------------------------------------------------------------------
-- 4. 授权：role 300（erp），ID 14082-14123
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, 300, v.menu_id, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM (VALUES

    (14082, 31010),
    (14083, 31011),
    (14084, 31012),
    (14085, 31013),
    (14086, 31014),
    (14087, 31015),
    (14088, 31016),
    (14089, 31118),
    (14090, 31119),
    (14091, 31120),
    (14092, 31121),
    (14093, 31122),
    (14094, 31123),
    (14095, 31124),
    (14096, 31125),
    (14097, 31126),
    (14098, 31127),
    (14099, 31128),
    (14100, 31129),
    (14101, 31130),
    (14102, 31131),
    (14103, 31132),
    (14104, 31133),
    (14105, 31134),
    (14106, 31135),
    (14107, 31136),
    (14108, 31137),
    (14109, 31138),
    (14110, 31139),
    (14111, 31140),
    (14112, 31141),
    (14113, 31142),
    (14114, 31143),
    (14115, 31144),
    (14116, 31145),
    (14117, 31146),
    (14118, 31147),
    (14119, 31148),
    (14120, 31149),
    (14121, 31150),
    (14122, 31151),
    (14123, 31152)

) AS v(id, menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 300 AND rm.menu_id = v.menu_id
);

-- ---------------------------------------------------------------------------
-- 5. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
