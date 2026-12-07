-- V48: 统一口径「计价清单」模块（erp_pricing_item）
-- 目标：
--   1. 新建统一口径计价清单表 erp_pricing_item（CONTRACT_IN / CONTRACT_OUT；STANDARD / CUSTOM；11 大精细分类）；
--   2. 下游 erp_fin_measurement_item / erp_eng_change_order_item / erp_eng_rework_item 新增 pricing_item_id 并回填；
--   3. 迁移存量 erp_eng_quota -> CONTRACT_OUT，初始化存量 erp_boq_item(WORK/CONTRACT) -> CONTRACT_IN；
--   4. 注册字典（768/769/770）与「项目管理 -> 计价清单」菜单（31660–31665），隐藏旧「定额清单」（31603）。

-- ---------------------------------------------------------------------------
-- 1. 计价清单表 erp_pricing_item
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_pricing_item_seq START 1;

CREATE TABLE IF NOT EXISTS erp_pricing_item (
  id int8 NOT NULL,
  project_id int8 NOT NULL DEFAULT 0,
  contract_id int8 NOT NULL DEFAULT 0,
  scope_type varchar(16) NOT NULL,
  spec_mode varchar(16) NOT NULL,
  boq_item_id int8 NULL,
  legacy_quota_id int8 NULL,
  code varchar(64) NOT NULL,
  category varchar(32) NOT NULL,
  name varchar(256) NOT NULL,
  material varchar(64) NOT NULL DEFAULT '',
  material_grade varchar(64) NOT NULL DEFAULT '',
  conn_method varchar(64) NOT NULL DEFAULT '',
  dn varchar(32) NOT NULL DEFAULT '',
  description varchar(500) NOT NULL DEFAULT '',
  unit varchar(32) NOT NULL DEFAULT '',
  quantity numeric(24,6) NOT NULL DEFAULT 0,
  unit_price numeric(24,6) NOT NULL DEFAULT 0,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  measured_quantity numeric(24,6) NOT NULL DEFAULT 0,
  measured_amount numeric(24,6) NOT NULL DEFAULT 0,
  ext1 varchar(128) NOT NULL DEFAULT '',
  ext2 varchar(128) NOT NULL DEFAULT '',
  sort int4 NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 0,
  remark varchar(500) NOT NULL DEFAULT '',
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);

ALTER TABLE erp_pricing_item DROP CONSTRAINT IF EXISTS pk_erp_pricing_item;
ALTER TABLE erp_pricing_item ADD CONSTRAINT pk_erp_pricing_item PRIMARY KEY (id);

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_pricing_item_boq
  ON erp_pricing_item (boq_item_id)
  WHERE deleted = 0 AND boq_item_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_pricing_item_legacy_quota
  ON erp_pricing_item (legacy_quota_id)
  WHERE deleted = 0 AND legacy_quota_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_pricing_item_out_code
  ON erp_pricing_item (contract_id, code, description)
  WHERE deleted = 0 AND scope_type = 'CONTRACT_OUT';

CREATE INDEX IF NOT EXISTS idx_erp_pricing_item_proj_cat
  ON erp_pricing_item (project_id, contract_id, scope_type, spec_mode, category)
  WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_pricing_item_filter
  ON erp_pricing_item (category, material, conn_method, dn)
  WHERE deleted = 0;

ALTER TABLE erp_pricing_item DROP CONSTRAINT IF EXISTS chk_erp_pricing_item_vals;
ALTER TABLE erp_pricing_item ADD CONSTRAINT chk_erp_pricing_item_vals
  CHECK (unit_price >= 0 AND quantity >= 0);

ALTER TABLE erp_pricing_item DROP CONSTRAINT IF EXISTS chk_erp_pricing_item_scope;
ALTER TABLE erp_pricing_item ADD CONSTRAINT chk_erp_pricing_item_scope
  CHECK (scope_type IN ('CONTRACT_IN', 'CONTRACT_OUT'));

ALTER TABLE erp_pricing_item DROP CONSTRAINT IF EXISTS chk_erp_pricing_item_spec_mode;
ALTER TABLE erp_pricing_item ADD CONSTRAINT chk_erp_pricing_item_spec_mode
  CHECK (spec_mode IN ('STANDARD', 'CUSTOM'));

COMMENT ON TABLE erp_pricing_item IS '统一口径计价清单（合同内/合同外，统一口径/非标）';
COMMENT ON COLUMN erp_pricing_item.scope_type IS '范围标签：CONTRACT_IN 合同内 / CONTRACT_OUT 合同外';
COMMENT ON COLUMN erp_pricing_item.spec_mode IS '口径模式：STANDARD 统一口径 / CUSTOM 非标';
COMMENT ON COLUMN erp_pricing_item.boq_item_id IS '来源合同清单项编号（仅 CONTRACT_IN，只读溯源不改原表）';
COMMENT ON COLUMN erp_pricing_item.legacy_quota_id IS '历史定额迁移溯源编号（erp_eng_quota.id）';
COMMENT ON COLUMN erp_pricing_item.material IS '材质大类：碳钢 / 不锈钢 / PP / PPR / UPVC 等';
COMMENT ON COLUMN erp_pricing_item.material_grade IS '材质牌号：20# / 304 / 316L / Q235B 等';
COMMENT ON COLUMN erp_pricing_item.conn_method IS '连接方式：电弧焊 / 氩电联焊 / 法兰连接 / 热风焊 / 热熔连接 / 螺纹连接 等';
COMMENT ON COLUMN erp_pricing_item.dn IS '公称直径（双径取大值，如 65/100mm -> 100mm）';
COMMENT ON COLUMN erp_pricing_item.description IS '原规格说明/工作描述（如：夹套管-低压不锈钢氩电联焊直径65/100mm内）';

-- ---------------------------------------------------------------------------
-- 2. 下游明细表新增 pricing_item_id
-- ---------------------------------------------------------------------------
ALTER TABLE erp_fin_measurement_item ADD COLUMN IF NOT EXISTS pricing_item_id int8 NULL;
ALTER TABLE erp_eng_change_order_item ADD COLUMN IF NOT EXISTS pricing_item_id int8 NULL;
ALTER TABLE erp_eng_rework_item ADD COLUMN IF NOT EXISTS pricing_item_id int8 NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_measurement_item_pricing
  ON erp_fin_measurement_item (measurement_id, work_category, pricing_item_id)
  WHERE deleted = 0 AND pricing_item_id IS NOT NULL AND source_doc_id IS NULL;

CREATE INDEX IF NOT EXISTS idx_erp_fin_measurement_item_pricing
  ON erp_fin_measurement_item (pricing_item_id)
  WHERE deleted = 0 AND pricing_item_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_erp_eng_change_order_item_pricing
  ON erp_eng_change_order_item (pricing_item_id)
  WHERE deleted = 0 AND pricing_item_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_erp_eng_rework_item_pricing
  ON erp_eng_rework_item (pricing_item_id)
  WHERE deleted = 0 AND pricing_item_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- 3. 存量数据迁移：旧 erp_eng_quota -> CONTRACT_OUT；存量 erp_boq_item -> CONTRACT_IN
-- ---------------------------------------------------------------------------
INSERT INTO erp_pricing_item (
  id, project_id, contract_id, scope_type, spec_mode, boq_item_id, legacy_quota_id,
  code, category, name, material, material_grade, conn_method, dn, description,
  unit, quantity, unit_price, amount, measured_quantity, measured_amount,
  ext1, ext2, sort, status, remark,
  creator, create_time, updater, update_time, deleted
)
SELECT
  nextval('erp_pricing_item_seq'),
  COALESCE(q.project_id, 0),
  COALESCE(q.contract_id, 0),
  'CONTRACT_OUT',
  'CUSTOM',
  NULL,
  q.id,
  COALESCE(NULLIF(TRIM(q.code), ''), 'DE-' || q.id::text),
  CASE
    WHEN q.category IN ('ELECTRIC_INSTRUMENT', 'EQUIPMENT', 'OTHER') THEN q.category
    ELSE 'OTHER'
  END,
  COALESCE(NULLIF(TRIM(q.name), ''), q.code),
  COALESCE(TRIM(q.material), ''),
  '',
  '',
  '',
  COALESCE(NULLIF(TRIM(q.spec), ''), COALESCE(TRIM(q.name), '')),
  COALESCE(TRIM(q.unit), ''),
  GREATEST(COALESCE(q.quantity, 0), 0),
  GREATEST(COALESCE(q.unit_price, 0), 0),
  GREATEST(COALESCE(q.amount, COALESCE(q.quantity, 0) * COALESCE(q.unit_price, 0)), 0),
  GREATEST(COALESCE(q.measured_quantity, 0), 0),
  GREATEST(COALESCE(q.measured_amount, 0), 0),
  '',
  '',
  COALESCE(q.sort, 0),
  CASE WHEN COALESCE(q.status, 0) = 0 THEN 0 ELSE 1 END,
  COALESCE(q.remark, ''),
  COALESCE(NULLIF(q.creator, ''), 'flyway'),
  COALESCE(q.create_time, CURRENT_TIMESTAMP),
  'flyway',
  CURRENT_TIMESTAMP,
  0
FROM erp_eng_quota q
WHERE q.deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM erp_pricing_item p
    WHERE p.legacy_quota_id = q.id AND p.deleted = 0
  );

-- 存量合同清单（WORK + CONTRACT，排除 0 量 0 价子构成行如 QT-0001-01..11）初始化为 CONTRACT_IN
INSERT INTO erp_pricing_item (
  id, project_id, contract_id, scope_type, spec_mode, boq_item_id, legacy_quota_id,
  code, category, name, material, material_grade, conn_method, dn, description,
  unit, quantity, unit_price, amount, measured_quantity, measured_amount,
  ext1, ext2, sort, status, remark,
  creator, create_time, updater, update_time, deleted
)
SELECT
  nextval('erp_pricing_item_seq'),
  COALESCE(b.project_id, 0),
  COALESCE(b.contract_id, 0),
  'CONTRACT_IN',
  parsed.spec_mode,
  b.id,
  NULL,
  COALESCE(NULLIF(TRIM(b.item_code), ''), COALESCE(NULLIF(TRIM(b.no), ''), 'QD-' || b.id::text)),
  parsed.category,
  parsed.std_name,
  parsed.std_material,
  parsed.std_grade,
  parsed.conn_method,
  parsed.dn,
  parsed.description,
  COALESCE(TRIM(b.unit), ''),
  GREATEST(COALESCE(b.quantity, 0), 0),
  GREATEST(COALESCE(b.unit_price, 0), 0),
  GREATEST(COALESCE(b.amount, COALESCE(b.quantity, 0) * COALESCE(b.unit_price, 0)), 0),
  GREATEST(COALESCE(b.measured_quantity, 0), 0),
  GREATEST(COALESCE(b.measured_amount, 0), 0),
  COALESCE(b.ext1, ''),
  COALESCE(b.ext2, ''),
  COALESCE(b.sort, 0),
  CASE WHEN COALESCE(b.status, 0) = 0 THEN 0 ELSE 1 END,
  COALESCE(b.remark, ''),
  COALESCE(NULLIF(b.creator, ''), 'flyway'),
  COALESCE(b.create_time, CURRENT_TIMESTAMP),
  'flyway',
  CURRENT_TIMESTAMP,
  0
FROM erp_boq_item b
CROSS JOIN LATERAL (
  SELECT
    TRIM(COALESCE(b.category, 'OTHER')) AS raw_cat,
    TRIM(COALESCE(b.item_name, '')) AS raw_name,
    TRIM(COALESCE(b.spec, '')) AS raw_spec,
    TRIM(COALESCE(b.material, '')) AS raw_mat,
    TRIM(COALESCE(b.group_name, '')) AS raw_grp
) AS raw
CROSS JOIN LATERAL (
  SELECT
    CASE
      WHEN raw.raw_cat = 'ELECTRIC_INSTRUMENT' THEN 'ELECTRIC_INSTRUMENT'
      WHEN raw.raw_cat = 'EQUIPMENT' THEN 'EQUIPMENT'
      WHEN raw.raw_cat = 'OTHER' THEN
        CASE
          WHEN raw.raw_name LIKE '%UPVC%' AND (raw.raw_name LIKE '%三通%' OR raw.raw_name LIKE '%弯头%' OR raw.raw_name LIKE '%管件%')
            THEN 'LOW_PRESSURE_FITTING'
          WHEN raw.raw_name LIKE '%UPVC%' AND raw.raw_name LIKE '%管%'
            THEN 'LOW_PRESSURE_PIPE'
          ELSE 'OTHER'
        END
      WHEN raw.raw_cat IN ('LOW_PRESSURE', 'NON_METAL') THEN
        CASE
          WHEN raw.raw_name LIKE '%拍片%' OR raw.raw_name LIKE '%支架%' THEN 'OTHER'
          WHEN raw.raw_name LIKE '%法兰%' THEN 'LOW_PRESSURE_FLANGE'
          WHEN raw.raw_name LIKE '%阀%' THEN 'LOW_PRESSURE_VALVE'
          WHEN raw.raw_name LIKE '%管件%' OR raw.raw_name LIKE '%弯头%' OR raw.raw_name LIKE '%三通%' THEN 'LOW_PRESSURE_FITTING'
          WHEN raw.raw_name LIKE '%管%' THEN 'LOW_PRESSURE_PIPE'
          ELSE 'OTHER'
        END
      WHEN raw.raw_cat = 'MID_PRESSURE' THEN
        CASE
          WHEN raw.raw_name LIKE '%法兰%' THEN 'MID_PRESSURE_FLANGE'
          WHEN raw.raw_name LIKE '%阀%' THEN 'MID_PRESSURE_VALVE'
          WHEN raw.raw_name LIKE '%管件%' OR raw.raw_name LIKE '%弯头%' OR raw.raw_name LIKE '%三通%' THEN 'MID_PRESSURE_FITTING'
          WHEN raw.raw_name LIKE '%管%' THEN 'MID_PRESSURE_PIPE'
          ELSE 'OTHER'
        END
      ELSE 'OTHER'
    END AS category
) AS cat_res
CROSS JOIN LATERAL (
  SELECT
    cat_res.category,
    CASE
      WHEN cat_res.category IN (
        'LOW_PRESSURE_PIPE', 'LOW_PRESSURE_FLANGE', 'LOW_PRESSURE_VALVE', 'LOW_PRESSURE_FITTING',
        'MID_PRESSURE_PIPE', 'MID_PRESSURE_FLANGE', 'MID_PRESSURE_VALVE', 'MID_PRESSURE_FITTING'
      ) THEN 'STANDARD'
      ELSE 'CUSTOM'
    END AS spec_mode,
    CASE
      WHEN raw.raw_name = '无缝管' THEN '无缝钢管'
      WHEN raw.raw_name = '法兰' AND raw.raw_spec LIKE '%WN%' THEN '对焊法兰(WN)'
      WHEN raw.raw_name = '法兰' AND (raw.raw_spec LIKE '%PL%' OR raw.raw_spec LIKE '%SO%') THEN '平焊法兰(PL/SO)'
      WHEN raw.raw_name = '管件' AND raw.raw_spec LIKE '%弯头%' AND raw.raw_spec LIKE '%三通%' THEN '弯头三通'
      ELSE raw.raw_name
    END AS std_name,
    CASE
      WHEN UPPER(raw.raw_mat) IN ('20#', 'Q235B', 'Q235') THEN '碳钢'
      WHEN UPPER(raw.raw_mat) IN ('304', '316L', '316', '304L') THEN '不锈钢'
      WHEN raw.raw_mat = '2205' THEN '双相不锈钢'
      WHEN UPPER(raw.raw_mat) IN ('PP', 'PPR', 'UPVC') THEN UPPER(raw.raw_mat)
      WHEN raw.raw_mat = '' AND raw.raw_spec LIKE '%碳钢%' THEN '碳钢'
      WHEN raw.raw_mat = '' AND raw.raw_spec LIKE '%不锈钢%' THEN '不锈钢'
      ELSE raw.raw_mat
    END AS std_material,
    CASE
      WHEN UPPER(raw.raw_mat) = '20#' THEN '20#'
      WHEN UPPER(raw.raw_mat) = 'Q235B' THEN 'Q235B'
      WHEN UPPER(raw.raw_mat) IN ('304', '316L', '316', '304L', '2205', 'PP', 'PPR', 'UPVC') THEN UPPER(raw.raw_mat)
      ELSE ''
    END AS std_grade,
    CASE
      WHEN raw.raw_spec LIKE '%氩电联焊%' OR raw.raw_grp LIKE '%氩电联焊%' THEN '氩电联焊'
      WHEN raw.raw_spec LIKE '%电弧焊%' OR raw.raw_grp LIKE '%电弧焊%' THEN '电弧焊'
      WHEN raw.raw_spec LIKE '%热风焊%' OR raw.raw_grp LIKE '%热风焊%' THEN '热风焊'
      WHEN raw.raw_spec LIKE '%热熔连接%' OR raw.raw_spec LIKE '%热熔%' OR raw.raw_grp LIKE '%热熔%' THEN '热熔连接'
      WHEN raw.raw_spec LIKE '%法兰连接%' THEN '法兰连接'
      WHEN raw.raw_spec LIKE '%螺纹连接%' OR raw.raw_spec LIKE '%螺纹%' OR raw.raw_grp LIKE '%螺纹%' THEN '螺纹连接'
      WHEN raw.raw_spec LIKE '%丝接%' THEN '丝接'
      WHEN raw.raw_spec LIKE '%粘接%' THEN '粘接'
      ELSE ''
    END AS conn_method,
    CASE
      WHEN cat_res.category NOT IN (
        'LOW_PRESSURE_PIPE', 'LOW_PRESSURE_FLANGE', 'LOW_PRESSURE_VALVE', 'LOW_PRESSURE_FITTING',
        'MID_PRESSURE_PIPE', 'MID_PRESSURE_FLANGE', 'MID_PRESSURE_VALVE', 'MID_PRESSURE_FITTING'
      ) THEN ''
      WHEN raw.raw_spec ~ '(\d+)\s*/\s*(\d+)\s*mm' THEN
        GREATEST(
          (regexp_match(raw.raw_spec, '(\d+)\s*/\s*(\d+)\s*mm'))[1]::int,
          (regexp_match(raw.raw_spec, '(\d+)\s*/\s*(\d+)\s*mm'))[2]::int
        )::text || 'mm'
      WHEN raw.raw_spec ~ '直径\s*(\d+)\s*mm' THEN
        (regexp_match(raw.raw_spec, '直径\s*(\d+)\s*mm'))[1] || 'mm'
      WHEN raw.raw_spec ~* 'DN\s*(\d+)' THEN
        (regexp_match(raw.raw_spec, 'DN\s*(\d+)', 'i'))[1] || 'mm'
      ELSE ''
    END AS dn,
    CASE
      WHEN raw.raw_spec <> '' THEN raw.raw_name || '-' || raw.raw_spec
      ELSE raw.raw_name
    END AS description
) AS parsed
WHERE b.deleted = 0
  AND COALESCE(b.item_type, 'WORK') = 'WORK'
  AND COALESCE(b.material_source, 'CONTRACT') = 'CONTRACT'
  AND NOT (COALESCE(b.parent_id, 0) > 0 AND COALESCE(b.quantity, 0) = 0 AND COALESCE(b.unit_price, 0) = 0)
  AND NOT EXISTS (
    SELECT 1 FROM erp_pricing_item p
    WHERE p.boq_item_id = b.id AND p.deleted = 0
  );

-- 回填下游明细 pricing_item_id（兼容历史行）
UPDATE erp_fin_measurement_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND p.deleted = 0
  AND (
    (i.boq_item_id IS NOT NULL AND p.boq_item_id = i.boq_item_id)
    OR (i.boq_item_id IS NULL AND i.quota_id IS NOT NULL AND p.legacy_quota_id = i.quota_id)
  );

UPDATE erp_eng_change_order_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND p.deleted = 0
  AND (
    (i.boq_item_id IS NOT NULL AND p.boq_item_id = i.boq_item_id)
    OR (i.boq_item_id IS NULL AND i.quota_id IS NOT NULL AND p.legacy_quota_id = i.quota_id)
  );

UPDATE erp_eng_rework_item i
SET pricing_item_id = p.id
FROM erp_pricing_item p
WHERE i.deleted = 0
  AND i.pricing_item_id IS NULL
  AND p.deleted = 0
  AND (
    (i.boq_item_id IS NOT NULL AND p.boq_item_id = i.boq_item_id)
    OR (i.boq_item_id IS NULL AND i.quota_id IS NOT NULL AND p.legacy_quota_id = i.quota_id)
  );

SELECT setval('erp_pricing_item_seq', COALESCE((SELECT MAX(id) FROM erp_pricing_item), 1), true);

-- ---------------------------------------------------------------------------
-- 4. 字典 768–770 / 3510–3524
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES
  (768, '计价清单分类', 'erp_pricing_category', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
  (769, '计价清单范围', 'erp_pricing_scope', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
  (770, '计价口径模式', 'erp_pricing_spec_mode', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted)
VALUES
  (3510, 1, '低压管道', 'LOW_PRESSURE_PIPE', 'erp_pricing_category', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3511, 2, '低压法兰', 'LOW_PRESSURE_FLANGE', 'erp_pricing_category', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3512, 3, '低压阀门', 'LOW_PRESSURE_VALVE', 'erp_pricing_category', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3513, 4, '低压管件', 'LOW_PRESSURE_FITTING', 'erp_pricing_category', 0, 'processing', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3514, 5, '中压管道', 'MID_PRESSURE_PIPE', 'erp_pricing_category', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3515, 6, '中压法兰', 'MID_PRESSURE_FLANGE', 'erp_pricing_category', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3516, 7, '中压阀门', 'MID_PRESSURE_VALVE', 'erp_pricing_category', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3517, 8, '中压管件', 'MID_PRESSURE_FITTING', 'erp_pricing_category', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3518, 9, '电气仪表', 'ELECTRIC_INSTRUMENT', 'erp_pricing_category', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3519, 10, '设备', 'EQUIPMENT', 'erp_pricing_category', 0, 'info', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3520, 11, '其他', 'OTHER', 'erp_pricing_category', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3521, 1, '合同内', 'CONTRACT_IN', 'erp_pricing_scope', 0, 'primary', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3522, 2, '合同外', 'CONTRACT_OUT', 'erp_pricing_scope', 0, 'warning', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3523, 1, '统一口径', 'STANDARD', 'erp_pricing_spec_mode', 0, 'success', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3524, 2, '非标', 'CUSTOM', 'erp_pricing_spec_mode', 0, 'default', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 5. 菜单 31660–31665（项目管理 31000 下）+ 隐藏旧定额清单 31603
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31660, '计价清单', 'erp:pricing:query', 2, 25, 31000, 'pricing', 'ep:price-tag',
   'erp/construction/finance/pricing/index', 'ErpConstructionFinancePricing',
   0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31661, '计价清单查询', 'erp:pricing:query', 3, 1, 31660, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31662, '计价清单同步', 'erp:pricing:sync', 3, 2, 31660, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31663, '计价清单新增', 'erp:pricing:create', 3, 3, 31660, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31664, '计价清单修改', 'erp:pricing:update', 3, 4, 31660, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31665, '计价清单删除', 'erp:pricing:delete', 3, 5, 31660, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 隐藏旧「定额清单」菜单 31603（保留权限与表结构兼容历史接口）
UPDATE system_menu
SET visible = false,
    status = 1,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31603 AND deleted = 0;

-- 授权角色 1 与 300
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31660), (1, 31661), (1, 31662), (1, 31663), (1, 31664), (1, 31665),
        (300, 31660), (300, 31661), (300, 31662), (300, 31663), (300, 31664), (300, 31665)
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

SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31665), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);

-- ---------------------------------------------------------------------------
-- 6. 迁移自检
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.tables t
    WHERE t.table_schema = current_schema() AND t.table_name = 'erp_pricing_item'
  ) THEN
    RAISE EXCEPTION 'V48 缺少表 erp_pricing_item';
  END IF;

  SELECT string_agg(v.id::text || ':' || v.parent_id::text, ', ') INTO missing
  FROM (VALUES
    (31660, 31000, 2::int2, 'ErpConstructionFinancePricing'),
    (31661, 31660, 3::int2, NULL),
    (31662, 31660, 3::int2, NULL),
    (31663, 31660, 3::int2, NULL),
    (31664, 31660, 3::int2, NULL),
    (31665, 31660, 3::int2, NULL)
  ) AS v(id, parent_id, type, component_name)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = v.id AND m.deleted = 0
      AND m.parent_id = v.parent_id
      AND m.type = v.type
      AND (v.component_name IS NULL OR m.component_name = v.component_name)
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V48 菜单校验失败: %', missing;
  END IF;

  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (768), (769), (770)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_dict_type t WHERE t.id = v.id AND t.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V48 字典类型校验失败: %', missing;
  END IF;
END $$;
