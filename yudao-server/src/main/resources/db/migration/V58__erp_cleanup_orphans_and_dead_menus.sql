-- V58: 清理孤儿业务数据与废弃菜单/权限，迁移 Hub 按钮权限，规范库存菜单排序

-- ---------------------------------------------------------------------------
-- 1. 软删除已停用功能 erp_eng_rework 的孤立测试单据及其明细（经校验无成本/计量引用）
-- ---------------------------------------------------------------------------
UPDATE erp_eng_rework_item
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND rework_id = 8
  AND EXISTS (
    SELECT 1
    FROM erp_eng_rework r
    WHERE r.id = 8
      AND r.deleted = 0
      AND NOT EXISTS (
        SELECT 1 FROM erp_project_cost pc WHERE pc.deleted = 0 AND pc.source_type = 'REWORK' AND pc.source_id = r.id
      )
      AND (r.measurement_id IS NULL OR NOT EXISTS (
        SELECT 1 FROM erp_fin_measurement m WHERE m.deleted = 0 AND m.id = r.measurement_id
      ))
  );

UPDATE erp_eng_rework
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 8
  AND deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM erp_project_cost pc WHERE pc.deleted = 0 AND pc.source_type = 'REWORK' AND pc.source_id = erp_eng_rework.id
  )
  AND (measurement_id IS NULL OR NOT EXISTS (
    SELECT 1 FROM erp_fin_measurement m WHERE m.deleted = 0 AND m.id = erp_eng_rework.measurement_id
  ));

-- ---------------------------------------------------------------------------
-- 2. 将仍在 Hub / 下拉选项中使用的按钮权限（type = 3）迁移至对应活跃 Hub 菜单下
-- ---------------------------------------------------------------------------
-- 2.1 工资单按钮 + 应付查询 -> 31651 应付管理 (payable-hub)
UPDATE system_menu
SET parent_id   = 31651,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id IN (31142, 31143, 31144, 31145, 31146, 31147, 31219, 31514)
  AND EXISTS (SELECT 1 FROM system_menu p WHERE p.id = 31651 AND p.deleted = 0);

-- 2.2 应收台账与质保金按钮 -> 31650 应收管理 (receivable-hub)
UPDATE system_menu
SET parent_id   = 31650,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id IN (31311, 31312, 31313, 31314, 31315, 31323, 31324, 31325, 31326, 31327, 31328, 31329)
  AND EXISTS (SELECT 1 FROM system_menu p WHERE p.id = 31650 AND p.deleted = 0);

-- 2.3 项目成本查询、项目毛利报表查询/导出、成本科目下拉查询 -> 31652 成本与毛利 (profit-hub)
UPDATE system_menu
SET parent_id   = 31652,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id IN (31515, 31516, 31517, 31215)
  AND EXISTS (SELECT 1 FROM system_menu p WHERE p.id = 31652 AND p.deleted = 0);

-- 2.4 付款与收款过账/作废等按钮 -> 31690 收付款管理 (cash-settlement)
UPDATE system_menu
SET parent_id   = 31690,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id IN (31206, 31207, 31208, 31209, 31210, 31211, 31212, 31316, 31317, 31318, 31319, 31320, 31321, 31322)
  AND EXISTS (SELECT 1 FROM system_menu p WHERE p.id = 31690 AND p.deleted = 0);

-- ---------------------------------------------------------------------------
-- 3. 停用并隐藏已废弃的 ERP 菜单与无用按钮（保留 680/31691/31692/31693 活跃隐藏菜单及 31215 查询权限）
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET status      = 1,
    visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND id IN (
    -- 被 Hub / account-ledger / cash-settlement 替代的旧隐藏菜单
    31015, 31022, 31023, 31042, 31043, 31044, 31502, 31503, 31504,
    -- 废弃菜单及对应无用按钮
    721, 722, 723, 724, 725, 726, 727,
    31016, 31148, 31149, 31150, 31151, 31152,
    31017,
    31024, 31216, 31217, 31218,
    31031, 31220, 31221,
    31045, 31330, 31331, 31332, 31333, 31334,
    31046, 31335, 31336, 31337, 31338, 31339, 31340,
    31047, 31341,
    31553, 31568, 31569, 31570, 31571, 31572, 31573,
    -- 已停用菜单 31603 下的孤儿启用按钮
    31620, 31621, 31622
  );

-- ---------------------------------------------------------------------------
-- 4. 规范所有已停用菜单的 visible = false
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET visible     = false,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE deleted = 0
  AND status = 1
  AND visible = true;

-- ---------------------------------------------------------------------------
-- 5. 规范库存管理（617）子菜单排序
-- ---------------------------------------------------------------------------
UPDATE system_menu SET sort = 1, updater = 'flyway', update_time = CURRENT_TIMESTAMP WHERE id = 31401 AND deleted = 0;
UPDATE system_menu SET sort = 2, updater = 'flyway', update_time = CURRENT_TIMESTAMP WHERE id = 31694 AND deleted = 0;
UPDATE system_menu SET sort = 3, updater = 'flyway', update_time = CURRENT_TIMESTAMP WHERE id = 31402 AND deleted = 0;
UPDATE system_menu SET sort = 4, updater = 'flyway', update_time = CURRENT_TIMESTAMP WHERE id = 31404 AND deleted = 0;
UPDATE system_menu SET sort = 5, updater = 'flyway', update_time = CURRENT_TIMESTAMP WHERE id = 618   AND deleted = 0;

-- ---------------------------------------------------------------------------
-- 6. 清理指向已删除菜单或已停用菜单的孤儿角色菜单关联 system_role_menu
-- ---------------------------------------------------------------------------
UPDATE system_role_menu rm
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE rm.deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM system_menu m WHERE m.id = rm.menu_id AND m.deleted = 0
  );

UPDATE system_role_menu rm
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE rm.deleted = 0
  AND EXISTS (
    SELECT 1 FROM system_menu m WHERE m.id = rm.menu_id AND m.deleted = 0 AND m.status <> 0
  );
