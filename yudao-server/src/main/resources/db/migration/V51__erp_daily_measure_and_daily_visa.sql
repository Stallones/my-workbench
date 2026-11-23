-- =============================================================================
-- V51: 每日计量 + 每日签证简化（含可选工人子表）+ 隐藏返工管理
--
-- 1. 新建 erp_eng_daily_measure / erp_eng_daily_measure_item（1A 装新扣库存 / 2A 灵活拆除）；
-- 2. 扩展 erp_eng_change_order（work_content/worker_count/work_hours/hourly_rate/image_urls）
--    并新建可选工人子表 erp_eng_change_order_worker；
-- 3. 注册字典（771, 3530–3535）、新增「每日计量」（31670–31676）、重命名「每日签证」（31601）、
--    隐藏「返工管理」（31602, 31615–31619）。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验
-- ---------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.tables
                 WHERE table_schema = current_schema() AND table_name = 'erp_eng_change_order') THEN
    RAISE EXCEPTION 'V51 缺少表 erp_eng_change_order，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31500 AND deleted = 0) THEN
    RAISE EXCEPTION 'V51 缺少工程管理目录 31500，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31601 AND deleted = 0) THEN
    RAISE EXCEPTION 'V51 缺少签证菜单 31601，已停止迁移';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 每日计量主表 erp_eng_daily_measure 与明细表 erp_eng_daily_measure_item
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_eng_daily_measure_seq START 1;
CREATE TABLE IF NOT EXISTS erp_eng_daily_measure (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  project_id int8 NOT NULL,
  contract_id int8 NOT NULL,
  warehouse_id int8 NOT NULL,
  measure_date date NOT NULL,
  period_ym varchar(7) NOT NULL,
  new_install_amount numeric(24,6) NOT NULL DEFAULT 0,
  demolition_amount numeric(24,6) NOT NULL DEFAULT 0,
  total_amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  measurement_id int8 NULL,
  stock_posting_version int4 NULL,
  confirm_time timestamp NULL,
  confirmed_by varchar(64) NOT NULL DEFAULT '',
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

ALTER TABLE erp_eng_daily_measure DROP CONSTRAINT IF EXISTS pk_erp_eng_daily_measure;
ALTER TABLE erp_eng_daily_measure ADD CONSTRAINT pk_erp_eng_daily_measure PRIMARY KEY (id);

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_eng_daily_measure_no
  ON erp_eng_daily_measure (no)
  WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_eng_daily_measure_pool
  ON erp_eng_daily_measure (contract_id, status, measurement_id)
  WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_eng_daily_measure_proj_date
  ON erp_eng_daily_measure (project_id, measure_date)
  WHERE deleted = 0;

ALTER TABLE erp_eng_daily_measure DROP CONSTRAINT IF EXISTS chk_erp_eng_daily_measure_sum;
ALTER TABLE erp_eng_daily_measure ADD CONSTRAINT chk_erp_eng_daily_measure_sum
  CHECK (total_amount = new_install_amount + demolition_amount
    AND new_install_amount >= 0
    AND demolition_amount >= 0);

COMMENT ON TABLE erp_eng_daily_measure IS '每日计量单头（装新确认实时扣甲供库存，拆除不扣库存，月度整单勾选）';
COMMENT ON COLUMN erp_eng_daily_measure.stock_posting_version IS '确认扣减甲供库存过账版本号，反确认/作废用于精确红冲';

CREATE SEQUENCE IF NOT EXISTS erp_eng_daily_measure_item_seq START 1;
CREATE TABLE IF NOT EXISTS erp_eng_daily_measure_item (
  id int8 NOT NULL,
  daily_measure_id int8 NOT NULL,
  project_id int8 NOT NULL,
  work_category varchar(16) NOT NULL,
  source_mode varchar(16) NOT NULL DEFAULT 'PRICING',
  pricing_item_id int8 NULL,
  boq_item_id int8 NULL,
  category varchar(32) NOT NULL DEFAULT '',
  item_code varchar(64) NOT NULL DEFAULT '',
  item_name varchar(256) NOT NULL,
  material varchar(64) NOT NULL DEFAULT '',
  material_grade varchar(64) NOT NULL DEFAULT '',
  conn_method varchar(64) NOT NULL DEFAULT '',
  dn varchar(32) NOT NULL DEFAULT '',
  spec varchar(256) NOT NULL DEFAULT '',
  unit varchar(32) NOT NULL DEFAULT '',
  available_stock numeric(24,6) NULL,
  quantity numeric(24,6) NOT NULL,
  base_unit_price numeric(24,6) NOT NULL DEFAULT 0,
  price_factor numeric(12,6) NOT NULL DEFAULT 1,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

ALTER TABLE erp_eng_daily_measure_item DROP CONSTRAINT IF EXISTS pk_erp_eng_daily_measure_item;
ALTER TABLE erp_eng_daily_measure_item ADD CONSTRAINT pk_erp_eng_daily_measure_item PRIMARY KEY (id);

CREATE INDEX IF NOT EXISTS idx_erp_eng_daily_measure_item_did
  ON erp_eng_daily_measure_item (daily_measure_id)
  WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_eng_daily_measure_item_pricing
  ON erp_eng_daily_measure_item (pricing_item_id)
  WHERE deleted = 0 AND pricing_item_id IS NOT NULL;

ALTER TABLE erp_eng_daily_measure_item DROP CONSTRAINT IF EXISTS chk_erp_eng_daily_measure_item_vals;
ALTER TABLE erp_eng_daily_measure_item ADD CONSTRAINT chk_erp_eng_daily_measure_item_vals
  CHECK (work_category IN ('NEW_INSTALL', 'DEMOLITION')
    AND source_mode IN ('PRICING', 'CUSTOM')
    AND quantity > 0
    AND price_factor >= 0
    AND unit_price >= 0);

COMMENT ON TABLE erp_eng_daily_measure_item IS '每日计量明细（装新 NEW_INSTALL 必选计价清单；拆除 DEMOLITION 支持清单系数或非标自填）';

-- ---------------------------------------------------------------------------
-- 2. 扩展每日签证主表 erp_eng_change_order + 新建可选工人子表 erp_eng_change_order_worker
-- ---------------------------------------------------------------------------
ALTER TABLE erp_eng_change_order ADD COLUMN IF NOT EXISTS work_content varchar(2000) NOT NULL DEFAULT '';
ALTER TABLE erp_eng_change_order ADD COLUMN IF NOT EXISTS worker_count numeric(10,2) NULL;
ALTER TABLE erp_eng_change_order ADD COLUMN IF NOT EXISTS work_hours numeric(12,2) NULL;
ALTER TABLE erp_eng_change_order ADD COLUMN IF NOT EXISTS hourly_rate numeric(24,6) NULL;
ALTER TABLE erp_eng_change_order ADD COLUMN IF NOT EXISTS image_urls text NOT NULL DEFAULT '[]';

UPDATE erp_eng_change_order
SET work_content = CASE WHEN COALESCE(reason, '') <> '' THEN reason ELSE title END
WHERE COALESCE(work_content, '') = ''
  AND (COALESCE(reason, '') <> '' OR COALESCE(title, '') <> '');

COMMENT ON COLUMN erp_eng_change_order.work_content IS '每日签证工作内容';
COMMENT ON COLUMN erp_eng_change_order.worker_count IS '工人数（主表计量优先）';
COMMENT ON COLUMN erp_eng_change_order.work_hours IS '总工时（小时，主表计量优先）';
COMMENT ON COLUMN erp_eng_change_order.hourly_rate IS '工时单价快照（选填）';
COMMENT ON COLUMN erp_eng_change_order.image_urls IS '现场签证图片 URL 列表（JSON 数组）';

CREATE SEQUENCE IF NOT EXISTS erp_eng_change_order_worker_seq START 1;
CREATE TABLE IF NOT EXISTS erp_eng_change_order_worker (
  id int8 NOT NULL,
  change_order_id int8 NOT NULL,
  project_id int8 NOT NULL,
  worker_id int8 NULL,
  worker_name varchar(64) NOT NULL DEFAULT '',
  work_type_name varchar(64) NOT NULL DEFAULT '',
  work_hours numeric(12,2) NOT NULL DEFAULT 0,
  hourly_rate numeric(24,6) NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

ALTER TABLE erp_eng_change_order_worker DROP CONSTRAINT IF EXISTS pk_erp_eng_change_order_worker;
ALTER TABLE erp_eng_change_order_worker ADD CONSTRAINT pk_erp_eng_change_order_worker PRIMARY KEY (id);

CREATE INDEX IF NOT EXISTS idx_erp_eng_change_order_worker_cid
  ON erp_eng_change_order_worker (change_order_id)
  WHERE deleted = 0;

COMMENT ON TABLE erp_eng_change_order_worker IS '每日签证可选工人档案明细（仅辅助记录/参考，主表计量优先）';

-- ---------------------------------------------------------------------------
-- 3. 字典与菜单
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (771, '每日计量单状态', 'erp_eng_daily_measure_status', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted)
VALUES
  (3530, 9,  '每日计量消耗',       'DAILY_MEASURE', 'erp_stock_source_type',        0, '',        '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3531, 35, '每日计量消耗',       '140',           'erp_stock_biz_type',           0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3532, 36, '每日计量消耗（作废）', '141',           'erp_stock_biz_type',           0, '',        '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3533, 1,  '草稿',               '0',             'erp_eng_daily_measure_status', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3534, 2,  '已确认',             '10',            'erp_eng_daily_measure_status', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3535, 3,  '已作废',             '40',            'erp_eng_daily_measure_status', 0, 'error',   '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 隐藏「返工管理」31602 及其按钮 31615–31619
UPDATE system_menu
SET visible     = false,
    status      = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id IN (31602, 31615, 31616, 31617, 31618, 31619)
  AND deleted = 0;

-- 「签证变更」31601 更名「每日签证」，排序 50
UPDATE system_menu
SET name        = '每日签证',
    parent_id   = 31500,
    sort        = 50,
    visible     = true,
    status      = 0,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31601
  AND deleted = 0;

-- 新增「每日计量」31670 及按钮 31671–31676
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31670, '每日计量', 'erp:daily-measure:query', 2, 40, 31500, 'daily-measure', 'ep:calendar',
   'erp/construction/engineering/daily-measure/index', 'ErpConstructionEngDailyMeasure',
   0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31671, '每日计量查询', 'erp:daily-measure:query', 3, 1, 31670, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31672, '每日计量新增', 'erp:daily-measure:create', 3, 2, 31670, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31673, '每日计量修改', 'erp:daily-measure:update', 3, 3, 31670, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31674, '每日计量删除', 'erp:daily-measure:delete', 3, 4, 31670, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31675, '每日计量确认', 'erp:daily-measure:confirm', 3, 5, 31670, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31676, '每日计量作废', 'erp:daily-measure:void', 3, 6, 31670, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 授权角色 1 / 300
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31670), (1, 31671), (1, 31672), (1, 31673), (1, 31674), (1, 31675), (1, 31676),
        (300, 31670), (300, 31671), (300, 31672), (300, 31673), (300, 31674), (300, 31675), (300, 31676)
    ) AS v(role_id, menu_id)
    WHERE EXISTS (
        SELECT 1 FROM system_menu m WHERE m.id = v.menu_id AND m.deleted = 0
    )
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

SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31676), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 771), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 3535), true);

-- ---------------------------------------------------------------------------
-- 4. 迁移自检
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(t_name, ', ') INTO missing
  FROM (VALUES ('erp_eng_daily_measure'), ('erp_eng_daily_measure_item'), ('erp_eng_change_order_worker')) AS v(t_name)
  WHERE NOT EXISTS (
    SELECT 1 FROM information_schema.tables t
    WHERE t.table_schema = current_schema() AND t.table_name = v.t_name
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V51 缺少表: %', missing;
  END IF;

  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (31670), (31671), (31672), (31673), (31674), (31675), (31676)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m WHERE m.id = v.id AND m.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V51 缺少菜单: %', missing;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = 31602 AND m.deleted = 0 AND m.visible = false AND m.status = 1
  ) THEN
    RAISE EXCEPTION 'V51 返工菜单 31602 未正确隐藏';
  END IF;
END $$;
