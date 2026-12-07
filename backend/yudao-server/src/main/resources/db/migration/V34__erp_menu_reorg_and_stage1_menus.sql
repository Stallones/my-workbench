-- =============================================================================
-- V34: ERP 菜单重组（阶段一）与新增页面/按钮
-- 依据：docs/erp-domain-architecture-design.md §6；
--       docs/erp-stage1-finance-cost-design.md §7.1。
-- 执行顺序（严格避免悬空 parent_id）：
--   0. 预检目标父菜单与待改挂菜单存在；
--   1. 先建新目录 31500 工程管理；
--   2. 再改挂现有页面：31041 -> 31500；31042/31044/31045/31046/31047/31031 -> 31020；
--      31401-31405 -> 617，并把 617 更名「库存管理」；
--   3. 更新 31022 付款管理（显示）；721 采购付款置 visible = false；
--   4. 新增页面 31501-31504 与按钮 31510-31517；
--   5. 校验新菜单 ID、父级与整棵改挂树无悬空；
--   6. 最后停用空目录 31040/31400/31030，并清理其角色授权；
--   7. role 1（super_admin）与 role 300（erp）幂等补齐 31500-31517 授权；
--   8. 推进 system_menu_seq / system_role_menu_seq / 字典序列。
-- 幂等：菜单行 ON CONFLICT (id) DO NOTHING；UPDATE 带旧值条件；DELETE 可重复执行；
--       授权使用 MAX(id) + ROW_NUMBER() 判重写入，不硬编码 system_role_menu 主键。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：目标父菜单、待改挂页面、待停用目录必须已存在
--    避免 UPDATE 静默命中 0 行或 INSERT 产生悬空 parent_id。
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES
      (597), (617), (31020),
      (31041), (31042), (31044), (31045), (31046), (31047), (31031),
      (31401), (31402), (31403), (31404), (31405),
      (31022), (721),
      (31040), (31400), (31030)
  ) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m WHERE m.id = v.id AND m.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V34 缺少前置菜单，已停止迁移: %', missing;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 新建一级目录 31500 工程管理（parent 597 ERP 根）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31500, '工程管理', '', 1, 20, 597, 'engineering', 'ep:office-building',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 改挂现有页面（先改挂，后停用旧目录）
-- ---------------------------------------------------------------------------

-- 月度计量 31041：甲方结算 31040 -> 工程管理 31500
UPDATE system_menu
SET parent_id   = 31500,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31041 AND parent_id <> 31500;

-- 应收台账 31042 / 质保金 31044 / 付款计划 31045 / 甲方对账 31046 /
-- 应收账龄 31047 / 项目人工成本 31031 -> 财务管理 31020
UPDATE system_menu
SET parent_id   = 31020,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id IN (31042, 31044, 31045, 31046, 31047, 31031)
  AND parent_id <> 31020;

-- 项目库存 31401 / 库存批次 31402 / 甲供入库 31403 / 消耗台账 31404 /
-- 甲供退回 31405 -> 库存管理 617
UPDATE system_menu
SET parent_id   = 617,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id IN (31401, 31402, 31403, 31404, 31405)
  AND parent_id <> 617;

-- 617 从「仓库管理」更名回「库存管理」
UPDATE system_menu
SET name        = '库存管理',
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 617 AND name <> '库存管理';

-- ---------------------------------------------------------------------------
-- 3. 付款入口调整
-- ---------------------------------------------------------------------------

-- 31022 付款单 -> 付款管理：启用显示，排序 2
UPDATE system_menu
SET name        = '付款管理',
    visible     = true,
    sort        = 2,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31022
  AND (name <> '付款管理' OR visible IS DISTINCT FROM true OR sort <> 2);

-- 721 采购付款：保留只读历史，隐藏入口
UPDATE system_menu
SET visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 721 AND visible IS DISTINCT FROM false;

-- ---------------------------------------------------------------------------
-- 4. 新增页面与按钮（31501-31504 / 31510-31517）
-- ---------------------------------------------------------------------------

-- 4.0 同目录 path 冲突预检：避免新页面与已存在页面生成相同前端路由
DO $$
DECLARE
  conflicts text;
BEGIN
  SELECT string_agg(m.parent_id::text || '/' || m.path || '(' || m.id::text || ')', ', ')
  INTO conflicts
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.id NOT IN (31501, 31502, 31503, 31504)
    AND (
      (m.parent_id = 617 AND m.path = 'material-list')
      OR (m.parent_id = 31020 AND m.path IN ('payable', 'project-cost', 'project-profit'))
    );
  IF conflicts IS NOT NULL THEN
    RAISE EXCEPTION 'V34 新页面路由与现有菜单冲突，已停止迁移: %', conflicts;
  END IF;
END $$;

-- 4.1 页面菜单
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31501, '材料清单', 'erp:material-item:query', 2, 1, 617, 'material-list', 'ep:list',
        'erp/stock/material-list/index', 'ErpStockMaterialList', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31502, '应付台账', '', 2, 9, 31020, 'payable', 'ep:money',
        'erp/construction/finance/payable/index', 'ErpConstructionFinancePayable', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31503, '项目成本台账', '', 2, 10, 31020, 'project-cost', 'ep:data-line',
        'erp/construction/finance/project-cost/index', 'ErpConstructionFinanceProjectCost', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31504, '项目毛利报表', '', 2, 11, 31020, 'project-profit', 'ep:trend-charts',
        'erp/construction/report/project-profit/index', 'ErpConstructionReportProjectProfit', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- 4.2 按钮菜单
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31510, '材料清单查询', 'erp:material-item:query', 3, 1, 31501, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31511, '材料清单新增', 'erp:material-item:create', 3, 2, 31501, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31512, '材料清单修改', 'erp:material-item:update', 3, 3, 31501, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31513, '材料清单删除', 'erp:material-item:delete', 3, 4, 31501, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31514, '应付查询', 'erp:payable:query', 3, 1, 31502, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31515, '成本台账查询', 'erp:project-cost:query', 3, 1, 31503, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31516, '毛利报表查询', 'erp:report:profit:query', 3, 1, 31504, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31517, '毛利报表导出', 'erp:report:profit:export', 3, 2, 31504, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 5. 校验：新菜单 ID 未被占用，且整棵改挂树无悬空 parent_id
--    若 ID 冲突导致上面的 DO NOTHING 跳过了插入，此处显式失败，
--    避免权限串静默缺失后继续授权。
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text || ':' || v.permission, ', ') INTO missing
  FROM (VALUES
      (31500, 597,   1::int2, NULL::varchar, ''),
      (31501, 617,   2::int2, 'ErpStockMaterialList', 'erp:material-item:query'),
      (31502, 31020, 2::int2, 'ErpConstructionFinancePayable', ''),
      (31503, 31020, 2::int2, 'ErpConstructionFinanceProjectCost', ''),
      (31504, 31020, 2::int2, 'ErpConstructionReportProjectProfit', ''),
      (31510, 31501, 3::int2, NULL::varchar, 'erp:material-item:query'),
      (31511, 31501, 3::int2, NULL::varchar, 'erp:material-item:create'),
      (31512, 31501, 3::int2, NULL::varchar, 'erp:material-item:update'),
      (31513, 31501, 3::int2, NULL::varchar, 'erp:material-item:delete'),
      (31514, 31502, 3::int2, NULL::varchar, 'erp:payable:query'),
      (31515, 31503, 3::int2, NULL::varchar, 'erp:project-cost:query'),
      (31516, 31504, 3::int2, NULL::varchar, 'erp:report:profit:query'),
      (31517, 31504, 3::int2, NULL::varchar, 'erp:report:profit:export')
  ) AS v(id, parent_id, type, component_name, permission)
  WHERE NOT EXISTS (
    SELECT 1
    FROM system_menu m
    WHERE m.id = v.id
      AND m.deleted = 0
      AND m.parent_id = v.parent_id
      AND m.type = v.type
      AND COALESCE(m.component_name, '') = COALESCE(v.component_name, '')
      AND m.permission = v.permission
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V34 菜单 ID 被占用或属性不符，缺少: %', missing;
  END IF;
END $$;

DO $$
DECLARE
  dangling text;
BEGIN
  SELECT string_agg(m.id::text || ':' || m.name || '->' || m.parent_id::text, ', ') INTO dangling
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.id IN (
        31500, 31501, 31502, 31503, 31504, 31510, 31511, 31512, 31513,
        31514, 31515, 31516, 31517,
        31041, 31042, 31044, 31045, 31046, 31047, 31031,
        31401, 31402, 31403, 31404, 31405,
        31022, 721, 617
    )
    AND NOT EXISTS (
      SELECT 1 FROM system_menu p WHERE p.id = m.parent_id AND p.deleted = 0
    );
  IF dangling IS NOT NULL THEN
    RAISE EXCEPTION 'V34 存在悬空 parent_id，已停止迁移: %', dangling;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 6. 最后停用空目录 31040 / 31400 / 31030
--    先确认其子页面已全部改挂，防止误停用仍有子菜单的目录；
--    仅置 status = 1、visible = false，不物理删除，保留审计。
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  remaining text;
BEGIN
  SELECT string_agg(id::text || ':' || name, ', ') INTO remaining
  FROM system_menu
  WHERE deleted = 0
    AND parent_id IN (31040, 31400, 31030);
  IF remaining IS NOT NULL THEN
    RAISE EXCEPTION 'V34 待停用目录仍有子菜单，已停止迁移: %', remaining;
  END IF;
END $$;

UPDATE system_menu
SET status      = 1,
    visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id IN (31040, 31400, 31030)
  AND (status <> 1 OR visible IS DISTINCT FROM false);

DELETE FROM system_role_menu WHERE menu_id IN (31040, 31400, 31030);

-- ---------------------------------------------------------------------------
-- 7. 授权：role 1（super_admin）与 role 300（erp）
--    目录 + 页面 + 按钮，共 13 个菜单 × 2 个角色；
--    按 role_id + menu_id 判重，菜单存在才授权；
--    ID 取 system_role_menu 当前最大值顺延，ON CONFLICT 兜底。
-- ---------------------------------------------------------------------------
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1,   31500),
        (1,   31501),
        (1,   31510),
        (1,   31511),
        (1,   31512),
        (1,   31513),
        (1,   31502),
        (1,   31514),
        (1,   31503),
        (1,   31515),
        (1,   31504),
        (1,   31516),
        (1,   31517),
        (300, 31500),
        (300, 31501),
        (300, 31510),
        (300, 31511),
        (300, 31512),
        (300, 31513),
        (300, 31502),
        (300, 31514),
        (300, 31503),
        (300, 31515),
        (300, 31504),
        (300, 31516),
        (300, 31517)
    ) AS v(role_id, menu_id)
    WHERE EXISTS (
        SELECT 1
        FROM system_menu m
        WHERE m.id = v.menu_id
          AND m.deleted = 0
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
-- 8. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
