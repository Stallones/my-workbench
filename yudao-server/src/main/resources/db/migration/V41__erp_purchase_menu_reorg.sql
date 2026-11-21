-- =============================================================================
-- V41: 采购菜单重组（供应商归位财务 + 采购清单页面 + 入库登记收票按钮）
--
-- 1. 「供应商信息」637 从采购管理 636 迁移到「财务管理」31020，更名「往来供应商」。
-- 2. 采购管理 636 下新增「采购清单」31630 与按钮 31631–31634。
-- 3. 采购入库 707 下新增「登记收票」按钮 31635。
-- 幂等：菜单 ON CONFLICT DO NOTHING；更新 637 为幂等 UPDATE；
--       授权按 role_id + menu_id 判重。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验
-- ---------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 636 AND deleted = 0) THEN
    RAISE EXCEPTION 'V41 缺少采购管理目录 636，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 637 AND deleted = 0) THEN
    RAISE EXCEPTION 'V41 缺少供应商菜单 637，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31020 AND deleted = 0) THEN
    RAISE EXCEPTION 'V41 缺少财务管理目录 31020，已停止迁移';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 707 AND deleted = 0) THEN
    RAISE EXCEPTION 'V41 缺少采购入库菜单 707，已停止迁移';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 供应商归位财务管理
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET parent_id = 31020,
    name = '往来供应商',
    sort = 1,
    updater = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 637
  AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 2. 采购清单页面与按钮
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31630, '采购清单', 'erp:purchase-catalog:query', 2, 0, 636, 'catalog', 'ep:list',
        'erp/purchase/catalog/index', 'ErpPurchaseCatalog', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31631, '采购清单查询', 'erp:purchase-catalog:query', 3, 1, 31630, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31632, '采购清单新增', 'erp:purchase-catalog:create', 3, 2, 31630, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31633, '采购清单修改', 'erp:purchase-catalog:update', 3, 3, 31630, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31634, '采购清单删除', 'erp:purchase-catalog:delete', 3, 4, 31630, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31635, '采购入库登记收票', 'erp:purchase-in:register-invoice', 3, 5, 707, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 3. 校验菜单未被占用 / 父级无悬空
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text || ':' || v.permission, ', ') INTO missing
  FROM (VALUES
      (31630, 636, 2::int2, 'ErpPurchaseCatalog', 'erp:purchase-catalog:query'),
      (31631, 31630, 3::int2, NULL::varchar, 'erp:purchase-catalog:query'),
      (31632, 31630, 3::int2, NULL::varchar, 'erp:purchase-catalog:create'),
      (31633, 31630, 3::int2, NULL::varchar, 'erp:purchase-catalog:update'),
      (31634, 31630, 3::int2, NULL::varchar, 'erp:purchase-catalog:delete'),
      (31635, 707, 3::int2, NULL::varchar, 'erp:purchase-in:register-invoice')
  ) AS v(id, parent_id, type, component_name, permission)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = v.id AND m.deleted = 0
      AND m.parent_id = v.parent_id
      AND m.type = v.type
      AND COALESCE(m.component_name, '') = COALESCE(v.component_name, '')
      AND m.permission = v.permission
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V41 菜单 ID 被占用或属性不符，缺少: %', missing;
  END IF;

  SELECT string_agg(m.id::text || ':' || m.name || '->' || m.parent_id::text, ', ') INTO missing
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.id BETWEEN 31630 AND 31635
    AND NOT EXISTS (
      SELECT 1 FROM system_menu p WHERE p.id = m.parent_id AND p.deleted = 0
    );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V41 存在悬空 parent_id，已停止迁移: %', missing;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = 637 AND m.deleted = 0 AND m.parent_id = 31020 AND m.name = '往来供应商'
  ) THEN
    RAISE EXCEPTION 'V41 供应商菜单 637 未归位财务管理 31020';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 4. 授权 role 1 / 300
-- ---------------------------------------------------------------------------
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31630), (1, 31631), (1, 31632), (1, 31633), (1, 31634), (1, 31635),
        (300, 31630), (300, 31631), (300, 31632), (300, 31633), (300, 31634), (300, 31635)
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
-- 5. 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
