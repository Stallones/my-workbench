-- =============================================================================
-- V64: 施工日志模块（主表 erp_construction_log + 附表材料快照 erp_construction_log_material）
--      + 甲供入库明细扩展字段（位号 / 质量证明文件 / 删除线 / 变更说明）
--      + 工程管理菜单「施工日志」（31730）及按钮权限（31731-31735）
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 0. 前置校验：确认工程管理目录（31500）存在，且无路径/ID 冲突
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    conflicts text;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id = 31500 AND deleted = 0) THEN
        RAISE EXCEPTION 'V64 缺少前置菜单 31500（工程管理），已停止迁移';
    END IF;

    SELECT string_agg(m.id::text || ':' || m.path, ', ') INTO conflicts
    FROM system_menu m
    WHERE m.deleted = 0
      AND m.parent_id = 31500
      AND m.id <> 31730
      AND m.path = 'construction-log';
    IF conflicts IS NOT NULL THEN
        RAISE EXCEPTION 'V64 工程管理 31500 下存在重复 path，已停止迁移: %', conflicts;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 1. 扩展甲供入库明细表 erp_stock_in_item（支撑 PDF 第 2 页材料汇总表）
-- ---------------------------------------------------------------------------
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS position_no varchar(128) NOT NULL DEFAULT '';
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS quality_cert_status varchar(32) NOT NULL DEFAULT '';
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS strikethrough boolean NOT NULL DEFAULT FALSE;
ALTER TABLE erp_stock_in_item ADD COLUMN IF NOT EXISTS change_note varchar(255) NOT NULL DEFAULT '';

COMMENT ON COLUMN erp_stock_in_item.position_no IS '位号（如 T1001、V1001A/B）';
COMMENT ON COLUMN erp_stock_in_item.quality_cert_status IS '质量证明文件状态（有 / 无 / 未开箱 / /）';
COMMENT ON COLUMN erp_stock_in_item.strikethrough IS '到货汇总表是否标红加删除线（如型号已变更）';
COMMENT ON COLUMN erp_stock_in_item.change_note IS '进场日期后缀变更说明（如 型号已变更）';

-- ---------------------------------------------------------------------------
-- 2. 新建施工日志主表 erp_construction_log
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_construction_log_seq START 1;

CREATE TABLE IF NOT EXISTS erp_construction_log (
    id                    bigint PRIMARY KEY,
    project_id            bigint NOT NULL,
    log_no                varchar(64) NOT NULL DEFAULT 'HFL-WX-2026-001',
    log_date              date NOT NULL,
    engineering_name      varchar(255) NOT NULL DEFAULT '',
    construction_unit     varchar(255) NOT NULL DEFAULT '湖北万兴建安有限公司',
    worker_count          integer,
    manager_count         integer,
    machinery_desc        text NOT NULL DEFAULT '',
    weather_types         varchar(128) NOT NULL DEFAULT '',
    temp_min              varchar(16) NOT NULL DEFAULT '',
    temp_max              varchar(16) NOT NULL DEFAULT '',
    daily_arrival_text    text NOT NULL DEFAULT '/',
    overall_progress      text NOT NULL DEFAULT '',
    today_work_summary    text NOT NULL DEFAULT '',
    tomorrow_work_plan    text NOT NULL DEFAULT '',
    coordination_issues   text NOT NULL DEFAULT '',
    source_type           varchar(16) NOT NULL DEFAULT 'MANUAL',
    remark                varchar(500) NOT NULL DEFAULT '',
    creator               varchar(64) DEFAULT '',
    create_time           timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater               varchar(64) DEFAULT '',
    update_time           timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted               smallint NOT NULL DEFAULT 0,
    CONSTRAINT chk_erp_construction_log_source_type CHECK (source_type IN ('MANUAL', 'AI'))
);

CREATE INDEX IF NOT EXISTS idx_erp_construction_log_project_date
    ON erp_construction_log (project_id, log_date DESC)
    WHERE deleted = 0;

COMMENT ON TABLE erp_construction_log IS '工程施工日志主表';
COMMENT ON COLUMN erp_construction_log.log_no IS '施工日志编号/版号';
COMMENT ON COLUMN erp_construction_log.log_date IS '施工日志日期';
COMMENT ON COLUMN erp_construction_log.engineering_name IS '工程名称';
COMMENT ON COLUMN erp_construction_log.construction_unit IS '施工单位';
COMMENT ON COLUMN erp_construction_log.worker_count IS '施工人员人数';
COMMENT ON COLUMN erp_construction_log.manager_count IS '管理人员人数';
COMMENT ON COLUMN erp_construction_log.machinery_desc IS '施工机械';
COMMENT ON COLUMN erp_construction_log.weather_types IS '天气多选（SUNNY,CLOUDY,RAINY,SNOWY 逗号分隔）';
COMMENT ON COLUMN erp_construction_log.temp_min IS '最低气温（℃）';
COMMENT ON COLUMN erp_construction_log.temp_max IS '最高气温（℃）';
COMMENT ON COLUMN erp_construction_log.daily_arrival_text IS '当日到货材料设备摘要快照';
COMMENT ON COLUMN erp_construction_log.overall_progress IS '总体进度';
COMMENT ON COLUMN erp_construction_log.today_work_summary IS '今日工作完成情况';
COMMENT ON COLUMN erp_construction_log.tomorrow_work_plan IS '明日工作计划';
COMMENT ON COLUMN erp_construction_log.coordination_issues IS '现场需协调解决事项及紧前工作';
COMMENT ON COLUMN erp_construction_log.source_type IS '填报来源：MANUAL 人工 / AI 代填';

-- ---------------------------------------------------------------------------
-- 3. 新建施工日志附表快照 erp_construction_log_material
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_construction_log_material_seq START 1;

CREATE TABLE IF NOT EXISTS erp_construction_log_material (
    id                       bigint PRIMARY KEY,
    log_id                   bigint NOT NULL,
    sort_order               integer NOT NULL DEFAULT 1,
    source_stock_in_id       bigint,
    source_stock_in_item_id  bigint,
    material_name            varchar(255) NOT NULL DEFAULT '',
    position_no              varchar(128) NOT NULL DEFAULT '',
    unit                     varchar(32) NOT NULL DEFAULT '',
    quantity                 numeric(24,6),
    quality_cert_status      varchar(32) NOT NULL DEFAULT '',
    arrival_date_text        varchar(64) NOT NULL DEFAULT '',
    is_daily_arrival         boolean NOT NULL DEFAULT FALSE,
    strikethrough            boolean NOT NULL DEFAULT FALSE,
    remark                   varchar(500) NOT NULL DEFAULT '',
    creator                  varchar(64) DEFAULT '',
    create_time              timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater                  varchar(64) DEFAULT '',
    update_time              timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted                  smallint NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_erp_construction_log_material_log
    ON erp_construction_log_material (log_id, sort_order)
    WHERE deleted = 0;

COMMENT ON TABLE erp_construction_log_material IS '施工日志材料构配件设备到货情况汇总快照表';
COMMENT ON COLUMN erp_construction_log_material.log_id IS '关联施工日志编号 erp_construction_log.id';
COMMENT ON COLUMN erp_construction_log_material.sort_order IS '汇总表序号';
COMMENT ON COLUMN erp_construction_log_material.source_stock_in_id IS '来源甲供入库单 ID（手工行可空）';
COMMENT ON COLUMN erp_construction_log_material.source_stock_in_item_id IS '来源甲供入库明细 ID（手工行可空）';
COMMENT ON COLUMN erp_construction_log_material.material_name IS '名称';
COMMENT ON COLUMN erp_construction_log_material.position_no IS '位号';
COMMENT ON COLUMN erp_construction_log_material.unit IS '单位';
COMMENT ON COLUMN erp_construction_log_material.quantity IS '数量';
COMMENT ON COLUMN erp_construction_log_material.quality_cert_status IS '质量证明文件（有 / 无 / 未开箱 / /）';
COMMENT ON COLUMN erp_construction_log_material.arrival_date_text IS '进场日期文本（如 2025.8.16、已到货、2025.8.18 型号已变更）';
COMMENT ON COLUMN erp_construction_log_material.is_daily_arrival IS '是否日志当日到货';
COMMENT ON COLUMN erp_construction_log_material.strikethrough IS '是否标红加删除线';

-- ---------------------------------------------------------------------------
-- 4. 新增工程管理菜单「施工日志」（31730）及按钮权限（31731-31735）
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31730, '施工日志', 'erp:construction-log:query', 2, 45, 31500, 'construction-log', 'ep:notebook',
   'erp/construction/engineering/construction-log/index', 'ErpConstructionLog',
   0, true, true, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31731, '施工日志查询', 'erp:construction-log:query', 3, 1, 31730, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31732, '施工日志新增', 'erp:construction-log:create', 3, 2, 31730, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31733, '施工日志修改', 'erp:construction-log:update', 3, 3, 31730, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31734, '施工日志删除', 'erp:construction-log:delete', 3, 4, 31730, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31735, '施工日志导出', 'erp:construction-log:export', 3, 5, 31730, '', '',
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
-- 5. 幂等补齐角色菜单授权（角色 1、300 及已拥有 31670 每日计量的角色）
-- ---------------------------------------------------------------------------
WITH target_roles AS (
    SELECT DISTINCT role_id
    FROM system_role_menu
    WHERE deleted = 0 AND menu_id = 31670
    UNION
    SELECT 1::bigint
    UNION
    SELECT 300::bigint
),
target_grants AS (
    SELECT r.role_id, m.id AS menu_id
    FROM target_roles r
    CROSS JOIN system_menu m
    WHERE m.id BETWEEN 31730 AND 31735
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
-- 6. 重置相关 PostgreSQL 序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31735), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
SELECT setval('erp_construction_log_seq',
              COALESCE((SELECT MAX(id) FROM erp_construction_log), 1),
              (SELECT COUNT(*) > 0 FROM erp_construction_log));
SELECT setval('erp_construction_log_material_seq',
              COALESCE((SELECT MAX(id) FROM erp_construction_log_material), 1),
              (SELECT COUNT(*) > 0 FROM erp_construction_log_material));
