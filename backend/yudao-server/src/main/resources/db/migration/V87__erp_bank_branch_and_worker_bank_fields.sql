-- =============================================================================
-- V87: 银行联行号字典表 system_bank_branch + 工人/工资明细支行快照字段
-- 说明：
--   1. 新建公共参考表 system_bank_branch（不含多租户/逻辑删除字段），
--      由运维脚本从 samelabs/cnaps 等公开数据源幂等导入（不在 Git/Flyway 中提交十几万行 SQL）；
--   2. 为 erp_worker 补齐与 erp_account（V79）同口径的支行、省市、联行号字段；
--   3. 为 erp_payroll_item 补齐发放时快照字段 bank_branch_name、bank_union_no。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. system_bank_branch 银行支行/联行号字典表
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS system_bank_branch (
    cnaps_code varchar(32) NOT NULL,
    bank_code varchar(16) NOT NULL DEFAULT '',
    bank_name varchar(64) NOT NULL,
    province varchar(64) NOT NULL,
    city varchar(64) NOT NULL,
    branch_name varchar(128) NOT NULL,
    active boolean NOT NULL DEFAULT true,
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_system_bank_branch PRIMARY KEY (cnaps_code)
);

COMMENT ON TABLE system_bank_branch IS '银行支行/CNAPS 联行号参考字典表（由外部脚本幂等导入）';
COMMENT ON COLUMN system_bank_branch.cnaps_code IS '12 位 CNAPS 联行号（主键）';
COMMENT ON COLUMN system_bank_branch.bank_code IS '前 3 位行别代码';
COMMENT ON COLUMN system_bank_branch.bank_name IS '归一化总行名称';
COMMENT ON COLUMN system_bank_branch.province IS '开户省份';
COMMENT ON COLUMN system_bank_branch.city IS '开户地级市/直管市/林区';
COMMENT ON COLUMN system_bank_branch.branch_name IS '支行全称';
COMMENT ON COLUMN system_bank_branch.active IS '是否有效（最新导入批次中仍存在的网点）';
COMMENT ON COLUMN system_bank_branch.update_time IS '最后同步时间';

CREATE INDEX IF NOT EXISTS idx_system_bank_branch_bank_city
    ON system_bank_branch (bank_name, province, city)
    WHERE active = true;

CREATE INDEX IF NOT EXISTS idx_system_bank_branch_province_city
    ON system_bank_branch (province, city)
    WHERE active = true;

-- ---------------------------------------------------------------------------
-- 2. erp_worker 补齐银行支行/省市/联行号字段
-- ---------------------------------------------------------------------------
ALTER TABLE erp_worker
    ADD COLUMN IF NOT EXISTS bank_branch_name varchar(128) NULL,
    ADD COLUMN IF NOT EXISTS bank_province varchar(64) NULL,
    ADD COLUMN IF NOT EXISTS bank_city varchar(64) NULL,
    ADD COLUMN IF NOT EXISTS bank_union_no varchar(32) NULL;

COMMENT ON COLUMN erp_worker.bank_branch_name IS '开户支行全称';
COMMENT ON COLUMN erp_worker.bank_province IS '开户省份';
COMMENT ON COLUMN erp_worker.bank_city IS '开户城市/地区';
COMMENT ON COLUMN erp_worker.bank_union_no IS '联行号（CNAPS）';

-- ---------------------------------------------------------------------------
-- 3. erp_payroll_item 补齐支行与联行号发放快照
-- ---------------------------------------------------------------------------
ALTER TABLE erp_payroll_item
    ADD COLUMN IF NOT EXISTS bank_branch_name varchar(128) NULL,
    ADD COLUMN IF NOT EXISTS bank_union_no varchar(32) NULL;

COMMENT ON COLUMN erp_payroll_item.bank_branch_name IS '开户支行全称快照';
COMMENT ON COLUMN erp_payroll_item.bank_union_no IS '联行号（CNAPS）快照';

-- ---------------------------------------------------------------------------
-- 4. 校验
-- ---------------------------------------------------------------------------
DO $$
DECLARE
    missing_col text;
BEGIN
    SELECT col INTO missing_col
    FROM unnest(ARRAY[
        'cnaps_code', 'bank_code', 'bank_name',
        'province', 'city', 'branch_name', 'active', 'update_time'
    ]) AS col
    WHERE NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'system_bank_branch'
          AND column_name = col
    )
    LIMIT 1;
    IF missing_col IS NOT NULL THEN
        RAISE EXCEPTION 'V87 缺少 system_bank_branch.%', missing_col;
    END IF;

    SELECT col INTO missing_col
    FROM unnest(ARRAY[
        'bank_branch_name', 'bank_province', 'bank_city', 'bank_union_no'
    ]) AS col
    WHERE NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'erp_worker'
          AND column_name = col
    )
    LIMIT 1;
    IF missing_col IS NOT NULL THEN
        RAISE EXCEPTION 'V87 缺少 erp_worker.%', missing_col;
    END IF;

    SELECT col INTO missing_col
    FROM unnest(ARRAY[
        'bank_branch_name', 'bank_union_no'
    ]) AS col
    WHERE NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'erp_payroll_item'
          AND column_name = col
    )
    LIMIT 1;
    IF missing_col IS NOT NULL THEN
        RAISE EXCEPTION 'V87 缺少 erp_payroll_item.%', missing_col;
    END IF;
END $$;
