-- =============================================================================
-- V50: 方案 A 工程管理菜单闭环重组
--
-- 1. 「计价清单」31660（项目管理 31000 -> 工程管理 31500）、
--    「甲供入库」31403 / 「甲供退回」31405（甲供管理 31640 -> 工程管理 31500）
--    与「签证变更」31601 / 「返工管理」31602 / 「月度计量」31041 统一归入工程管理 31500 排序。
-- 2. 停用已清空的独立目录「甲供管理」31640 并清理其角色授权（保留审计，不物理删除）。
-- 幂等：所有 UPDATE 带目标条件；清理与校验均可重复执行。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：确保目标目录及待调整菜单全部存在
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  missing text;
BEGIN
  SELECT string_agg(v.id::text, ', ') INTO missing
  FROM (VALUES
    (31500), (31660), (31403), (31405), (31601), (31602), (31041), (31640)
  ) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m WHERE m.id = v.id AND m.deleted = 0
  );
  IF missing IS NOT NULL THEN
    RAISE EXCEPTION 'V50 缺少前置菜单，已停止迁移: %', missing;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 工程管理 31500 下 6 个页面统一归位与排序
-- ---------------------------------------------------------------------------
UPDATE system_menu AS m
SET parent_id   = 31500,
    sort        = v.sort,
    visible     = true,
    status      = 0,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
FROM (VALUES
  (31660, 10),  -- 计价清单（由项目管理 31000 迁入）
  (31403, 20),  -- 甲供入库（由甲供管理 31640 迁入）
  (31405, 30),  -- 甲供退回（由甲供管理 31640 迁入）
  (31601, 40),  -- 签证变更
  (31602, 50),  -- 返工管理
  (31041, 60)   -- 月度计量
) AS v(id, sort)
WHERE m.id = v.id
  AND m.deleted = 0;

-- ---------------------------------------------------------------------------
-- 2. 停用空目录「甲供管理」31640 并清理授权
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  remaining text;
BEGIN
  SELECT string_agg(id::text || ':' || name, ', ') INTO remaining
  FROM system_menu
  WHERE deleted = 0
    AND parent_id = 31640;
  IF remaining IS NOT NULL THEN
    RAISE EXCEPTION 'V50 待停用目录 31640 仍有子菜单，已停止迁移: %', remaining;
  END IF;
END $$;

UPDATE system_menu
SET status      = 1,
    visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31640
  AND deleted = 0
  AND (status <> 1 OR visible IS DISTINCT FROM false);

DELETE FROM system_role_menu WHERE menu_id = 31640;

-- ---------------------------------------------------------------------------
-- 3. 自检断言：确认 6 个页面归位可见、31640 已停用隐藏且无悬空 parent_id
-- ---------------------------------------------------------------------------
DO $$
DECLARE
  invalid text;
BEGIN
  SELECT string_agg(v.id::text, ', ') INTO invalid
  FROM (VALUES (31660), (31403), (31405), (31601), (31602), (31041)) AS v(id)
  WHERE NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = v.id
      AND m.deleted = 0
      AND m.parent_id = 31500
      AND m.type = 2
      AND m.status = 0
      AND m.visible = true
  );
  IF invalid IS NOT NULL THEN
    RAISE EXCEPTION 'V50 工程管理子菜单校验失败: %', invalid;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM system_menu m
    WHERE m.id = 31640
      AND m.deleted = 0
      AND m.status = 1
      AND m.visible = false
  ) THEN
    RAISE EXCEPTION 'V50 目录 31640 未正确停用隐藏';
  END IF;

  SELECT string_agg(m.id::text || ':' || m.name || '->' || m.parent_id::text, ', ') INTO invalid
  FROM system_menu m
  WHERE m.deleted = 0
    AND m.id IN (31660, 31403, 31405, 31601, 31602, 31041, 31640)
    AND NOT EXISTS (
      SELECT 1 FROM system_menu p WHERE p.id = m.parent_id AND p.deleted = 0
    );
  IF invalid IS NOT NULL THEN
    RAISE EXCEPTION 'V50 存在悬空 parent_id，已停止迁移: %', invalid;
  END IF;
END $$;
