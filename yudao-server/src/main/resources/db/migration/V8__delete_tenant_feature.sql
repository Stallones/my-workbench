-- =============================================================================
-- V8: 删除多租户功能（官方文档 13 落地）
-- =============================================================================
-- 依据：docs/phase6-plan.md §B2；docs/decision-log.md D-012。
--
-- 范围：
--   * 删除租户管理菜单（根菜单 181 子树 + system:tenant% 权限项，共 13 行）；
--   * 删除这些菜单的角色授权（3 个角色 × 12 个菜单 = 36 行）；
--   * 删除 system_tenant / system_tenant_package 两张表及各自的序列。
--
-- 保留：
--   * system_*/infra_* 的 tenant_id 列（NOT NULL DEFAULT 0），仅停止使用；
--   * system_role 109 / 111（tenant_admin），角色可能仍被其他菜单引用，
--     本阶段不清理空角色；
--   * system_menu_seq 不动：删除的是低 ID 行，序列当前值不受影响。
--
-- 幂等：成功执行后菜单/授权匹配 0 行，删除为 no-op；DROP 均带 IF EXISTS。
-- 不修改已应用的 V1–V7。Flyway 在 PostgreSQL 下以单事务执行本文件。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：防止菜单锚点漂移时“只删表、留下菜单”
--    仅在 system_tenant 仍存在时校验；V8 成功后再执行则为 no-op。
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    menu_count  int;
    grant_count int;
BEGIN
    IF to_regclass('public.system_tenant') IS NULL THEN
        RETURN;
    END IF;
    IF to_regclass('public.system_menu') IS NULL THEN
        RAISE EXCEPTION '缺少 system_menu，无法定位租户菜单';
    END IF;

    WITH RECURSIVE tenant_menu AS (
        SELECT id
        FROM system_menu
        WHERE (parent_id = 1 AND path = 'tenant')
           OR permission LIKE 'system:tenant%'
           OR component LIKE 'system/tenant%'
        UNION
        SELECT m.id
        FROM system_menu m
        JOIN tenant_menu t ON m.parent_id = t.id
    )
    SELECT count(*) INTO menu_count FROM tenant_menu;

    IF menu_count <> 13 THEN
        RAISE EXCEPTION '租户菜单预期 13 行，实际 % 行；已停止迁移，请检查菜单锚点', menu_count;
    END IF;

    WITH RECURSIVE tenant_menu AS (
        SELECT id
        FROM system_menu
        WHERE (parent_id = 1 AND path = 'tenant')
           OR permission LIKE 'system:tenant%'
           OR component LIKE 'system/tenant%'
        UNION
        SELECT m.id
        FROM system_menu m
        JOIN tenant_menu t ON m.parent_id = t.id
    )
    SELECT count(*) INTO grant_count
    FROM system_role_menu
    WHERE menu_id IN (SELECT id FROM tenant_menu);

    IF grant_count <> 36 THEN
        RAISE EXCEPTION '租户菜单授权预期 36 行，实际 % 行；已停止迁移', grant_count;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 删除租户菜单的角色授权
-- ---------------------------------------------------------------------------
WITH RECURSIVE tenant_menu AS (
    SELECT id
    FROM system_menu
    WHERE (parent_id = 1 AND path = 'tenant')
       OR permission LIKE 'system:tenant%'
       OR component LIKE 'system/tenant%'
    UNION
    SELECT m.id
    FROM system_menu m
    JOIN tenant_menu t ON m.parent_id = t.id
)
DELETE FROM system_role_menu
WHERE menu_id IN (SELECT id FROM tenant_menu);

-- ---------------------------------------------------------------------------
-- 2. 删除租户菜单
-- ---------------------------------------------------------------------------
WITH RECURSIVE tenant_menu AS (
    SELECT id
    FROM system_menu
    WHERE (parent_id = 1 AND path = 'tenant')
       OR permission LIKE 'system:tenant%'
       OR component LIKE 'system/tenant%'
    UNION
    SELECT m.id
    FROM system_menu m
    JOIN tenant_menu t ON m.parent_id = t.id
)
DELETE FROM system_menu
WHERE id IN (SELECT id FROM tenant_menu);

-- ---------------------------------------------------------------------------
-- 3. 删除租户/套餐表（无外键，先删子表 system_tenant）
-- ---------------------------------------------------------------------------
DROP TABLE IF EXISTS system_tenant;
DROP TABLE IF EXISTS system_tenant_package;

-- ---------------------------------------------------------------------------
-- 4. 删除租户序列（序列无 OWNED BY，放在表删除之后最安全）
-- ---------------------------------------------------------------------------
DROP SEQUENCE IF EXISTS system_tenant_seq;
DROP SEQUENCE IF EXISTS system_tenant_package_seq;
