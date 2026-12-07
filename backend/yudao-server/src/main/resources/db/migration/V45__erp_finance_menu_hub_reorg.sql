-- =============================================================================
-- V45: 财务管理菜单重组（16 页 → 9 页高信息密度平铺）
--
-- 依据：ERP 财务管理优化细化设计（V44 / V45）。
-- 1. 隐藏 31045/31046/31047/31031 四个不使用冗余页。
-- 2. 隐藏被 Hub 复用的原独立入口 31042/31043/31044/31502/31022/31503/31504，
--    保留其下所有按钮权限。
-- 3. 新增聚合页 31650/31651/31652 与发票与税费页 31653（含按钮 31654–31658）。
-- 4. 财务管理最终 9 个可见菜单统一 sort = 1..9。
--
-- 幂等：菜单 ON CONFLICT DO NOTHING；visible/sort 幂等 UPDATE；
--       授权按 role_id + menu_id 判重。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31020 AND deleted = 0) THEN
    RAISE EXCEPTION 'V45 缺少财务管理目录 31020，已停止迁移';
  END IF;

  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES (637), (680), (31015), (31021), (31022), (31023),
               (31031), (31042), (31043), (31044), (31045), (31046),
               (31047), (31502), (31503), (31504)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m WHERE m.id = v.id AND m.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V45 缺少财务菜单，已停止迁移: %', missing;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 隐藏冗余页与 Hub 复用的原独立入口
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET visible = false,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id IN (31045, 31046, 31047, 31031,
             31042, 31043, 31044, 31502, 31022, 31503, 31504)
  AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 2. 新建聚合页与发票与税费页
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31650, '收款与应收', '', 2, 3, 31020, 'receivable-hub', 'ep:tickets',
   'erp/construction/finance/receivable-hub/index', 'ErpConstructionFinanceReceivableHub',
   0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31651, '应付与付款', '', 2, 7, 31020, 'payable-hub', 'ep:credit-card',
   'erp/construction/finance/payable-hub/index', 'ErpConstructionFinancePayableHub',
   0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31652, '成本与毛利', '', 2, 9, 31020, 'profit-hub', 'ep:trend-charts',
   'erp/construction/finance/profit-hub/index', 'ErpConstructionFinanceProfitHub',
   0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31653, '发票与税费', 'erp:fin-invoice:query', 2, 4, 31020, 'invoice-tax', 'ep:document',
   'erp/construction/finance/invoice-tax/index', 'ErpConstructionFinanceInvoiceTax',
   0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 3. 发票与税费按钮
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31654, '发票查询', 'erp:fin-invoice:query', 3, 1, 31653, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31655, '发票新增', 'erp:fin-invoice:create', 3, 2, 31653, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31656, '发票修改', 'erp:fin-invoice:update', 3, 3, 31653, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31657, '发票删除', 'erp:fin-invoice:delete', 3, 4, 31653, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31658, '发票作废', 'erp:fin-invoice:void', 3, 5, 31653, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 4. 财务管理 9 个可见菜单统一排序
-- ---------------------------------------------------------------------------
UPDATE system_menu AS m
SET sort = v.sort,
    parent_id = 31020,
    visible = true,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
FROM (VALUES
  (637, 1), (680, 2), (31650, 3), (31653, 4), (31015, 5),
  (31021, 6), (31651, 7), (31023, 8), (31652, 9)
) AS v(id, sort)
WHERE m.id = v.id AND m.deleted = 0;

-- ---------------------------------------------------------------------------
-- 5. 校验菜单属性、组件名与可见数
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
  visible_count int;
BEGIN
  SELECT string_agg(v.id::text || ':' || v.parent_id::text, ', ') INTO missing
  FROM (VALUES
      (31650, 31020, 2::int2, 'ErpConstructionFinanceReceivableHub'),
      (31651, 31020, 2::int2, 'ErpConstructionFinancePayableHub'),
      (31652, 31020, 2::int2, 'ErpConstructionFinanceProfitHub'),
      (31653, 31020, 2::int2, 'ErpConstructionFinanceInvoiceTax'),
      (31654, 31653, 3::int2, NULL),
      (31655, 31653, 3::int2, NULL),
      (31656, 31653, 3::int2, NULL),
      (31657, 31653, 3::int2, NULL),
      (31658, 31653, 3::int2, NULL)
  ) AS v(id, parent_id, type, component_name)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = v.id AND m.deleted = 0
      AND m.parent_id = v.parent_id
      AND m.type = v.type
      AND (v.component_name IS NULL OR m.component_name = v.component_name)
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V45 菜单 ID 被占用或属性不符，缺少: %', missing;
  END IF;

  SELECT string_agg(m.id::text || ':' || m.name || '->' || m.parent_id::text, ', ') INTO missing
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.id IN (31650, 31651, 31652, 31653, 31654, 31655, 31656, 31657, 31658)
    AND NOT EXISTS (
      SELECT 1 FROM system_menu p WHERE p.id = m.parent_id AND p.deleted = 0
    );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V45 存在悬空 parent_id，已停止迁移: %', missing;
  END IF;

  SELECT count(*) INTO visible_count
  FROM system_menu
  WHERE parent_id = 31020 AND deleted = 0 AND visible = true AND type = 2;
  IF visible_count <> 9 THEN
    RAISE EXCEPTION 'V45 财务管理可见菜单应为 9 个，实际 % 个', visible_count;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 6. 授权 role 1 / 300
-- ---------------------------------------------------------------------------
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31650), (1, 31651), (1, 31652), (1, 31653),
        (1, 31654), (1, 31655), (1, 31656), (1, 31657), (1, 31658),
        (300, 31650), (300, 31651), (300, 31652), (300, 31653),
        (300, 31654), (300, 31655), (300, 31656), (300, 31657), (300, 31658)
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

-- ---------------------------------------------------------------------------
-- 7. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
