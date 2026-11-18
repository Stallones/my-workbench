-- V10（2026-11-18，D-013）：删除未启用模块的菜单与角色授权
--
-- 背景：官方 PG 种子包含全部模块菜单；本项目只启用 system/infra/erp/workbench，
-- 其余 20 个模块根菜单在 V2 已置 status=1（停用），但 1,805 条子菜单、1,081 条
-- role_menu 授权仍留在库中（前端静态路由也能直达部分页面）。本迁移整树删除。
--
-- 判定方式：以 status=1 AND parent_id=0 AND deleted=0 的根为锚点递归收集子树，
-- 不硬编码菜单 id。启用根（1 system / 2 infra / 597 erp / 30000 workbench）及其后代
-- 在预检中必须 0 命中。E2E 软删菜单（30002-30004）不在 deleted=0 范围内，不处理。
-- 递归用 UNION（非 UNION ALL）去重，防止异常环导致无限递归。
--
-- 预检按 2026-11-18 读数（20 根 / 1,825 行菜单 / 1,081 条授权）断言；库有漂移则失败。
-- system_role_menu 无外键；先删授权再删菜单即可（本库 system_menu.parent_id 无 FK）。
-- 回滚：使用 .local/module-cleanup-20261118/menu-before.sql（data-only INSERT）。
-- 执行后需清理 Redis permission_menu_ids / menu_role_ids 缓存（或重启后端）。

DO $$
DECLARE
    v_roots integer;
    v_menus integer;
    v_grants integer;
    v_deleted_grants integer;
    v_deleted_menus integer;
BEGIN
    SELECT count(*) INTO v_roots
    FROM system_menu
    WHERE status = 1 AND parent_id = 0 AND deleted = 0;

    SELECT count(*) INTO v_menus
    FROM (
        WITH RECURSIVE subtree AS (
            SELECT id FROM system_menu
            WHERE status = 1 AND parent_id = 0 AND deleted = 0
            UNION
            SELECT m.id FROM system_menu m JOIN subtree s ON m.parent_id = s.id
        )
        SELECT id FROM subtree
    ) t;

    SELECT count(*) INTO v_grants
    FROM system_role_menu
    WHERE menu_id IN (
        WITH RECURSIVE subtree AS (
            SELECT id FROM system_menu
            WHERE status = 1 AND parent_id = 0 AND deleted = 0
            UNION
            SELECT m.id FROM system_menu m JOIN subtree s ON m.parent_id = s.id
        )
        SELECT id FROM subtree
    );

    IF v_roots <> 20 OR v_menus <> 1825 OR v_grants <> 1081 THEN
        RAISE EXCEPTION 'V10 preflight failed: roots=%, menus=%, grants=% (expected 20/1825/1081)',
            v_roots, v_menus, v_grants;
    END IF;

    -- 再次确认启用根及其后代 0 命中（防止启用菜单被误挂到禁用根下）
    IF EXISTS (
        WITH RECURSIVE subtree AS (
            SELECT id FROM system_menu
            WHERE status = 1 AND parent_id = 0 AND deleted = 0
            UNION
            SELECT m.id FROM system_menu m JOIN subtree s ON m.parent_id = s.id
        )
        SELECT 1 FROM subtree WHERE id IN (1, 2, 597, 30000)
    ) THEN
        RAISE EXCEPTION 'V10 preflight failed: enabled root present in disabled subtree';
    END IF;

    DELETE FROM system_role_menu
    WHERE menu_id IN (
        WITH RECURSIVE subtree AS (
            SELECT id FROM system_menu
            WHERE status = 1 AND parent_id = 0 AND deleted = 0
            UNION
            SELECT m.id FROM system_menu m JOIN subtree s ON m.parent_id = s.id
        )
        SELECT id FROM subtree
    );
    GET DIAGNOSTICS v_deleted_grants = ROW_COUNT;
    IF v_deleted_grants <> 1081 THEN
        RAISE EXCEPTION 'V10 deleted % role_menu rows, expected 1081', v_deleted_grants;
    END IF;

    DELETE FROM system_menu
    WHERE id IN (
        WITH RECURSIVE subtree AS (
            SELECT id FROM system_menu
            WHERE status = 1 AND parent_id = 0 AND deleted = 0
            UNION
            SELECT m.id FROM system_menu m JOIN subtree s ON m.parent_id = s.id
        )
        SELECT id FROM subtree
    );
    GET DIAGNOSTICS v_deleted_menus = ROW_COUNT;
    IF v_deleted_menus <> 1825 THEN
        RAISE EXCEPTION 'V10 deleted % menus, expected 1825', v_deleted_menus;
    END IF;
END $$;
