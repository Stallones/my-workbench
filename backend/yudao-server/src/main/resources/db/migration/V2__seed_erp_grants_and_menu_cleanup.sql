-- =============================================================================
-- V2: ERP 菜单授权、未启用模块根菜单停用、演示用户清理
-- =============================================================================
-- 依据：docs/plan.md §3.2.3；docs/decision-log.md D-007（P-04 / P-05 / P-13）。
-- 前提：官方 PG 基线（ruoyi-vue-pro.sql + quartz.sql）已手工导入。
-- 约定：
--   * 不重复插入 ERP 菜单（597-736，共 139 条）与 ERP 字典；
--   * 停用除 system(1) / infra(2) / erp(597) 之外的全部根菜单（status=1，可回滚）；
--   * role 1（super_admin）显式补 139 条 ERP 菜单授权（id 13000 起）；
--   * 新建 erp 角色（id 300）并授予同一批 ERP 菜单（id 13200 起）；
--   * 删除 id >= 100 的演示用户（含重名 test）及其角色关联；
--   * 不动 system_role.data_scope（D-003 保留数据权限机制）。
-- 本脚本可重复执行：所有写入均带存在性判断。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：必须是导入了官方 PG 脚本的库
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    menu_count int;
BEGIN
    IF to_regclass('public.system_menu') IS NULL THEN
        RAISE EXCEPTION '缺少 yudao 官方表结构：请先执行 backend/sql/postgresql/ruoyi-vue-pro.sql 与 quartz.sql（见 docs/runbook-local.md）';
    END IF;

    SELECT count(*) INTO menu_count
    FROM system_menu
    WHERE id BETWEEN 597 AND 736 AND id <> 735;
    IF menu_count <> 139 THEN
        RAISE EXCEPTION 'ERP 菜单数量不是 139（实际 %），官方基线版本可能不一致，已停止迁移', menu_count;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 清理演示用户（P-05）：删除 id >= 100 的用户及角色关联
-- ---------------------------------------------------------------------------
DELETE FROM system_user_role WHERE user_id >= 100;
DELETE FROM system_users WHERE id >= 100;

-- ---------------------------------------------------------------------------
-- 2. 停用未启用模块的根菜单（P-04）
--    保留：1 系统管理、2 基础设施、597 ERP 系统；其余 20 个根菜单停用。
--    filterDisableMenus 会递归剔除其子树，恢复时把 status 改回 0 即可。
-- ---------------------------------------------------------------------------
UPDATE system_menu
SET status      = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE parent_id = 0
  AND id NOT IN (1, 2, 597)
  AND status = 0;

-- ---------------------------------------------------------------------------
-- 3. 新建 erp 角色（P-13）
--    type=2（自定义）、data_scope=1（全部数据）；tenant_id 与 admin 角色保持一致。
-- ---------------------------------------------------------------------------
INSERT INTO system_role (id, name, code, sort, data_scope, data_scope_dept_ids, status, type,
                         remark, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 300, 'ERP 用户', 'erp', 3, 1, '', 0, 2,
       'ERP 普通用户角色（V2 种子）', 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
WHERE NOT EXISTS (
    SELECT 1 FROM system_role WHERE id = 300 OR code = 'erp'
);

-- ---------------------------------------------------------------------------
-- 4. 为 role 1（super_admin）补 139 条 ERP 菜单授权
--    id = 13000 + (menu_id - 597)，735 不存在所以 13138 留空。
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 13000 + (m.id - 597), 1, m.id,
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM system_menu m
WHERE m.id BETWEEN 597 AND 736
  AND m.id <> 735
  AND NOT EXISTS (
      SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = m.id
  );

-- ---------------------------------------------------------------------------
-- 5. 为 erp 角色（300）授予同一批 139 条 ERP 菜单
--    id = 13200 + (menu_id - 597)
-- ---------------------------------------------------------------------------
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 13200 + (m.id - 597), 300, m.id,
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM system_menu m
WHERE m.id BETWEEN 597 AND 736
  AND m.id <> 735
  AND NOT EXISTS (
      SELECT 1 FROM system_role_menu rm WHERE rm.role_id = 300 AND rm.menu_id = m.id
  );
