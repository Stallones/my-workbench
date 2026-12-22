-- =============================================================================
-- V76: 餐费汇总应付单（erp_meal_settlement）+ erp_meal_record.settlement_id
--      + 字典 MEAL_SETTLEMENT + 菜单 31746 更名为「餐费统计退回」
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 新建餐费汇总应付单主表 erp_meal_settlement
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_meal_settlement_seq START 1;

CREATE TABLE IF NOT EXISTS erp_meal_settlement (
    id              bigint PRIMARY KEY,
    no              varchar(64) NOT NULL,
    project_id      bigint NOT NULL,
    payee_name      varchar(128) NOT NULL DEFAULT '',
    start_date      date NOT NULL,
    end_date        date NOT NULL,
    record_count    integer NOT NULL DEFAULT 0,
    meal_count      integer NOT NULL DEFAULT 0,
    lunch_count     integer NOT NULL DEFAULT 0,
    dinner_count    integer NOT NULL DEFAULT 0,
    total_amount    numeric(24,6) NOT NULL DEFAULT 0,
    paid_amount     numeric(24,6) NOT NULL DEFAULT 0,
    status          smallint NOT NULL DEFAULT 10,
    confirm_user_id bigint,
    confirm_time    timestamp,
    remark          varchar(500) NOT NULL DEFAULT '',
    creator         varchar(64) DEFAULT '',
    create_time     timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater         varchar(64) DEFAULT '',
    update_time     timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         smallint NOT NULL DEFAULT 0,
    active_ref      smallint GENERATED ALWAYS AS (
                        CASE WHEN deleted = 0 THEN 0 ELSE NULL END
                    ) STORED,
    CONSTRAINT chk_erp_meal_settlement_status CHECK (status IN (10)),
    CONSTRAINT uq_erp_meal_settlement_id_active_ref UNIQUE (id, active_ref),
    CONSTRAINT fk_meal_settle_proj_live FOREIGN KEY (project_id, active_ref)
        REFERENCES erp_project (id, deleted)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_meal_settlement_no
    ON erp_meal_settlement (no);

CREATE INDEX IF NOT EXISTS idx_erp_meal_settlement_project_date
    ON erp_meal_settlement (project_id, end_date DESC)
    WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_meal_settlement_status_project
    ON erp_meal_settlement (status, project_id)
    WHERE deleted = 0;

COMMENT ON TABLE erp_meal_settlement IS 'erp 餐费汇总应付单（按项目+收款方批次汇总入应付）';
COMMENT ON COLUMN erp_meal_settlement.no IS '餐费汇总单号（CFHZ 前缀）';
COMMENT ON COLUMN erp_meal_settlement.project_id IS '项目编号';
COMMENT ON COLUMN erp_meal_settlement.payee_name IS '收款方名称（空串在财务侧兜底展示为餐费）';
COMMENT ON COLUMN erp_meal_settlement.start_date IS '用餐开始日期';
COMMENT ON COLUMN erp_meal_settlement.end_date IS '用餐结束日期';
COMMENT ON COLUMN erp_meal_settlement.record_count IS '包含的餐次记录条数';
COMMENT ON COLUMN erp_meal_settlement.meal_count IS '总餐次/份数';
COMMENT ON COLUMN erp_meal_settlement.lunch_count IS '中餐份数';
COMMENT ON COLUMN erp_meal_settlement.dinner_count IS '晚餐份数';
COMMENT ON COLUMN erp_meal_settlement.total_amount IS '应付总额（元）';
COMMENT ON COLUMN erp_meal_settlement.paid_amount IS '已付金额（元）';
COMMENT ON COLUMN erp_meal_settlement.status IS '状态：10 已入应付';
COMMENT ON COLUMN erp_meal_settlement.confirm_user_id IS '确认人用户编号';
COMMENT ON COLUMN erp_meal_settlement.confirm_time IS '确认时间';

-- ---------------------------------------------------------------------------
-- 2. 扩展 erp_meal_record.settlement_id 并添加活态外键与索引
-- ---------------------------------------------------------------------------
ALTER TABLE erp_meal_record
    ADD COLUMN IF NOT EXISTS settlement_id bigint;

COMMENT ON COLUMN erp_meal_record.settlement_id IS '关联 erp_meal_settlement.id（历史直进记录为空）';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_meal_rec_settle_live'
          AND conrelid = 'erp_meal_record'::regclass
    ) THEN
        ALTER TABLE erp_meal_record
            ADD CONSTRAINT fk_meal_rec_settle_live
            FOREIGN KEY (settlement_id, active_ref)
            REFERENCES erp_meal_settlement (id, active_ref);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_erp_meal_record_settlement
    ON erp_meal_record (settlement_id)
    WHERE deleted = 0 AND settlement_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- 3. 字典与菜单名称调整（幂等）
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM system_dict_type
        WHERE type = 'erp_payment_item_biz_type' AND deleted = 0
    ) AND NOT EXISTS (
        SELECT 1 FROM system_dict_data
        WHERE dict_type = 'erp_payment_item_biz_type' AND value = 'MEAL_SETTLEMENT' AND deleted = 0
    ) THEN
        INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                                      creator, create_time, updater, update_time, deleted)
        VALUES (3566, 22, '餐费汇总', 'MEAL_SETTLEMENT', 'erp_payment_item_biz_type', 0, '', '', 'V76 餐费汇总应付单',
                'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
        ON CONFLICT (id) DO NOTHING;
    END IF;
END $$;

UPDATE system_menu
SET name        = '餐费统计退回',
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31746
  AND deleted = 0
  AND name = '餐费统计反确认';

-- ---------------------------------------------------------------------------
-- 4. 重置相关 PostgreSQL 序列
-- ---------------------------------------------------------------------------
SELECT setval('erp_meal_settlement_seq',
              COALESCE((SELECT MAX(id) FROM erp_meal_settlement), 1),
              (SELECT COUNT(*) > 0 FROM erp_meal_settlement));
SELECT setval('system_dict_data_seq',
              COALESCE((SELECT MAX(id) FROM system_dict_data), 3566),
              true);
