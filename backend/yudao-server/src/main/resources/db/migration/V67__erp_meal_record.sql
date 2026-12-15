-- =============================================================================
-- V67: 餐费统计模块（主表 erp_meal_record + 明细 erp_meal_record_item）
--      + 字典 erp_meal_type / erp_meal_record_status / MEAL / MEAL_RECORD
--      + 劳务管理菜单「餐费统计」（31740）及按钮权限（31741-31746）
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：确认劳务管理目录（31010）存在，且无路径/ID 冲突
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    conflicts text;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31010 AND deleted = 0) THEN
        RAISE EXCEPTION 'V67 缺少前置菜单 31010（劳务管理），已停止迁移';
    END IF;

    SELECT string_agg(m.id::text || ':' || m.path, ', ') INTO conflicts
    FROM system_menu m
    WHERE m.deleted = 0
      AND m.parent_id = 31010
      AND m.id <> 31740
      AND m.path = 'meal-record';
    IF conflicts IS NOT NULL THEN
        RAISE EXCEPTION 'V67 劳务管理 31010 下存在重复 path，已停止迁移: %', conflicts;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 新建餐费统计主表 erp_meal_record 与明细表 erp_meal_record_item
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_meal_record_seq START 1;
CREATE SEQUENCE IF NOT EXISTS erp_meal_record_item_seq START 1;

CREATE TABLE IF NOT EXISTS erp_meal_record (
    id                bigint PRIMARY KEY,
    no                varchar(64) NOT NULL,
    project_id        bigint NOT NULL,
    meal_date         date NOT NULL,
    meal_type         varchar(16) NOT NULL,
    meal_count        integer NOT NULL DEFAULT 0,
    unit_price        numeric(24,6) NOT NULL DEFAULT 0,
    total_amount      numeric(24,6) NOT NULL DEFAULT 0,
    payee_name        varchar(128) NOT NULL DEFAULT '',
    status            smallint NOT NULL DEFAULT 0,
    paid_amount       numeric(24,6) NOT NULL DEFAULT 0,
    recorder_user_id  bigint,
    confirm_user_id   bigint,
    confirm_time      timestamp,
    remark            varchar(500) NOT NULL DEFAULT '',
    creator           varchar(64) DEFAULT '',
    create_time       timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater           varchar(64) DEFAULT '',
    update_time       timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted           smallint NOT NULL DEFAULT 0,
    CONSTRAINT chk_erp_meal_record_meal_type CHECK (meal_type IN ('LUNCH', 'DINNER')),
    CONSTRAINT chk_erp_meal_record_status CHECK (status IN (0, 10))
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_meal_record_project_date_type
    ON erp_meal_record (project_id, meal_date, meal_type)
    WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_meal_record_project_date
    ON erp_meal_record (project_id, meal_date DESC)
    WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_meal_record_status_project
    ON erp_meal_record (status, project_id)
    WHERE deleted = 0;

COMMENT ON TABLE erp_meal_record IS 'erp 餐费统计主表（同项目同日中餐/晚餐各自唯一）';
COMMENT ON COLUMN erp_meal_record.no IS '餐费统计单号（CF 前缀）';
COMMENT ON COLUMN erp_meal_record.project_id IS '项目编号';
COMMENT ON COLUMN erp_meal_record.meal_date IS '用餐日期';
COMMENT ON COLUMN erp_meal_record.meal_type IS '餐次：LUNCH 中餐 / DINNER 晚餐';
COMMENT ON COLUMN erp_meal_record.meal_count IS '餐次数/总份数';
COMMENT ON COLUMN erp_meal_record.unit_price IS '餐标单价（元/餐）';
COMMENT ON COLUMN erp_meal_record.total_amount IS '餐费总额（元）';
COMMENT ON COLUMN erp_meal_record.payee_name IS '收款方名称（选填，未填时财务侧兜底展示为餐费）';
COMMENT ON COLUMN erp_meal_record.status IS '状态：0 草稿 / 10 已确认（已入应付）';
COMMENT ON COLUMN erp_meal_record.paid_amount IS '已付金额（元）';
COMMENT ON COLUMN erp_meal_record.recorder_user_id IS '登记人用户编号';
COMMENT ON COLUMN erp_meal_record.confirm_user_id IS '确认人用户编号';
COMMENT ON COLUMN erp_meal_record.confirm_time IS '确认时间';

CREATE TABLE IF NOT EXISTS erp_meal_record_item (
    id             bigint PRIMARY KEY,
    record_id      bigint NOT NULL,
    worker_id      bigint NOT NULL,
    worker_name    varchar(64) NOT NULL DEFAULT '',
    work_type_id   bigint,
    meal_portions  integer NOT NULL DEFAULT 1,
    unit_price     numeric(24,6) NOT NULL DEFAULT 0,
    amount         numeric(24,6) NOT NULL DEFAULT 0,
    remark         varchar(255) NOT NULL DEFAULT '',
    creator        varchar(64) DEFAULT '',
    create_time    timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater        varchar(64) DEFAULT '',
    update_time    timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        smallint NOT NULL DEFAULT 0,
    CONSTRAINT chk_erp_meal_record_item_portions CHECK (meal_portions >= 1)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_meal_record_item_record_worker
    ON erp_meal_record_item (record_id, worker_id)
    WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_meal_record_item_record
    ON erp_meal_record_item (record_id)
    WHERE deleted = 0;

COMMENT ON TABLE erp_meal_record_item IS 'erp 餐费统计用餐工人明细表';
COMMENT ON COLUMN erp_meal_record_item.record_id IS '关联 erp_meal_record.id';
COMMENT ON COLUMN erp_meal_record_item.worker_id IS '工人编号';
COMMENT ON COLUMN erp_meal_record_item.worker_name IS '工人姓名快照';
COMMENT ON COLUMN erp_meal_record_item.work_type_id IS '工种编号快照';
COMMENT ON COLUMN erp_meal_record_item.meal_portions IS '餐份数（默认 1）';
COMMENT ON COLUMN erp_meal_record_item.unit_price IS '单价（元/份）';
COMMENT ON COLUMN erp_meal_record_item.amount IS '行金额（元）';

-- ---------------------------------------------------------------------------
-- 2. 字典类型与字典数据（幂等）
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark,
                              creator, create_time, updater, update_time, deleted, deleted_time)
VALUES
  (811, '餐次类型', 'erp_meal_type', 0, '餐费统计餐次（中餐/晚餐）',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL),
  (812, '餐费统计状态', 'erp_meal_record_status', 0, '餐费统计状态（0草稿/10已确认）',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                              creator, create_time, updater, update_time, deleted)
VALUES
  (3562, 1, '中餐', 'LUNCH', 'erp_meal_type', 0, 'warning', '', '中餐',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3563, 2, '晚餐', 'DINNER', 'erp_meal_type', 0, 'processing', '', '晚餐',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3564, 1, '草稿', '0', 'erp_meal_record_status', 0, 'warning', '', '草稿',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3565, 2, '已确认', '10', 'erp_meal_record_status', 0, 'success', '', '已确认（已入应付）',
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM system_dict_type
        WHERE type = 'erp_payment_type' AND deleted = 0
    ) AND NOT EXISTS (
        SELECT 1 FROM system_dict_data
        WHERE dict_type = 'erp_payment_type' AND value = 'MEAL' AND deleted = 0
    ) THEN
        INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                                      creator, create_time, updater, update_time, deleted)
        VALUES (3560, 10, '餐费付款', 'MEAL', 'erp_payment_type', 0, '', '', 'V67 餐费统计付款',
                'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
        ON CONFLICT (id) DO NOTHING;
    END IF;

    IF EXISTS (
        SELECT 1 FROM system_dict_type
        WHERE type = 'erp_payment_item_biz_type' AND deleted = 0
    ) AND NOT EXISTS (
        SELECT 1 FROM system_dict_data
        WHERE dict_type = 'erp_payment_item_biz_type' AND value = 'MEAL_RECORD' AND deleted = 0
    ) THEN
        INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                                      creator, create_time, updater, update_time, deleted)
        VALUES (3561, 21, '餐费统计', 'MEAL_RECORD', 'erp_payment_item_biz_type', 0, '', '', 'V67 餐费统计直进应付',
                'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
        ON CONFLICT (id) DO NOTHING;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 3. 新增劳务管理菜单「餐费统计」（31740）及按钮权限（31741-31746）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31740, '餐费统计', 'erp:meal-record:query', 2, 5, 31010, 'meal-record', 'ep:bowl',
   'erp/construction/labor/meal-record/index', 'ErpConstructionLaborMealRecord',
   0, true, true, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31741, '餐费统计查询', 'erp:meal-record:query', 3, 1, 31740, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31742, '餐费统计新增', 'erp:meal-record:create', 3, 2, 31740, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31743, '餐费统计修改', 'erp:meal-record:update', 3, 3, 31740, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31744, '餐费统计删除', 'erp:meal-record:delete', 3, 4, 31740, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31745, '餐费统计确认', 'erp:meal-record:confirm', 3, 5, 31740, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31746, '餐费统计反确认', 'erp:meal-record:unconfirm', 3, 6, 31740, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO UPDATE
SET name           = EXCLUDED.name,
    permission     = EXCLUDED.permission,
    type           = EXCLUDED.type,
    sort           = EXCLUDED.sort,
    parent_id      = EXCLUDED.parent_id,
    path           = EXCLUDED.path,
    icon           = EXCLUDED.icon,
    component      = EXCLUDED.component,
    component_name = EXCLUDED.component_name,
    status         = 0,
    visible        = EXCLUDED.visible,
    keep_alive     = EXCLUDED.keep_alive,
    always_show    = EXCLUDED.always_show,
    deleted        = 0,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP;

-- ---------------------------------------------------------------------------
-- 4. 幂等补齐角色菜单授权（角色 1、300 及已拥有 31014 每日签到的角色）
-- ---------------------------------------------------------------------------
WITH target_roles AS (
    SELECT DISTINCT role_id
    FROM system_role_menu
    WHERE deleted = 0 AND menu_id = 31014
    UNION
    SELECT 1::bigint
    UNION
    SELECT 300::bigint
),
target_grants AS (
    SELECT r.role_id, m.id AS menu_id
    FROM target_roles r
    CROSS JOIN system_menu m
    WHERE m.id BETWEEN 31740 AND 31746
      AND m.deleted = 0
      AND EXISTS (SELECT 1 FROM system_role sr WHERE sr.id = r.role_id AND sr.deleted = 0)
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = r.role_id AND rm.menu_id = m.id AND rm.deleted = 0
      )
),
ordered_grants AS (
    SELECT role_id, menu_id, ROW_NUMBER() OVER (ORDER BY role_id, menu_id) AS seq
    FROM target_grants
),
id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + ordered_grants.seq,
       ordered_grants.role_id,
       ordered_grants.menu_id,
       'flyway',
       CURRENT_TIMESTAMP,
       'flyway',
       CURRENT_TIMESTAMP,
       0,
       1
FROM ordered_grants
CROSS JOIN id_base;

-- ---------------------------------------------------------------------------
-- 5. 重置相关 PostgreSQL 序列
-- ---------------------------------------------------------------------------
SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 812), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 3565), true);
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31746), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
SELECT setval('erp_meal_record_seq',
              COALESCE((SELECT MAX(id) FROM erp_meal_record), 1),
              (SELECT COUNT(*) > 0 FROM erp_meal_record));
SELECT setval('erp_meal_record_item_seq',
              COALESCE((SELECT MAX(id) FROM erp_meal_record_item), 1),
              (SELECT COUNT(*) > 0 FROM erp_meal_record_item));
