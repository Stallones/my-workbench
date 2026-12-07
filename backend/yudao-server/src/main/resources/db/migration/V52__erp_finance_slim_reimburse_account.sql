-- =============================================================================
-- V52: 财务管理瘦身与重设计（1A + 2A + 3A + 4A）
--
-- 1. 账户分类：erp_account 增加 account_type（PUBLIC/PRIVATE）与 holder_name。
-- 2. 采购私户垫付：erp_purchase_in 增加 settlement_mode / advance_payer_name /
--    advance_reimburse_id；报销侧新增 erp_fin_reimburse_purchase_in 关联表。
-- 3. 报销流水化：erp_fin_reimburse 增加 expense_date / claimant_* / expense_category /
--    summary / amount / original_pay_channel / proof_images / settlement_* 字段。
-- 4. 菜单瘦身：
--    * 隐藏劳务「工人车船杂费」31017；
--    * 680 账户管理 + 31023 收支明细总账合并为 31680「账户与收支」，
--      原按钮权限（681-685、31213-31214、31342-31346）整体迁到新入口下；
--    * 31021 更名「报销管理」，新增 31681 批量核销 / 31682 取消核销按钮；
--    * 财务管理保留 8 个可见菜单。
-- 5. 字典：新增账户类型、采购结算方式、私下支付方式，并扩充费用分类。
--
-- 幂等：列/表/索引 IF NOT EXISTS；字典与菜单 ON CONFLICT DO NOTHING；
--       可见性与排序使用幂等 UPDATE；授权按 role_id + menu_id 判重。
-- 约定：无外键、无 tenant_id；金额 numeric(24,6)；唯一索引均带 WHERE deleted = 0。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 账户分类
-- ---------------------------------------------------------------------------
ALTER TABLE erp_account
  ADD COLUMN IF NOT EXISTS account_type varchar(16) NOT NULL DEFAULT 'PUBLIC';
ALTER TABLE erp_account
  ADD COLUMN IF NOT EXISTS holder_name varchar(64) NULL;

COMMENT ON COLUMN erp_account.account_type IS '账户类型：PUBLIC 银行公户 / PRIVATE 私户/借支户';
COMMENT ON COLUMN erp_account.holder_name IS '持有人姓名（私户标注：老板微信/财务备用金/张三借支户）';

-- ---------------------------------------------------------------------------
-- 2. 采购入库私户垫付
-- ---------------------------------------------------------------------------
ALTER TABLE erp_purchase_in
  ADD COLUMN IF NOT EXISTS settlement_mode varchar(24) NOT NULL DEFAULT 'PAYABLE';
ALTER TABLE erp_purchase_in
  ADD COLUMN IF NOT EXISTS advance_payer_name varchar(64) NULL;
ALTER TABLE erp_purchase_in
  ADD COLUMN IF NOT EXISTS advance_reimburse_id int8 NULL;

COMMENT ON COLUMN erp_purchase_in.settlement_mode IS '结算方式：PAYABLE 对公应付 / PRIVATE_ADVANCE 私户垫付待报销';
COMMENT ON COLUMN erp_purchase_in.advance_payer_name IS '私户垫付人姓名';
COMMENT ON COLUMN erp_purchase_in.advance_reimburse_id IS '已同步生成的报销单编号（erp_fin_reimburse.id）';

CREATE INDEX IF NOT EXISTS idx_erp_purchase_in_08
  ON erp_purchase_in (settlement_mode, status)
  WHERE deleted = 0;

-- ---------------------------------------------------------------------------
-- 3. 报销流水化字段
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS expense_date date NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS claimant_type varchar(32) NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS claimant_id int8 NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS claimant_name varchar(64) NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS expense_category varchar(32) NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS summary varchar(255) NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS amount numeric(24,6) NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS original_pay_channel varchar(16) NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS proof_images text NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS settlement_mode varchar(16) NULL;
ALTER TABLE erp_fin_reimburse
  ADD COLUMN IF NOT EXISTS settled_time timestamp NULL;

COMMENT ON COLUMN erp_fin_reimburse.expense_date IS '实际消费日期';
COMMENT ON COLUMN erp_fin_reimburse.claimant_type IS '报销人类型：WORKER/TEAM/EMPLOYEE/OTHER';
COMMENT ON COLUMN erp_fin_reimburse.claimant_id IS '报销人编号；自由输入姓名为空';
COMMENT ON COLUMN erp_fin_reimburse.claimant_name IS '报销人姓名（支持自由输入）';
COMMENT ON COLUMN erp_fin_reimburse.expense_category IS '快捷报销费用类别：FUEL/PURCHASE_ADVANCE/WORKER_TRAVEL/MEAL/REPAIR/OFFICE/OTHER';
COMMENT ON COLUMN erp_fin_reimburse.summary IS '摘要/事由';
COMMENT ON COLUMN erp_fin_reimburse.amount IS '单条报销金额';
COMMENT ON COLUMN erp_fin_reimburse.original_pay_channel IS '原私下支付方式：WECHAT/ALIPAY/PERSONAL_CARD/CASH';
COMMENT ON COLUMN erp_fin_reimburse.proof_images IS '支付截图/票据 URL 列表 JSON';
COMMENT ON COLUMN erp_fin_reimburse.settlement_mode IS '核销方式：ACCOUNT/LOAN_OFFSET/MIXED';
COMMENT ON COLUMN erp_fin_reimburse.settled_time IS '核销结清时间';

CREATE INDEX IF NOT EXISTS idx_erp_fin_reimburse_05
  ON erp_fin_reimburse (expense_date) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_reimburse_06
  ON erp_fin_reimburse (claimant_name) WHERE deleted = 0;

-- 历史报销单兼容回填：claimant_* / expense_date / amount / 首个明细费用类别
UPDATE erp_fin_reimburse r
SET expense_date = COALESCE(r.expense_date, r.reimburse_date),
    claimant_type = COALESCE(r.claimant_type, r.applicant_type),
    claimant_id = COALESCE(r.claimant_id, r.applicant_id),
    amount = COALESCE(r.amount, r.total_amount),
    expense_category = COALESCE(r.expense_category, (
        SELECT i.expense_category FROM erp_fin_reimburse_item i
        WHERE i.reimburse_id = r.id AND i.deleted = 0
        ORDER BY i.id LIMIT 1))
WHERE r.deleted = 0;

UPDATE erp_fin_reimburse r
SET claimant_name = w.name
FROM erp_worker w
WHERE r.deleted = 0 AND r.claimant_name IS NULL
  AND r.claimant_type = 'WORKER' AND r.claimant_id = w.id;

UPDATE erp_fin_reimburse r
SET claimant_name = t.name
FROM erp_team t
WHERE r.deleted = 0 AND r.claimant_name IS NULL
  AND r.claimant_type = 'TEAM' AND r.claimant_id = t.id;

UPDATE erp_fin_reimburse r
SET claimant_name = u.nickname
FROM system_users u
WHERE r.deleted = 0 AND r.claimant_name IS NULL
  AND r.claimant_type = 'EMPLOYEE' AND r.claimant_id = u.id;

-- ---------------------------------------------------------------------------
-- 4. 报销 ↔ 采购入库关联表
-- 关联采购入库的报销核销时只回写 payment_price，绝不再写项目成本。
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_reimburse_purchase_in_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_reimburse_purchase_in (
  id int8 NOT NULL,
  reimburse_id int8 NOT NULL,
  purchase_in_id int8 NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'pk_erp_fin_reimburse_purchase_in'
  ) THEN
    ALTER TABLE erp_fin_reimburse_purchase_in
      ADD CONSTRAINT pk_erp_fin_reimburse_purchase_in PRIMARY KEY (id);
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_reimburse_purchase_in
  ON erp_fin_reimburse_purchase_in (reimburse_id, purchase_in_id)
  WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_reimburse_purchase_in_01
  ON erp_fin_reimburse_purchase_in (purchase_in_id);
COMMENT ON TABLE erp_fin_reimburse_purchase_in IS '报销单关联采购入库单（私户垫付核销）';
COMMENT ON COLUMN erp_fin_reimburse_purchase_in.reimburse_id IS '报销单编号（erp_fin_reimburse.id）';
COMMENT ON COLUMN erp_fin_reimburse_purchase_in.purchase_in_id IS '采购入库单编号（erp_purchase_in.id）';
COMMENT ON COLUMN erp_fin_reimburse_purchase_in.amount IS '本次核销回写供应商应付的金额';

-- ---------------------------------------------------------------------------
-- 5. 草稿工资单滚动汇总的部分唯一索引
-- 同一项目 × 月份最多 1 张草稿工资单；历史已存在重复草稿时跳过建索引，不阻断迁移。
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  dup_count int;
BEGIN
  SELECT COUNT(*) INTO dup_count
  FROM (
    SELECT period_ym, scope_type, scope_id
    FROM erp_payroll
    WHERE deleted = 0 AND status = 0 AND scope_type = 'PROJECT' AND scope_id IS NOT NULL
    GROUP BY period_ym, scope_type, scope_id
    HAVING COUNT(*) > 1
  ) t;
  IF dup_count = 0 THEN
    CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_payroll_draft_scope
      ON erp_payroll (period_ym, scope_type, scope_id)
      WHERE deleted = 0 AND status = 0 AND scope_type = 'PROJECT' AND scope_id IS NOT NULL;
  ELSE
    RAISE NOTICE 'V52 跳过 uk_erp_payroll_draft_scope：存在 % 组重复草稿工资单', dup_count;
  END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_erp_payroll_scope_status
  ON erp_payroll (period_ym, scope_type, scope_id, status) WHERE deleted = 0;

-- ---------------------------------------------------------------------------
-- 6. 字典
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark,
                              creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (800, '账户类型', 'erp_account_type', 0, 'PUBLIC 银行公户 / PRIVATE 私户',
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (801, '采购结算方式', 'erp_purchase_settlement_mode', 0, NULL,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
       (802, '报销私下支付方式', 'erp_reimburse_pay_channel', 0, NULL,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                              creator, create_time, updater, update_time, deleted)
VALUES
  (3415, 1, '银行公户', 'PUBLIC', 'erp_account_type', 0, 'blue', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3416, 2, '私户/借支户', 'PRIVATE', 'erp_account_type', 0, 'orange', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3417, 1, '对公应付', 'PAYABLE', 'erp_purchase_settlement_mode', 0, 'blue', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3418, 2, '私户垫付待报销', 'PRIVATE_ADVANCE', 'erp_purchase_settlement_mode', 0, 'orange', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3419, 1, '微信', 'WECHAT', 'erp_reimburse_pay_channel', 0, 'green', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3420, 2, '支付宝', 'ALIPAY', 'erp_reimburse_pay_channel', 0, 'blue', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3421, 3, '个人卡', 'PERSONAL_CARD', 'erp_reimburse_pay_channel', 0, 'purple', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3422, 4, '现金', 'CASH', 'erp_reimburse_pay_channel', 0, 'default', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3423, 9, '加油/车辆', 'FUEL', 'erp_expense_category', 0, '', '', 'V52 快捷报销类别',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3424, 10, '采购垫付', 'PURCHASE_ADVANCE', 'erp_expense_category', 0, '', '', 'V52 快捷报销类别',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3425, 11, '机械维修/耗材', 'REPAIR', 'erp_expense_category', 0, '', '', 'V52 快捷报销类别',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3426, 12, '办公/通讯', 'OFFICE', 'erp_expense_category', 0, '', '', 'V52 快捷报销类别',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3427, 13, '其他杂费', 'OTHER', 'erp_expense_category', 0, '', '', 'V52 快捷报销类别',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 报销状态：0 待报销 / 20 已报销（结清） / 40 已作废；10 保留为内部「已审批待付款」过渡态
UPDATE system_dict_data
SET label = '待报销', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 3142 AND dict_type = 'erp_reimburse_status' AND deleted = 0;
UPDATE system_dict_data
SET label = '待报销（已审批）', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 3143 AND dict_type = 'erp_reimburse_status' AND deleted = 0;
UPDATE system_dict_data
SET label = '已报销', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 3144 AND dict_type = 'erp_reimburse_status' AND deleted = 0;
UPDATE system_dict_data
SET label = '已作废', value = '40', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 3145 AND dict_type = 'erp_reimburse_status' AND deleted = 0;

-- 历史作废状态 30 → 40；已审批 10 保留为待付款过渡态，不改变金额与审计链。
UPDATE erp_fin_reimburse
SET status = 40, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE status = 30 AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 7. 菜单瘦身与合并
-- ---------------------------------------------------------------------------
-- 7.1 隐藏工人车船杂费入口及其按钮
UPDATE system_menu
SET visible = false,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31017 AND deleted = 0;

UPDATE system_menu
SET visible = false,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE parent_id = 31017 AND deleted = 0;

-- 7.2 新建「账户与收支」入口
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31680, '账户与收支', 'erp:fund-ledger:query', 2, 2, 31020, 'account-ledger', 'ep:coin',
        'erp/construction/finance/account-ledger/index', 'ErpConstructionFinanceAccountLedger',
        0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 7.3 原 680 / 31023 按钮权限整体迁到新入口，保留权限不丢失
UPDATE system_menu
SET parent_id = 31680,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE parent_id IN (680, 31023) AND type = 3 AND deleted = 0;

UPDATE system_menu
SET visible = false,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id IN (680, 31023) AND deleted = 0;

-- 7.4 报销管理更名并新增核销按钮
UPDATE system_menu
SET name = '报销管理',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31021 AND deleted = 0;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31681, '报销批量核销', 'erp:reimburse:settle', 3, 7, 31021, '', '',
        NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31682, '报销取消核销', 'erp:reimburse:unsettle', 3, 8, 31021, '', '',
        NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 7.5 财务概览 637 + 往来供应商迁回采购管理
UPDATE system_menu
SET name = '财务概览',
    parent_id = 31020,
    path = 'overview',
    icon = 'ep:data-analysis',
    component = 'erp/construction/finance/overview/index',
    component_name = 'ErpConstructionFinanceOverview',
    status = 0,
    visible = true,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 637 AND deleted = 0;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31683, '往来供应商', '', 2, 4, 636, 'supplier', 'ep:user',
        'erp/purchase/supplier/index', 'ErpSupplier', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

UPDATE system_menu
SET parent_id = 31683,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id BETWEEN 638 AND 642 AND deleted = 0;

-- 7.6 财务管理 8 个可见菜单排序
UPDATE system_menu AS m
SET sort = v.sort,
    parent_id = 31020,
    visible = true,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
FROM (VALUES
  (637, 1), (31680, 2), (31021, 3), (31015, 4),
  (31650, 5), (31651, 6), (31653, 7), (31652, 8)
) AS v(id, sort)
WHERE m.id = v.id AND m.deleted = 0;

-- 7.7 授权 role 1 / 300（新入口与按钮）
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31680), (1, 31681), (1, 31682), (1, 31683),
        (300, 31680), (300, 31681), (300, 31682), (300, 31683)
    ) AS v(role_id, menu_id)
    WHERE EXISTS (SELECT 1 FROM system_menu m WHERE m.id = v.menu_id AND m.deleted = 0)
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = v.role_id AND rm.menu_id = v.menu_id AND rm.deleted = 0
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
-- 8. 校验
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  visible_count int;
  finance_names text;
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'erp_account' AND column_name = 'account_type'
  ) THEN
    RAISE EXCEPTION 'V52 缺少 erp_account.account_type';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'erp_purchase_in' AND column_name = 'settlement_mode'
  ) THEN
    RAISE EXCEPTION 'V52 缺少 erp_purchase_in.settlement_mode';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'erp_fin_reimburse' AND column_name = 'expense_date'
  ) THEN
    RAISE EXCEPTION 'V52 缺少 erp_fin_reimburse.expense_date';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.tables
    WHERE table_name = 'erp_fin_reimburse_purchase_in'
  ) THEN
    RAISE EXCEPTION 'V52 缺少 erp_fin_reimburse_purchase_in';
  END IF;
  IF EXISTS (SELECT 1 FROM system_menu WHERE id IN (680, 31023, 31017) AND deleted = 0 AND visible = true) THEN
    RAISE EXCEPTION 'V52 旧财务/劳务入口未隐藏';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu
                 WHERE id = 31680 AND deleted = 0 AND parent_id = 31020 AND visible = true) THEN
    RAISE EXCEPTION 'V52 账户与收支入口 31680 未正确挂载';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu
                 WHERE id = 637 AND deleted = 0 AND parent_id = 31020
                   AND name = '财务概览' AND component = 'erp/construction/finance/overview/index') THEN
    RAISE EXCEPTION 'V52 财务概览入口 637 未正确改造';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu
                 WHERE id = 31683 AND deleted = 0 AND parent_id = 636
                   AND component = 'erp/purchase/supplier/index') THEN
    RAISE EXCEPTION 'V52 往来供应商入口 31683 未正确挂载';
  END IF;
  IF EXISTS (SELECT 1 FROM system_menu
             WHERE id BETWEEN 638 AND 642 AND deleted = 0 AND parent_id <> 31683) THEN
    RAISE EXCEPTION 'V52 供应商按钮权限未迁移到 31683';
  END IF;

  SELECT count(*), string_agg(name, ',' ORDER BY sort)
  INTO visible_count, finance_names
  FROM system_menu
  WHERE parent_id = 31020 AND deleted = 0 AND visible = true AND type = 2;
  IF visible_count <> 8 THEN
    RAISE EXCEPTION 'V52 财务管理可见菜单应为 8 个，实际 % 个：%', visible_count, finance_names;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 9. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
