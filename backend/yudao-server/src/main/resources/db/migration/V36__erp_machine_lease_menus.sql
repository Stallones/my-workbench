-- =============================================================================
-- V36: 机械租赁菜单与权限
-- 依据：docs/erp-stage2-machine-lease-design.md §5.1。
-- 目录 31550 机械租赁（parent 597 ERP 根）；页面 31551–31553；按钮 31560–31573。
-- 授权 role 1（super_admin）与 role 300（erp），按 role_id + menu_id 判重。
-- 幂等：菜单 ON CONFLICT (id) DO NOTHING；授权 MAX(id)+ROW_NUMBER() 判重写入。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：ERP 根菜单必须存在
-- ---------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 597 AND deleted = 0) THEN
    RAISE EXCEPTION 'V36 缺少 ERP 根菜单 597，已停止迁移';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 目录与页面
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31550, '机械租赁', '', 1, 50, 597, 'machine', 'ep:van',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31551, '机械目录', 'erp:machine:query', 2, 1, 31550, 'catalog', 'ep:list',
        'erp/construction/machine/catalog/index', 'ErpConstructionMachineCatalog', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31552, '台班记录', 'erp:machine-shift:query', 2, 2, 31550, 'shift', 'ep:calendar',
        'erp/construction/machine/shift/index', 'ErpConstructionMachineShift', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31553, '机械月结', 'erp:machine-settlement:query', 2, 3, 31550, 'settlement', 'ep:money',
        'erp/construction/machine/settlement/index', 'ErpConstructionMachineSettlement', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 按钮权限
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31560, '机械新增', 'erp:machine:create', 3, 1, 31551, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31561, '机械修改', 'erp:machine:update', 3, 2, 31551, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31562, '机械删除', 'erp:machine:delete', 3, 3, 31551, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31563, '台班新增', 'erp:machine-shift:create', 3, 1, 31552, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31564, '台班修改', 'erp:machine-shift:update', 3, 2, 31552, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31565, '台班删除', 'erp:machine-shift:delete', 3, 3, 31552, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31566, '台班确认', 'erp:machine-shift:confirm', 3, 4, 31552, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31567, '台班作废', 'erp:machine-shift:void', 3, 5, 31552, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31568, '月结新增', 'erp:machine-settlement:create', 3, 1, 31553, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31569, '月结修改', 'erp:machine-settlement:update', 3, 2, 31553, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31570, '月结删除', 'erp:machine-settlement:delete', 3, 3, 31553, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31571, '月结确认', 'erp:machine-settlement:confirm', 3, 4, 31553, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31572, '月结作废', 'erp:machine-settlement:void', 3, 5, 31553, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31573, '月结付款', 'erp:machine-settlement:pay', 3, 6, 31553, '', '',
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
      (31550, 597,   1::int2, NULL::varchar, ''),
      (31551, 31550, 2::int2, 'ErpConstructionMachineCatalog', 'erp:machine:query'),
      (31552, 31550, 2::int2, 'ErpConstructionMachineShift', 'erp:machine-shift:query'),
      (31553, 31550, 2::int2, 'ErpConstructionMachineSettlement', 'erp:machine-settlement:query'),
      (31560, 31551, 3::int2, NULL::varchar, 'erp:machine:create'),
      (31561, 31551, 3::int2, NULL::varchar, 'erp:machine:update'),
      (31562, 31551, 3::int2, NULL::varchar, 'erp:machine:delete'),
      (31563, 31552, 3::int2, NULL::varchar, 'erp:machine-shift:create'),
      (31564, 31552, 3::int2, NULL::varchar, 'erp:machine-shift:update'),
      (31565, 31552, 3::int2, NULL::varchar, 'erp:machine-shift:delete'),
      (31566, 31552, 3::int2, NULL::varchar, 'erp:machine-shift:confirm'),
      (31567, 31552, 3::int2, NULL::varchar, 'erp:machine-shift:void'),
      (31568, 31553, 3::int2, NULL::varchar, 'erp:machine-settlement:create'),
      (31569, 31553, 3::int2, NULL::varchar, 'erp:machine-settlement:update'),
      (31570, 31553, 3::int2, NULL::varchar, 'erp:machine-settlement:delete'),
      (31571, 31553, 3::int2, NULL::varchar, 'erp:machine-settlement:confirm'),
      (31572, 31553, 3::int2, NULL::varchar, 'erp:machine-settlement:void'),
      (31573, 31553, 3::int2, NULL::varchar, 'erp:machine-settlement:pay')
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
    RAISE EXCEPTION 'V36 菜单 ID 被占用或属性不符，缺少: %', missing;
  END IF;
END $$;

DO $$
DECLARE
  dangling text;
BEGIN
  SELECT string_agg(m.id::text || ':' || m.name || '->' || m.parent_id::text, ', ') INTO dangling
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.id BETWEEN 31550 AND 31573
    AND NOT EXISTS (
      SELECT 1 FROM system_menu p WHERE p.id = m.parent_id AND p.deleted = 0
    );
  IF dangling IS NOT NULL THEN
    RAISE EXCEPTION 'V36 存在悬空 parent_id，已停止迁移: %', dangling;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 4. 授权 role 1 / 300（目录 + 页面 + 按钮，共 18 个菜单 × 2）
-- ---------------------------------------------------------------------------
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31550), (1, 31551), (1, 31552), (1, 31553),
        (1, 31560), (1, 31561), (1, 31562),
        (1, 31563), (1, 31564), (1, 31565), (1, 31566), (1, 31567),
        (1, 31568), (1, 31569), (1, 31570), (1, 31571), (1, 31572), (1, 31573),
        (300, 31550), (300, 31551), (300, 31552), (300, 31553),
        (300, 31560), (300, 31561), (300, 31562),
        (300, 31563), (300, 31564), (300, 31565), (300, 31566), (300, 31567),
        (300, 31568), (300, 31569), (300, 31570), (300, 31571), (300, 31572), (300, 31573)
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
