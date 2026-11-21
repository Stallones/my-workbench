-- =============================================================================
-- V33: 阶段一成本升级与统一付款底座
-- 依据：docs/erp-domain-architecture-design.md §4/§5/§7.1；
--       docs/erp-stage1-finance-cost-design.md §3.1/§4.2/§5.1。
-- 说明：
--   * erp_project_cost 增加 posting_version，并重建来源唯一索引：
--       原业务分录纳入 project_id + posting_version；反向分录按 reversal_of 唯一；
--   * erp_fin_other_entry 增加入成本开关、成本类型与关联单据字段；
--   * erp_fin_payment_item 增加 project_id / biz_no；
--   * 新增跨项目付款分摊表 erp_fin_payment_item_project 及其序列、唯一索引；
--   * 字典扩展：费用分类、付款类型、付款明细业务类型，新增应付来源/应付状态/成本方向；
--   * 本迁移不改菜单，菜单重组与新增页面统一放 V34；
--   * 幂等：ADD COLUMN IF NOT EXISTS / DROP INDEX IF EXISTS + CREATE INDEX IF NOT EXISTS /
--     CREATE TABLE IF NOT EXISTS / ON CONFLICT (id) DO NOTHING；
--   * 建唯一索引前先校验历史重复数据，命中则 RAISE，避免迁移静默失败；
--   * 结尾推进 system_dict_type_seq / system_dict_data_seq。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. erp_project_cost：成本版本化与来源唯一键升级
--    原索引：uk_erp_project_cost_source
--      (source_type, source_id, source_item_id, cost_code_id) WHERE direction = 1 AND deleted = 0
--    新索引区分「原业务分录」（reversal_of IS NULL，含 direction = -1 的退货/冲减）
--    与「反向冲销分录」（reversal_of IS NOT NULL，每条原分录最多冲销一次）。
-- ---------------------------------------------------------------------------

ALTER TABLE erp_project_cost
  ADD COLUMN IF NOT EXISTS posting_version int4 NOT NULL DEFAULT 0;

COMMENT ON COLUMN erp_project_cost.posting_version
  IS '来源单据过账版本：反审核后重审递增；付款失败重发恒为 0';

-- 建唯一索引前的历史数据校验：
--   1. 原业务分录按 6 键不得重复；
--   2. 同一条原分录不得存在多条有效反向分录。
DO $$
DECLARE
  dup_origin bigint;
  dup_reversal bigint;
BEGIN
  SELECT COUNT(*) INTO dup_origin
  FROM (
    SELECT source_type, source_id, source_item_id, cost_code_id, project_id, posting_version
    FROM erp_project_cost
    WHERE reversal_of IS NULL AND deleted = 0
    GROUP BY source_type, source_id, source_item_id, cost_code_id, project_id, posting_version
    HAVING COUNT(*) > 1
  ) t;
  IF dup_origin > 0 THEN
    RAISE EXCEPTION 'V33: erp_project_cost 存在 % 组重复原业务分录，无法创建 uk_erp_project_cost_origin',
      dup_origin;
  END IF;

  SELECT COUNT(*) INTO dup_reversal
  FROM (
    SELECT reversal_of
    FROM erp_project_cost
    WHERE reversal_of IS NOT NULL AND deleted = 0
    GROUP BY reversal_of
    HAVING COUNT(*) > 1
  ) t;
  IF dup_reversal > 0 THEN
    RAISE EXCEPTION 'V33: erp_project_cost 存在 % 条原分录被多条有效反向分录指向，无法创建 uk_erp_project_cost_reversal',
      dup_reversal;
  END IF;
END $$;

DROP INDEX IF EXISTS uk_erp_project_cost_source;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_project_cost_origin
  ON erp_project_cost (source_type, source_id, source_item_id, cost_code_id, project_id, posting_version)
  WHERE reversal_of IS NULL AND deleted = 0;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_project_cost_reversal
  ON erp_project_cost (reversal_of)
  WHERE reversal_of IS NOT NULL AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 2. erp_fin_other_entry：入成本开关与退赔/退款关联单据
--    include_in_cost：仅 OUT + project_id 非空时允许计入 6 类有效成本；
--    biz_type/biz_id：如 IN + PURCHASE_RETURN 登记供应商退货现金退款。
-- ---------------------------------------------------------------------------

ALTER TABLE erp_fin_other_entry
  ADD COLUMN IF NOT EXISTS include_in_cost bool NOT NULL DEFAULT false,
  ADD COLUMN IF NOT EXISTS cost_type varchar(32) NULL,
  ADD COLUMN IF NOT EXISTS biz_type varchar(32) NULL,
  ADD COLUMN IF NOT EXISTS biz_id int8 NULL;

CREATE INDEX IF NOT EXISTS idx_erp_fin_other_entry_biz
  ON erp_fin_other_entry (biz_type, biz_id)
  WHERE deleted = 0 AND biz_id IS NOT NULL;

COMMENT ON COLUMN erp_fin_other_entry.include_in_cost
  IS '是否计入项目成本：仅 OUT 且 project_id 非空时生效';
COMMENT ON COLUMN erp_fin_other_entry.cost_type
  IS '成本类型：LABOR/MATERIAL/MACHINE/EXPENSE/TAX/OTHER（禁用 SUBCONTRACT/REWORK）';
COMMENT ON COLUMN erp_fin_other_entry.biz_type
  IS '关联单据类型：如 PURCHASE_RETURN 供应商退货现金退款、REWORK_CLAIM 返工赔款';
COMMENT ON COLUMN erp_fin_other_entry.biz_id
  IS '关联单据编号（与 biz_type 配合使用）';

-- ---------------------------------------------------------------------------
-- 3. erp_fin_payment_item：项目归属与来源单号快照
--    保持原唯一索引 uk_erp_fin_payment_item
--      (payment_id, biz_type, biz_id) WHERE deleted = 0 不变。
-- ---------------------------------------------------------------------------

ALTER TABLE erp_fin_payment_item
  ADD COLUMN IF NOT EXISTS project_id int8 NULL,
  ADD COLUMN IF NOT EXISTS biz_no varchar(64) NULL;

CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_item_project
  ON erp_fin_payment_item (project_id);

COMMENT ON COLUMN erp_fin_payment_item.project_id
  IS '项目编号（erp_project.id，可为空；跨项目单据以分摊子表为准）';
COMMENT ON COLUMN erp_fin_payment_item.biz_no
  IS '来源单据号快照，便于付款明细与源单对账';

-- ---------------------------------------------------------------------------
-- 4. erp_fin_payment_item_project：跨项目付款分摊明细
--    写入规则：SUM(amount) == erp_fin_payment_item.amount；
--    allocation_basis：EXACT 精确归属 / PROPORTIONAL 按源单明细净额占比固化。
-- ---------------------------------------------------------------------------

CREATE SEQUENCE IF NOT EXISTS erp_fin_payment_item_project_seq START 1;

CREATE TABLE IF NOT EXISTS erp_fin_payment_item_project (
  id int8 NOT NULL,
  payment_id int8 NOT NULL,
  payment_item_id int8 NOT NULL,
  project_id int8 NOT NULL,
  amount numeric(24,6) NOT NULL,
  allocation_basis varchar(16) NOT NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conname = 'pk_erp_fin_payment_item_project'
      AND conrelid = 'erp_fin_payment_item_project'::regclass
  ) THEN
    ALTER TABLE erp_fin_payment_item_project
      ADD CONSTRAINT pk_erp_fin_payment_item_project PRIMARY KEY (id);
  END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_payment_item_project
  ON erp_fin_payment_item_project (payment_item_id, project_id) WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_item_project_pid
  ON erp_fin_payment_item_project (project_id) WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_fin_payment_item_project_pay
  ON erp_fin_payment_item_project (payment_id) WHERE deleted = 0;

COMMENT ON TABLE erp_fin_payment_item_project
  IS '跨项目付款分摊明细（SUM(amount) 等于付款明细 amount）';
COMMENT ON COLUMN erp_fin_payment_item_project.id IS '分摊明细编号';
COMMENT ON COLUMN erp_fin_payment_item_project.payment_id IS '付款单编号（erp_fin_payment.id）';
COMMENT ON COLUMN erp_fin_payment_item_project.payment_item_id IS '付款明细编号（erp_fin_payment_item.id）';
COMMENT ON COLUMN erp_fin_payment_item_project.project_id IS '项目编号（erp_project.id）';
COMMENT ON COLUMN erp_fin_payment_item_project.amount IS '本项目分摊金额，单位：元';
COMMENT ON COLUMN erp_fin_payment_item_project.allocation_basis
  IS '分摊依据：EXACT 精确归属 / PROPORTIONAL 按源单明细净额占比固化';
COMMENT ON COLUMN erp_fin_payment_item_project.creator IS '创建者';
COMMENT ON COLUMN erp_fin_payment_item_project.create_time IS '创建时间';
COMMENT ON COLUMN erp_fin_payment_item_project.updater IS '更新者';
COMMENT ON COLUMN erp_fin_payment_item_project.update_time IS '更新时间';
COMMENT ON COLUMN erp_fin_payment_item_project.deleted IS '是否删除';

-- ---------------------------------------------------------------------------
-- 5. 字典扩展
--    现有字典类型：erp_expense_category = 717、erp_payment_type = 713、
--    erp_payment_item_biz_type = 719；
--    新增字典类型：747 erp_payable_source_type / 748 erp_payable_status /
--    749 erp_cost_direction；字典数据 3360-3376。
-- ---------------------------------------------------------------------------

-- 5.1 费用分类：机械油料 / 机械维修
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3360, 7, '机械油料', 'MACHINE_FUEL', 'erp_expense_category', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3361, 8, '机械维修', 'MACHINE_REPAIR', 'erp_expense_category', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- 5.2 付款类型：采购付款 / 机械付款
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3362, 8, '采购付款', 'PURCHASE', 'erp_payment_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3363, 9, '机械付款', 'MACHINE', 'erp_payment_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- 5.3 付款明细业务类型：采购入库 / 采购退货 / 机械月结
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3364, 7, '采购入库', 'PURCHASE_IN', 'erp_payment_item_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3365, 8, '采购退货', 'PURCHASE_RETURN', 'erp_payment_item_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3366, 9, '机械月结', 'MACHINE_SETTLEMENT', 'erp_payment_item_biz_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- 5.4 新字典类型：应付来源 / 应付状态 / 成本方向
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (747, '应付来源类型', 'erp_payable_source_type', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (748, '应付状态', 'erp_payable_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time) VALUES (749, '成本方向', 'erp_cost_direction', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL) ON CONFLICT (id) DO NOTHING;

-- 5.5 应付来源类型
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3367, 1, '采购入库', 'PURCHASE_IN', 'erp_payable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3368, 2, '采购退货', 'PURCHASE_RETURN', 'erp_payable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3369, 3, '工资单', 'PAYROLL', 'erp_payable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3370, 4, '报销单', 'REIMBURSE', 'erp_payable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3371, 5, '机械月结', 'MACHINE_SETTLEMENT', 'erp_payable_source_type', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- 5.6 应付状态
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3372, 1, '未付', '0', 'erp_payable_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3373, 2, '部分付款', '10', 'erp_payable_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3374, 3, '已付清', '20', 'erp_payable_status', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- 5.7 成本方向
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3375, 1, '增加成本', '1', 'erp_cost_direction', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3376, 2, '冲减/反冲', '-1', 'erp_cost_direction', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 5.8 字典写入校验：ID 若被其他模块占用，ON CONFLICT DO NOTHING 会静默跳过，
--     此处显式失败，避免权限/下拉缺项。
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text || ':' || v.dict_type || '=' || v.value, ', ')
  INTO missing
  FROM (VALUES
      (3360, 'erp_expense_category', 'MACHINE_FUEL'),
      (3361, 'erp_expense_category', 'MACHINE_REPAIR'),
      (3362, 'erp_payment_type', 'PURCHASE'),
      (3363, 'erp_payment_type', 'MACHINE'),
      (3364, 'erp_payment_item_biz_type', 'PURCHASE_IN'),
      (3365, 'erp_payment_item_biz_type', 'PURCHASE_RETURN'),
      (3366, 'erp_payment_item_biz_type', 'MACHINE_SETTLEMENT'),
      (3367, 'erp_payable_source_type', 'PURCHASE_IN'),
      (3368, 'erp_payable_source_type', 'PURCHASE_RETURN'),
      (3369, 'erp_payable_source_type', 'PAYROLL'),
      (3370, 'erp_payable_source_type', 'REIMBURSE'),
      (3371, 'erp_payable_source_type', 'MACHINE_SETTLEMENT'),
      (3372, 'erp_payable_status', '0'),
      (3373, 'erp_payable_status', '10'),
      (3374, 'erp_payable_status', '20'),
      (3375, 'erp_cost_direction', '1'),
      (3376, 'erp_cost_direction', '-1')
  ) AS v(id, dict_type, value)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_data d
    WHERE d.id = v.id AND d.dict_type = v.dict_type AND d.value = v.value AND d.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V33 字典数据 ID 被占用或属性不符，缺少: %', missing;
  END IF;

  SELECT string_agg(v.id::text || ':' || v.type, ', ') INTO missing
  FROM (VALUES
      (747, 'erp_payable_source_type'),
      (748, 'erp_payable_status'),
      (749, 'erp_cost_direction')
  ) AS v(id, type)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_type t
    WHERE t.id = v.id AND t.type = v.type AND t.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V33 字典类型 ID 被占用或属性不符，缺少: %', missing;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 6. 推进字典序列
-- ---------------------------------------------------------------------------
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
