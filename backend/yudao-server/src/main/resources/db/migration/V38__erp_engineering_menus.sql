-- =============================================================================
-- V38: 阶段三 工程管理菜单与权限
-- 依据：docs/erp-stage3-engineering-measurement-design.md §5.1。
-- 挂在 31500 工程管理目录下：页面 31601–31603，按钮 31610–31622。
-- 授权 role 1（super_admin）与 role 300（erp），按 role_id + menu_id 判重。
-- 幂等：菜单 ON CONFLICT (id) DO NOTHING；授权 MAX(id)+ROW_NUMBER() 判重写入。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：工程管理目录必须存在
-- ---------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31500 AND deleted = 0) THEN
    RAISE EXCEPTION 'V38 缺少工程管理目录 31500，已停止迁移';
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 页面
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31601, '签证变更', 'erp:change-order:query', 2, 20, 31500, 'change-order', 'ep:document-add',
        'erp/construction/engineering/change-order/index', 'ErpConstructionEngChangeOrder', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31602, '返工管理', 'erp:rework:query', 2, 30, 31500, 'rework', 'ep:refresh-left',
        'erp/construction/engineering/rework/index', 'ErpConstructionEngRework', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31603, '定额参考库', 'erp:quota:query', 2, 40, 31500, 'quota', 'ep:collection',
        'erp/construction/engineering/quota/index', 'ErpConstructionEngQuota', 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 2. 按钮权限
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31610, '变更新增', 'erp:change-order:create', 3, 1, 31601, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31611, '变更修改', 'erp:change-order:update', 3, 2, 31601, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31612, '变更删除', 'erp:change-order:delete', 3, 3, 31601, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31613, '变更确认', 'erp:change-order:confirm', 3, 4, 31601, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31614, '变更作废', 'erp:change-order:void', 3, 5, 31601, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31615, '返工新增', 'erp:rework:create', 3, 1, 31602, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31616, '返工修改', 'erp:rework:update', 3, 2, 31602, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31617, '返工删除', 'erp:rework:delete', 3, 3, 31602, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31618, '返工确认', 'erp:rework:confirm', 3, 4, 31602, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31619, '返工作废', 'erp:rework:void', 3, 5, 31602, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31620, '定额新增', 'erp:quota:create', 3, 1, 31603, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31621, '定额修改', 'erp:quota:update', 3, 2, 31603, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31622, '定额删除', 'erp:quota:delete', 3, 3, 31603, '', '',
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
      (31601, 31500, 2::int2, 'ErpConstructionEngChangeOrder', 'erp:change-order:query'),
      (31602, 31500, 2::int2, 'ErpConstructionEngRework', 'erp:rework:query'),
      (31603, 31500, 2::int2, 'ErpConstructionEngQuota', 'erp:quota:query'),
      (31610, 31601, 3::int2, NULL::varchar, 'erp:change-order:create'),
      (31611, 31601, 3::int2, NULL::varchar, 'erp:change-order:update'),
      (31612, 31601, 3::int2, NULL::varchar, 'erp:change-order:delete'),
      (31613, 31601, 3::int2, NULL::varchar, 'erp:change-order:confirm'),
      (31614, 31601, 3::int2, NULL::varchar, 'erp:change-order:void'),
      (31615, 31602, 3::int2, NULL::varchar, 'erp:rework:create'),
      (31616, 31602, 3::int2, NULL::varchar, 'erp:rework:update'),
      (31617, 31602, 3::int2, NULL::varchar, 'erp:rework:delete'),
      (31618, 31602, 3::int2, NULL::varchar, 'erp:rework:confirm'),
      (31619, 31602, 3::int2, NULL::varchar, 'erp:rework:void'),
      (31620, 31603, 3::int2, NULL::varchar, 'erp:quota:create'),
      (31621, 31603, 3::int2, NULL::varchar, 'erp:quota:update'),
      (31622, 31603, 3::int2, NULL::varchar, 'erp:quota:delete')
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
    RAISE EXCEPTION 'V38 菜单 ID 被占用或属性不符，缺少: %', missing;
  END IF;
END $$;

DO $$
DECLARE
  dangling text;
BEGIN
  SELECT string_agg(m.id::text || ':' || m.name || '->' || m.parent_id::text, ', ') INTO dangling
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.id BETWEEN 31601 AND 31622
    AND NOT EXISTS (
      SELECT 1 FROM system_menu p WHERE p.id = m.parent_id AND p.deleted = 0
    );
  IF dangling IS NOT NULL THEN
    RAISE EXCEPTION 'V38 存在悬空 parent_id，已停止迁移: %', dangling;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 4. 授权 role 1 / 300（页面 + 按钮，共 16 个菜单 × 2）
-- ---------------------------------------------------------------------------
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1, 31601), (1, 31602), (1, 31603),
        (1, 31610), (1, 31611), (1, 31612), (1, 31613), (1, 31614),
        (1, 31615), (1, 31616), (1, 31617), (1, 31618), (1, 31619),
        (1, 31620), (1, 31621), (1, 31622),
        (300, 31601), (300, 31602), (300, 31603),
        (300, 31610), (300, 31611), (300, 31612), (300, 31613), (300, 31614),
        (300, 31615), (300, 31616), (300, 31617), (300, 31618), (300, 31619),
        (300, 31620), (300, 31621), (300, 31622)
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
