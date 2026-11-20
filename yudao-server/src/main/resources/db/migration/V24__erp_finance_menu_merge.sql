-- =============================================================================
-- V24: erp 财务菜单合并（P0a）
-- 依据：docs/local-business-finance-plan.md；docs/decision-log.md D-025。
-- 目标：
--   * 把核心 ERP 财务目录 679 与施工财务目录 31020 合并为一个「财务管理」；
--   * 财务目录下形成 6 个可见菜单：采购付款 / 报销单 / 工资单 / 收款单 /
--     账户管理 / 收支明细总账；
--   * 付款单、成本科目、借支台账暂不对外显示（visible = false），页面与授权保留。
-- 说明：
--   * 679 的子页 680/721/728 必须先改挂，再删除 679 及其 system_role_menu 行，
--     避免产生孤儿菜单；
--   * 728 改挂销售管理 651，更名「销售收款」，path 仍为 receipt，排 sort 5；
--   * 31020 的 path 必须等 679 删除后再从 project-finance 改为 finance，
--     否则会与 679 的旧 path finance 冲突；
--   * 31015 由劳务管理 31010 移入，更名「工资单」，组件沿用劳务工资页；
--     31043 由甲方结算 31040 移入，更名「收款单」，组件沿用甲方收款页；
--   * 不删除 31016/31022/31024/728，只调整父级、名称、路径与可见性；
--   * 菜单全部使用 UPDATE ... WHERE id 收敛，可重复执行；
--   * role 1（super_admin）与 role 300（erp）的 5 个关键菜单授权按
--     role_id + menu_id 判重补齐，只插入缺失项；
--   * 结尾 setval system_menu_seq / system_role_menu_seq。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 先改挂 679 的子页面
--    680 结算账户、721 付款单改挂 31020；728 收款单改挂销售管理 651 并更名。
--    先改挂可保证第 2 步删除 679 后不会出现 parent_id 悬空的页面。
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET parent_id   = 31020,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id IN (680, 721);

-- 728：从 679 移到 651 销售管理，更名「销售收款」，path 继续用 receipt，
-- 排在 651 现有页面（sort 1-4）之后，避免与财务目录下的收款单混淆。
UPDATE system_menu
SET parent_id   = 651,
    name        = '销售收款',
    path        = 'receipt',
    sort        = 5,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 728;

-- ---------------------------------------------------------------------------
-- 2. 删除已合并的核心 ERP 财务目录 679 及其角色授权
--    680/721/728 已在第 1 步改挂，删除 679 不会产生孤儿菜单。
-- ---------------------------------------------------------------------------
DELETE FROM system_role_menu WHERE menu_id = 679;
DELETE FROM system_menu WHERE id = 679;

-- ---------------------------------------------------------------------------
-- 3. 31020 接管财务目录
--    path 从 project-finance 改为 finance；必须在 679 删除之后执行。
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET name        = '财务管理',
    path        = 'finance',
    parent_id   = 597,
    sort        = 20,
    visible     = true,
    status      = 0,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31020;

-- ---------------------------------------------------------------------------
-- 4. 财务目录下各页面的最终名称 / 路径 / 排序 / 可见性
--    可见 6 项：721=1、31021=2、31015=3、31043=4、680=5、31023=6；
--    隐藏 2 项：31022=7、31024=8；借支台账 31016 留在 31010 并隐藏。
-- ---------------------------------------------------------------------------

-- 721 采购付款：核心 ERP 采购付款页移入财务，path 改为 purchase-payment，
-- 避开隐藏的付款单 31022 的 payment。
UPDATE system_menu
SET name        = '采购付款',
    path        = 'purchase-payment',
    parent_id   = 31020,
    sort        = 1,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 721;

-- 31021 报销单：留在财务目录，沿用 reimburse。
UPDATE system_menu
SET name        = '报销单',
    path        = 'reimburse',
    parent_id   = 31020,
    sort        = 2,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31021;

-- 31015 工资单：由劳务管理 31010 移入财务，沿用 payroll 与劳务工资页组件。
UPDATE system_menu
SET name        = '工资单',
    path        = 'payroll',
    parent_id   = 31020,
    sort        = 3,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31015;

-- 31043 收款单：由甲方结算 31040 移入财务，沿用 owner-receipt 页面组件，
-- path 改为 receipt；其按钮 31316-31322 仍挂在本页面下。
UPDATE system_menu
SET name        = '收款单',
    path        = 'receipt',
    parent_id   = 31020,
    sort        = 4,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31043;

-- 680 账户管理：原「结算账户」更名，沿用账户页组件与 account 路径。
UPDATE system_menu
SET name        = '账户管理',
    path        = 'account',
    parent_id   = 31020,
    sort        = 5,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 680;

-- 31023 收支明细总账：原「资金流水」更名，沿用 fund-ledger。
UPDATE system_menu
SET name        = '收支明细总账',
    path        = 'fund-ledger',
    parent_id   = 31020,
    sort        = 6,
    visible     = true,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31023;

-- 31022 付款单：保留页面与授权，暂不显示（新的采购付款走 721）。
UPDATE system_menu
SET name        = '付款单',
    path        = 'payment',
    parent_id   = 31020,
    sort        = 7,
    visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31022;

-- 31024 成本科目：保留页面与授权，暂不显示。
UPDATE system_menu
SET name        = '成本科目',
    path        = 'cost-code',
    parent_id   = 31020,
    sort        = 8,
    visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31024;

-- 31016 借支台账：借支不做，保留在劳务管理 31010 下，仅隐藏。
UPDATE system_menu
SET visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31016;

-- ---------------------------------------------------------------------------
-- 5. 补齐 role 1（super_admin）与 role 300（erp）的关键菜单授权
--    只补 31020 / 721 / 680 / 31015 / 31043 中缺失的授权；
--    WHERE NOT EXISTS 按 role_id + menu_id 判重；
--    ID 取当前最大 ID 顺延，避免重复执行或局部删除后补授权时 ID 撞车。
-- ---------------------------------------------------------------------------
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1,   31020),
        (1,   721),
        (1,   680),
        (1,   31015),
        (1,   31043),
        (300, 31020),
        (300, 721),
        (300, 680),
        (300, 31015),
        (300, 31043)
    ) AS v(role_id, menu_id)
    WHERE EXISTS (
        SELECT 1
        FROM system_menu m
        WHERE m.id = v.menu_id
    )
      AND NOT EXISTS (
        SELECT 1
        FROM system_role_menu rm
        WHERE rm.role_id = v.role_id
          AND rm.menu_id = v.menu_id
          AND rm.deleted = 0
    )
), id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + missing_grant.seq,
       missing_grant.role_id,
       missing_grant.menu_id,
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM missing_grant
CROSS JOIN id_base
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 6. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
