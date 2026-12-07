-- =============================================================================
-- V53: 财务与机械极简闭环
--
-- 1. 机械台班直进应付：erp_machine_shift 增加 paid_amount，并建立应付聚合索引。
-- 2. 出纳退回原因：erp_fin_owner_receipt / erp_fin_payment 增加 return_reason。
-- 3. 出纳排队推送：付款草稿允许先不选账户，待出纳确认过账时补齐。
-- 4. 字典：报销状态文案规范化；如存在付款业务类型字典则补 MACHINE_SHIFT。
-- 5. 菜单：
--    * 财务 8 页：637 / 31680 / 31021 / 31650 / 31651 / 31690 / 31653 / 31652；
--    * 31650 更名「应收管理」，31651 更名「应付管理」；
--    * 新增 31690「收付款管理」统一出纳页；
--    * 隐藏 31015 工资单（按钮权限保留，功能迁入应付管理 Tab）；
--    * 隐藏 31553 机械月结及按钮 31568–31573；
--    * 680 账户管理保持隐藏，供「账户与收支」右上角管理入口跳转。
--
-- 幂等：列/索引 IF NOT EXISTS；字典 ON CONFLICT DO NOTHING；菜单 ON CONFLICT DO UPDATE；
--       可见性与排序使用幂等 UPDATE；授权按 role_id + menu_id 判重。
-- 约定：无外键、无 tenant_id 业务列；金额 numeric(24,6)；局部索引均带 WHERE deleted = 0。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 机械台班直接付款字段
-- ---------------------------------------------------------------------------
ALTER TABLE erp_machine_shift
  ADD COLUMN IF NOT EXISTS paid_amount numeric(24,6) NOT NULL DEFAULT 0;

COMMENT ON COLUMN erp_machine_shift.paid_amount IS '台班已付金额（机械付款直接核销）';

CREATE INDEX IF NOT EXISTS idx_erp_machine_shift_payable
  ON erp_machine_shift (status, settlement_id, supplier_id)
  WHERE deleted = 0;

-- 1.1 回填 V53 前已确认且未被历史月结占用的台班成本：
--     这些台班在旧流程中只停留在作业证据阶段，V53 起可直接进入应付与付款，
--     因此必须先补项目成本，避免付款后成本净额为 0。
INSERT INTO erp_project_cost (id, project_id, cost_type, cost_code_id,
                              source_type, source_id, source_item_id,
                              amount, business_date, direction, reversal_of, posting_version,
                              remark, creator, create_time, updater, update_time, deleted)
SELECT nextval('erp_project_cost_seq'), s.project_id, 'MACHINE', 0,
       'MACHINE_SHIFT', s.id, 0,
       s.amount, s.work_date, 1, NULL, 0,
       'V53 历史台班成本回填 ' || s.no,
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0
FROM erp_machine_shift s
WHERE s.deleted = 0
  AND s.status = 10
  AND s.settlement_id IS NULL
  AND s.amount > 0
  AND NOT EXISTS (
    SELECT 1
    FROM erp_project_cost c
    WHERE c.deleted = 0
      AND c.source_type = 'MACHINE_SHIFT'
      AND c.source_id = s.id
      AND c.source_item_id = 0
      AND c.cost_code_id = 0
      AND c.project_id = s.project_id
      AND c.posting_version = 0
      AND c.reversal_of IS NULL
  );

-- ---------------------------------------------------------------------------
-- 2. 出纳退回原因
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_owner_receipt
  ADD COLUMN IF NOT EXISTS return_reason varchar(500) NULL;
ALTER TABLE erp_fin_payment
  ADD COLUMN IF NOT EXISTS return_reason varchar(500) NULL;

COMMENT ON COLUMN erp_fin_owner_receipt.return_reason IS '出纳退回待确认收款的原因';
COMMENT ON COLUMN erp_fin_payment.return_reason IS '出纳退回待确认付款的原因';

-- ---------------------------------------------------------------------------
-- 3. 付款草稿允许待出纳选择账户
--    V13 建表时 account_id NOT NULL；收付款管理允许应付/应收页先推送草稿，
--    出纳确认过账时再补齐账户。过账逻辑仍强校验账户。
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_payment
  ALTER COLUMN account_id DROP NOT NULL;

COMMENT ON COLUMN erp_fin_payment.account_id IS '付款账户编号；草稿可为空，确认过账前必须补齐';

-- ---------------------------------------------------------------------------
-- 4. 字典
-- ---------------------------------------------------------------------------
UPDATE system_dict_data
SET label = '待审批',
    value = '0',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE dict_type = 'erp_reimburse_status' AND id = 3142 AND deleted = 0;

UPDATE system_dict_data
SET label = '待打款（已入应付）',
    value = '10',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE dict_type = 'erp_reimburse_status' AND id = 3143 AND deleted = 0;

UPDATE system_dict_data
SET label = '已报销',
    value = '20',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE dict_type = 'erp_reimburse_status' AND id = 3144 AND deleted = 0;

UPDATE system_dict_data
SET label = '已作废',
    value = '40',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE dict_type = 'erp_reimburse_status' AND id = 3145 AND deleted = 0;

DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM system_dict_type
    WHERE type = 'erp_payment_item_biz_type' AND deleted = 0
  ) THEN
    IF NOT EXISTS (
      SELECT 1 FROM system_dict_data
      WHERE dict_type = 'erp_payment_item_biz_type'
        AND value = 'MACHINE_SHIFT'
        AND deleted = 0
    ) THEN
      INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                                    creator, create_time, updater, update_time, deleted)
      VALUES (3428, 20, '机械台班', 'MACHINE_SHIFT', 'erp_payment_item_biz_type', 0, '', '', 'V53 机械台班直进应付',
              'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
      ON CONFLICT (id) DO NOTHING;
    END IF;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 5. 菜单重组
-- ---------------------------------------------------------------------------
-- 5.1 应收/应付更名
UPDATE system_menu
SET name = '应收管理',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31650 AND deleted = 0;

UPDATE system_menu
SET name = '应付管理',
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31651 AND deleted = 0;

-- 5.2 新增统一收付款管理（出纳执行池）
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31690, '收付款管理', 'erp:cash-settlement:query', 2, 6, 31020, 'cash-settlement', 'ep:switch',
        'erp/construction/finance/cash-settlement/index', 'ErpConstructionFinanceCashSettlement',
        0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO UPDATE
SET name = EXCLUDED.name,
    permission = EXCLUDED.permission,
    type = EXCLUDED.type,
    sort = EXCLUDED.sort,
    parent_id = EXCLUDED.parent_id,
    path = EXCLUDED.path,
    icon = EXCLUDED.icon,
    component = EXCLUDED.component,
    component_name = EXCLUDED.component_name,
    status = 0,
    visible = true,
    deleted = 0,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP;

-- 5.3 隐藏工资单独立入口：功能迁入 31651 应付管理「工资单」Tab，按钮权限保留
UPDATE system_menu
SET visible = false,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31015 AND deleted = 0;

-- 5.4 隐藏机械月结及全部按钮：台班确认直接进入成本与应付
UPDATE system_menu
SET visible = false,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31553 AND deleted = 0;

UPDATE system_menu
SET visible = false,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id BETWEEN 31568 AND 31573 AND deleted = 0;

-- 5.5 680 账户管理保持隐藏但可用；确保状态启用
UPDATE system_menu
SET visible = false,
    status = 0,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 680 AND deleted = 0;

-- 5.6 财务 8 个可见菜单排序（1..8）
UPDATE system_menu AS m
SET sort = v.sort,
    parent_id = 31020,
    visible = true,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
FROM (VALUES
  (637, 1), (31680, 2), (31021, 3), (31650, 4),
  (31651, 5), (31690, 6), (31653, 7), (31652, 8)
) AS v(id, sort)
WHERE m.id = v.id AND m.deleted = 0;

-- 5.7 机械租赁仅保留机械目录 + 台班记录
UPDATE system_menu
SET sort = 1,
    visible = true,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31551 AND deleted = 0;

UPDATE system_menu
SET sort = 2,
    visible = true,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31552 AND deleted = 0;

-- 5.8 授权角色 1 / 300：收付款管理、隐藏账户管理
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31690), (1, 680),
        (300, 31690), (300, 680)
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
-- 6. 校验
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  finance_visible_count int;
  finance_names text;
  machine_visible_count int;
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'erp_machine_shift' AND column_name = 'paid_amount'
  ) THEN
    RAISE EXCEPTION 'V53 缺少 erp_machine_shift.paid_amount';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'erp_fin_owner_receipt' AND column_name = 'return_reason'
  ) THEN
    RAISE EXCEPTION 'V53 缺少 erp_fin_owner_receipt.return_reason';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_name = 'erp_fin_payment' AND column_name = 'return_reason'
  ) THEN
    RAISE EXCEPTION 'V53 缺少 erp_fin_payment.return_reason';
  END IF;

  IF EXISTS (
    SELECT 1 FROM system_menu
    WHERE id IN (31015, 31553, 680) AND deleted = 0 AND visible = true
  ) THEN
    RAISE EXCEPTION 'V53 工资单/机械月结/账户管理隐藏失败';
  END IF;

  IF EXISTS (
    SELECT 1 FROM system_menu
    WHERE id BETWEEN 31568 AND 31573 AND deleted = 0 AND visible = true
  ) THEN
    RAISE EXCEPTION 'V53 机械月结按钮未隐藏';
  END IF;

  IF EXISTS (
    SELECT 1 FROM system_dict_type
    WHERE type = 'erp_payment_item_biz_type' AND deleted = 0
  ) AND NOT EXISTS (
    SELECT 1 FROM system_dict_data
    WHERE dict_type = 'erp_payment_item_biz_type'
      AND value = 'MACHINE_SHIFT'
      AND deleted = 0
  ) THEN
    RAISE EXCEPTION 'V53 付款明细业务类型字典缺少 MACHINE_SHIFT';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM system_menu
    WHERE id = 31690 AND deleted = 0 AND parent_id = 31020
      AND permission = 'erp:cash-settlement:query'
      AND type = 2 AND status = 0 AND visible = true
      AND path = 'cash-settlement'
      AND component = 'erp/construction/finance/cash-settlement/index'
      AND component_name = 'ErpConstructionFinanceCashSettlement'
  ) THEN
    RAISE EXCEPTION 'V53 收付款管理入口 31690 未正确挂载';
  END IF;

  IF EXISTS (
    SELECT 1
    FROM erp_machine_shift s
    WHERE s.deleted = 0
      AND s.status = 10
      AND s.settlement_id IS NULL
      AND s.amount > 0
      AND NOT EXISTS (
        SELECT 1
        FROM erp_project_cost c
        WHERE c.deleted = 0
          AND c.source_type = 'MACHINE_SHIFT'
          AND c.source_id = s.id
          AND c.source_item_id = 0
          AND c.cost_code_id = 0
          AND c.project_id = s.project_id
          AND c.posting_version = 0
          AND c.reversal_of IS NULL
      )
  ) THEN
    RAISE EXCEPTION 'V53 仍有已确认且未月结的历史台班缺少项目成本';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM system_role_menu
    WHERE role_id = 1 AND menu_id = 31690 AND deleted = 0
  ) OR NOT EXISTS (
    SELECT 1 FROM system_role_menu
    WHERE role_id = 300 AND menu_id = 31690 AND deleted = 0
  ) THEN
    RAISE EXCEPTION 'V53 收付款管理未授权角色 1/300';
  END IF;

  SELECT count(*), string_agg(name, ',' ORDER BY sort)
  INTO finance_visible_count, finance_names
  FROM system_menu
  WHERE parent_id = 31020 AND deleted = 0 AND visible = true AND type = 2;
  IF finance_visible_count <> 8 THEN
    RAISE EXCEPTION 'V53 财务管理可见菜单应为 8 个，实际 % 个：%',
      finance_visible_count, finance_names;
  END IF;

  SELECT count(*)
  INTO machine_visible_count
  FROM system_menu
  WHERE parent_id = 31550 AND deleted = 0 AND visible = true AND type = 2;
  IF machine_visible_count <> 2 THEN
    RAISE EXCEPTION 'V53 机械租赁可见菜单应为 2 个，实际 % 个', machine_visible_count;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 7. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
