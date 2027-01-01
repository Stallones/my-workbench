-- =============================================================================
-- V86: 固定月薪人员 + 公司月度统一合并工资单（核心重构）
-- 说明：
--   1. erp_worker 新增 pay_mode（DAILY/MONTHLY）与 default_monthly_salary；
--   2. erp_payroll 新增 ALL 草稿局部唯一索引 uk_erp_payroll_draft_all；
--   3. erp_payroll_item 支持 project_id 可空（合并单每人一行），新增项目/公共工费拆分列与局部唯一索引；
--   4. 新增 erp_payroll_item_alloc 拆解子表与复合活外键（active_ref 口径与 V71/V74 一致：deleted=0 -> 0）；
--   5. 幂等回填存量历史工资明细到 erp_payroll_item_alloc，并按项目类型回填拆分列。
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. erp_worker: 计薪方式与默认月薪
-- -----------------------------------------------------------------------------
ALTER TABLE erp_worker
    ADD COLUMN IF NOT EXISTS pay_mode varchar(16) NOT NULL DEFAULT 'DAILY',
    ADD COLUMN IF NOT EXISTS default_monthly_salary numeric(24,6) NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_erp_worker_pay_mode'
          AND conrelid = 'erp_worker'::regclass
    ) THEN
        ALTER TABLE erp_worker
            ADD CONSTRAINT ck_erp_worker_pay_mode
            CHECK (pay_mode IN ('DAILY', 'MONTHLY'));
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_erp_worker_monthly_salary'
          AND conrelid = 'erp_worker'::regclass
    ) THEN
        ALTER TABLE erp_worker
            ADD CONSTRAINT ck_erp_worker_monthly_salary
            CHECK (default_monthly_salary IS NULL OR default_monthly_salary >= 0);
    END IF;
END $$;

COMMENT ON COLUMN erp_worker.pay_mode IS '计薪方式：DAILY 按日记工，MONTHLY 固定月薪';
COMMENT ON COLUMN erp_worker.default_monthly_salary IS '固定月薪人员的默认月薪（元/月），DAILY 可为空';

-- -----------------------------------------------------------------------------
-- 2. erp_payroll: 公司月度合并草稿唯一约束（保留历史 uk_erp_payroll_draft_scope）
-- -----------------------------------------------------------------------------
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_payroll_draft_all
    ON erp_payroll (period_ym)
    WHERE deleted = 0 AND scope_type = 'ALL' AND status = 0;

-- -----------------------------------------------------------------------------
-- 3. erp_payroll_item: 支持合并单每人一行，保留历史按项目行兼容
-- -----------------------------------------------------------------------------
ALTER TABLE erp_payroll_item
    ALTER COLUMN project_id DROP NOT NULL;

ALTER TABLE erp_payroll_item
    ADD COLUMN IF NOT EXISTS pay_mode varchar(16) NOT NULL DEFAULT 'DAILY',
    ADD COLUMN IF NOT EXISTS project_work_amount numeric(24,6) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS overhead_work_amount numeric(24,6) NOT NULL DEFAULT 0;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_erp_payroll_item_pay_mode'
          AND conrelid = 'erp_payroll_item'::regclass
    ) THEN
        ALTER TABLE erp_payroll_item
            ADD CONSTRAINT ck_erp_payroll_item_pay_mode
            CHECK (pay_mode IN ('DAILY', 'MONTHLY'));
    END IF;
END $$;

DROP INDEX IF EXISTS uk_erp_payroll_item;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_payroll_item_worker
    ON erp_payroll_item (payroll_id, worker_id)
    WHERE deleted = 0 AND project_id IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_payroll_item_legacy
    ON erp_payroll_item (payroll_id, worker_id, project_id)
    WHERE deleted = 0 AND project_id IS NOT NULL;

COMMENT ON COLUMN erp_payroll_item.pay_mode IS '计薪方式快照：DAILY 按日记工，MONTHLY 固定月薪';
COMMENT ON COLUMN erp_payroll_item.project_work_amount IS '归属真实工程项目的工费/工资合计（元）';
COMMENT ON COLUMN erp_payroll_item.overhead_work_amount IS '归属公司公共费用（OVERHEAD）的工费/月薪合计（元）';

-- -----------------------------------------------------------------------------
-- 4. 新增拆解子表 erp_payroll_item_alloc
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_payroll_item_alloc_seq START 1;

CREATE TABLE IF NOT EXISTS erp_payroll_item_alloc (
    id int8 NOT NULL,
    payroll_id int8 NOT NULL,
    payroll_item_id int8 NOT NULL,
    worker_id int8 NOT NULL,
    project_id int8 NOT NULL,
    source_kind varchar(16) NOT NULL DEFAULT 'WORK_LOG',
    normal_hours numeric(9,2) NOT NULL DEFAULT 0,
    overtime_hours numeric(9,2) NOT NULL DEFAULT 0,
    work_amount numeric(24,6) NOT NULL DEFAULT 0,
    remark varchar(500) NULL,
    creator varchar(64) NULL DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) NULL DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted int2 NOT NULL DEFAULT 0,
    active_ref int2 GENERATED ALWAYS AS (CASE WHEN deleted = 0 THEN 0 ELSE NULL END) STORED
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'pk_erp_payroll_item_alloc'
          AND conrelid = 'erp_payroll_item_alloc'::regclass
    ) THEN
        ALTER TABLE erp_payroll_item_alloc
            ADD CONSTRAINT pk_erp_payroll_item_alloc PRIMARY KEY (id);
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_erp_payroll_item_alloc_source_kind'
          AND conrelid = 'erp_payroll_item_alloc'::regclass
    ) THEN
        ALTER TABLE erp_payroll_item_alloc
            ADD CONSTRAINT ck_erp_payroll_item_alloc_source_kind
            CHECK (source_kind IN ('WORK_LOG', 'MONTHLY_SALARY'));
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_payroll_item_alloc
    ON erp_payroll_item_alloc (payroll_item_id, project_id, source_kind)
    WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_erp_payroll_item_alloc_01
    ON erp_payroll_item_alloc (payroll_id);
CREATE INDEX IF NOT EXISTS idx_erp_payroll_item_alloc_02
    ON erp_payroll_item_alloc (project_id);
CREATE INDEX IF NOT EXISTS idx_erp_payroll_item_alloc_03
    ON erp_payroll_item_alloc (worker_id);

DO $$
BEGIN
    -- V71/V74 仅将 erp_payroll_item 作为子表，未创建 UNIQUE (id, deleted)；
    -- 为复合活外键 fk_payroll_alloc_item_live 补齐父表唯一约束。
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'uk_erp_payroll_item_id_deleted'
          AND conrelid = 'erp_payroll_item'::regclass
    ) THEN
        ALTER TABLE erp_payroll_item
            ADD CONSTRAINT uk_erp_payroll_item_id_deleted UNIQUE (id, deleted);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_payroll_alloc_hdr_live'
          AND conrelid = 'erp_payroll_item_alloc'::regclass
    ) THEN
        ALTER TABLE erp_payroll_item_alloc
            ADD CONSTRAINT fk_payroll_alloc_hdr_live
            FOREIGN KEY (payroll_id, active_ref)
            REFERENCES erp_payroll (id, deleted)
            NOT VALID;
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_payroll_alloc_item_live'
          AND conrelid = 'erp_payroll_item_alloc'::regclass
    ) THEN
        ALTER TABLE erp_payroll_item_alloc
            ADD CONSTRAINT fk_payroll_alloc_item_live
            FOREIGN KEY (payroll_item_id, active_ref)
            REFERENCES erp_payroll_item (id, deleted)
            NOT VALID;
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_payroll_alloc_proj_live'
          AND conrelid = 'erp_payroll_item_alloc'::regclass
    ) THEN
        ALTER TABLE erp_payroll_item_alloc
            ADD CONSTRAINT fk_payroll_alloc_proj_live
            FOREIGN KEY (project_id, active_ref)
            REFERENCES erp_project (id, deleted)
            NOT VALID;
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_payroll_alloc_worker_live'
          AND conrelid = 'erp_payroll_item_alloc'::regclass
    ) THEN
        ALTER TABLE erp_payroll_item_alloc
            ADD CONSTRAINT fk_payroll_alloc_worker_live
            FOREIGN KEY (worker_id, active_ref)
            REFERENCES erp_worker (id, deleted)
            NOT VALID;
    END IF;
END $$;

COMMENT ON TABLE erp_payroll_item_alloc IS '工资明细项目拆解子表（按明细 × 项目 × 来源唯一）';

-- -----------------------------------------------------------------------------
-- 5. 存量历史数据幂等回填
-- -----------------------------------------------------------------------------
INSERT INTO erp_payroll_item_alloc (
    id, payroll_id, payroll_item_id, worker_id, project_id,
    source_kind, normal_hours, overtime_hours, work_amount, remark,
    creator, create_time, updater, update_time, deleted
)
SELECT
    nextval('erp_payroll_item_alloc_seq'),
    i.payroll_id,
    i.id,
    i.worker_id,
    i.project_id,
    'WORK_LOG',
    i.normal_hours,
    i.overtime_hours,
    i.work_amount,
    i.remark,
    COALESCE(i.creator, 'flyway'),
    i.create_time,
    COALESCE(i.updater, 'flyway'),
    i.update_time,
    0
FROM erp_payroll_item i
WHERE i.deleted = 0
  AND i.project_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM erp_payroll_item_alloc a
      WHERE a.deleted = 0
        AND a.payroll_item_id = i.id
        AND a.project_id = i.project_id
        AND a.source_kind = 'WORK_LOG'
  );

UPDATE erp_payroll_item i
SET project_work_amount = CASE
        WHEN p.project_type = 'OVERHEAD' THEN 0
        ELSE i.work_amount
    END,
    overhead_work_amount = CASE
        WHEN p.project_type = 'OVERHEAD' THEN i.work_amount
        ELSE 0
    END
FROM erp_project p
WHERE i.deleted = 0
  AND i.project_id IS NOT NULL
  AND p.id = i.project_id;
