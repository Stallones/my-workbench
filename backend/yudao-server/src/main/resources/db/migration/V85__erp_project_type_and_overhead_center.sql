-- =============================================================================
-- V85: 公共成本中心项目（project_type = OVERHEAD）
-- 说明：
--   1. 为 erp_project 新增 project_type（PROJECT 工程项目 / OVERHEAD 公司公共费用）；
--   2. 添加合法值约束与「公共费用项目不能设为默认项目」约束；
--   3. 局部唯一索引保证有效数据中最多只有一个 OVERHEAD 项目；
--   4. 幂等初始化唯一公共成本中心「公司（公共费用）」。
--   备注：V83/V84 已被合同字段重构与付款明细 biz_id 可空迁移占用，故顺延使用 V85。
-- =============================================================================

ALTER TABLE erp_project
    ADD COLUMN IF NOT EXISTS project_type varchar(16) NOT NULL DEFAULT 'PROJECT';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_erp_project_type'
          AND conrelid = 'erp_project'::regclass
    ) THEN
        ALTER TABLE erp_project
            ADD CONSTRAINT ck_erp_project_type
            CHECK (project_type IN ('PROJECT', 'OVERHEAD'));
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_erp_project_overhead_not_default'
          AND conrelid = 'erp_project'::regclass
    ) THEN
        ALTER TABLE erp_project
            ADD CONSTRAINT ck_erp_project_overhead_not_default
            CHECK (NOT (project_type = 'OVERHEAD' AND default_status = true));
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_project_overhead
    ON erp_project (project_type)
    WHERE deleted = 0 AND project_type = 'OVERHEAD';

DO $$
DECLARE
    v_next_id int8;
    v_no varchar(64);
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM erp_project
        WHERE deleted = 0 AND project_type = 'OVERHEAD'
    ) THEN
        v_next_id := nextval('erp_project_seq');
        v_no := 'PRJ-OVERHEAD';
        IF EXISTS (
            SELECT 1 FROM erp_project
            WHERE deleted = 0 AND no = v_no
        ) THEN
            v_no := v_no || '-' || v_next_id;
        END IF;

        INSERT INTO erp_project (
            id, no, name, status, contract_amount, consumption_source,
            default_status, project_type, remark, creator, updater, deleted
        ) VALUES (
            v_next_id, v_no, '公司（公共费用）', 10, 0, 'NONE',
            false, 'OVERHEAD', '系统内置公司公共费用成本中心，不可删除或设为默认项目',
            'flyway', 'flyway', 0
        );
    END IF;
END $$;

COMMENT ON COLUMN erp_project.project_type IS '项目类型：PROJECT 工程项目，OVERHEAD 公司公共费用成本中心';
