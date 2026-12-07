-- =============================================================================
-- V25: erp 账户与总账（P0b）
-- 依据：docs/p0b-technical-design.md §3；docs/local-business-finance-plan.md。
-- 说明：
--   * 新增 erp_fin_account_transfer（账户转账）与 erp_fin_other_entry（其他收支）；
--   * 约定与 V18 一致：每表一个序列、id 不写 DEFAULT、BaseDO 五列、
--     无 tenant_id/外键；金额 numeric(24,6)；唯一索引均为 partial（deleted=0）；
--   * 所有 DDL 均可重复执行（序列/表/索引 IF NOT EXISTS，PK 用 DO 块判重）；
--   * 菜单按钮 31342-31344 挂账户管理 680，31345-31346 挂收支明细总账 31023；
--   * role 1（super_admin）与 role 300（erp）按 role_id + menu_id 判重补齐授权；
--   * 结尾 setval system_menu_seq / system_role_menu_seq。
-- =============================================================================

-- ----------------------------
-- erp_fin_account_transfer（账户转账）
-- status: 10 已生效 / 40 已作废；保存即生效，作废后不再进入总账。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_account_transfer_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_account_transfer (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  from_account_id int8 NOT NULL,
  to_account_id int8 NOT NULL,
  transfer_date date NOT NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  status int2 NOT NULL DEFAULT 10,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'pk_erp_fin_account_transfer'
  ) THEN
    ALTER TABLE erp_fin_account_transfer
      ADD CONSTRAINT pk_erp_fin_account_transfer PRIMARY KEY (id);
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_account_transfer_no
  ON erp_fin_account_transfer (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_account_transfer_01
  ON erp_fin_account_transfer (from_account_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_account_transfer_02
  ON erp_fin_account_transfer (to_account_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_account_transfer_03
  ON erp_fin_account_transfer (transfer_date);
CREATE INDEX IF NOT EXISTS idx_erp_fin_account_transfer_04
  ON erp_fin_account_transfer (status);
COMMENT ON TABLE erp_fin_account_transfer IS '账户转账（status 10 已生效 / 40 已作废）';
COMMENT ON COLUMN erp_fin_account_transfer.id IS '转账编号';
COMMENT ON COLUMN erp_fin_account_transfer.no IS '转账单号，格式 ZZ + yyyyMMdd + 6 位自增';
COMMENT ON COLUMN erp_fin_account_transfer.from_account_id IS '转出账户编号（erp_account.id）';
COMMENT ON COLUMN erp_fin_account_transfer.to_account_id IS '转入账户编号（erp_account.id）';
COMMENT ON COLUMN erp_fin_account_transfer.transfer_date IS '转账日期';
COMMENT ON COLUMN erp_fin_account_transfer.amount IS '转账金额，单位：元';
COMMENT ON COLUMN erp_fin_account_transfer.status IS '状态：10 已生效 / 40 已作废';
COMMENT ON COLUMN erp_fin_account_transfer.remark IS '备注';
COMMENT ON COLUMN erp_fin_account_transfer.creator IS '创建者';
COMMENT ON COLUMN erp_fin_account_transfer.create_time IS '创建时间';
COMMENT ON COLUMN erp_fin_account_transfer.updater IS '更新者';
COMMENT ON COLUMN erp_fin_account_transfer.update_time IS '更新时间';
COMMENT ON COLUMN erp_fin_account_transfer.deleted IS '是否删除';

-- ----------------------------
-- erp_fin_other_entry（其他收入/支出）
-- direction: IN 收入 / OUT 支出；status: 10 已生效 / 40 已作废。
-- ----------------------------
CREATE SEQUENCE IF NOT EXISTS erp_fin_other_entry_seq START 1;
CREATE TABLE IF NOT EXISTS erp_fin_other_entry (
  id int8 NOT NULL,
  no varchar(64) NOT NULL,
  account_id int8 NOT NULL,
  entry_date date NOT NULL,
  direction varchar(8) NOT NULL,
  category varchar(64) NULL,
  amount numeric(24,6) NOT NULL DEFAULT 0,
  project_id int8 NULL,
  counterparty varchar(128) NULL,
  status int2 NOT NULL DEFAULT 10,
  remark varchar(500) NULL,
  creator varchar(64) NULL DEFAULT '',
  create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater varchar(64) NULL DEFAULT '',
  update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted int2 NOT NULL DEFAULT 0
);
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'pk_erp_fin_other_entry'
  ) THEN
    ALTER TABLE erp_fin_other_entry
      ADD CONSTRAINT pk_erp_fin_other_entry PRIMARY KEY (id);
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_other_entry_no
  ON erp_fin_other_entry (no) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_erp_fin_other_entry_01
  ON erp_fin_other_entry (account_id);
CREATE INDEX IF NOT EXISTS idx_erp_fin_other_entry_02
  ON erp_fin_other_entry (entry_date);
CREATE INDEX IF NOT EXISTS idx_erp_fin_other_entry_03
  ON erp_fin_other_entry (direction);
CREATE INDEX IF NOT EXISTS idx_erp_fin_other_entry_04
  ON erp_fin_other_entry (status);
CREATE INDEX IF NOT EXISTS idx_erp_fin_other_entry_05
  ON erp_fin_other_entry (project_id);
COMMENT ON TABLE erp_fin_other_entry IS '其他收入/支出登记（status 10 已生效 / 40 已作废）';
COMMENT ON COLUMN erp_fin_other_entry.id IS '其他收支编号';
COMMENT ON COLUMN erp_fin_other_entry.no IS '单据号，格式 QT + yyyyMMdd + 6 位自增';
COMMENT ON COLUMN erp_fin_other_entry.account_id IS '资金账户编号（erp_account.id）';
COMMENT ON COLUMN erp_fin_other_entry.entry_date IS '收支日期';
COMMENT ON COLUMN erp_fin_other_entry.direction IS '方向：IN 收入 / OUT 支出';
COMMENT ON COLUMN erp_fin_other_entry.category IS '收支类别';
COMMENT ON COLUMN erp_fin_other_entry.amount IS '金额，单位：元';
COMMENT ON COLUMN erp_fin_other_entry.project_id IS '项目编号（erp_project.id，可为空）';
COMMENT ON COLUMN erp_fin_other_entry.counterparty IS '对方名称';
COMMENT ON COLUMN erp_fin_other_entry.status IS '状态：10 已生效 / 40 已作废';
COMMENT ON COLUMN erp_fin_other_entry.remark IS '备注';
COMMENT ON COLUMN erp_fin_other_entry.creator IS '创建者';
COMMENT ON COLUMN erp_fin_other_entry.create_time IS '创建时间';
COMMENT ON COLUMN erp_fin_other_entry.updater IS '更新者';
COMMENT ON COLUMN erp_fin_other_entry.update_time IS '更新时间';
COMMENT ON COLUMN erp_fin_other_entry.deleted IS '是否删除';

-- ---------------------------------------------------------------------------
-- 菜单按钮
--   680 账户管理：31342 查询 / 31343 转账 / 31344 作废；
--   31023 收支明细总账：31345 其他收支登记 / 31346 其他收支作废。
-- ---------------------------------------------------------------------------
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES (31342, '账户转账查询', 'erp:account:transfer:query', 3, 6, 680, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31343, '账户转账', 'erp:account:transfer:create', 3, 7, 680, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31344, '账户转账作废', 'erp:account:transfer:void', 3, 8, 680, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31345, '其他收支登记', 'erp:fund-ledger:entry:create', 3, 3, 31023, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
       (31346, '其他收支作废', 'erp:fund-ledger:entry:void', 3, 4, 31023, '', '',
        NULL, NULL, 0, true, true, true,
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
-- 仅当同 ID 行确实是本迁移的权限串时才更新（含恢复软删）；被其他菜单占用时不覆盖
ON CONFLICT (id) DO UPDATE SET
    name = EXCLUDED.name,
    permission = EXCLUDED.permission,
    type = EXCLUDED.type,
    sort = EXCLUDED.sort,
    parent_id = EXCLUDED.parent_id,
    path = EXCLUDED.path,
    icon = EXCLUDED.icon,
    component = EXCLUDED.component,
    component_name = EXCLUDED.component_name,
    status = EXCLUDED.status,
    visible = EXCLUDED.visible,
    keep_alive = EXCLUDED.keep_alive,
    always_show = EXCLUDED.always_show,
    updater = EXCLUDED.updater,
    update_time = EXCLUDED.update_time,
    deleted = 0
WHERE system_menu.permission = EXCLUDED.permission;

-- ID 冲突时上面的 DO UPDATE 不会覆盖他人菜单，这里显式失败，避免权限串静默缺失后继续授权
DO $$
DECLARE missing text;
BEGIN
    SELECT string_agg(v.permission, ', ') INTO missing
    FROM (VALUES
        (31342, 'erp:account:transfer:query'),
        (31343, 'erp:account:transfer:create'),
        (31344, 'erp:account:transfer:void'),
        (31345, 'erp:fund-ledger:entry:create'),
        (31346, 'erp:fund-ledger:entry:void')
    ) AS v(id, permission)
    WHERE NOT EXISTS (
        SELECT 1 FROM system_menu m
        WHERE m.id = v.id AND m.permission = v.permission AND m.deleted = 0
    );
    IF missing IS NOT NULL THEN
        RAISE EXCEPTION 'V25 菜单按钮 ID 被占用，缺少权限: %', missing;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 授权：role 1（super_admin）与 role 300（erp）
--   按 role_id + menu_id + deleted=0 判重；菜单存在才授权；
--   ID 取 system_role_menu 当前最大值顺延，ON CONFLICT 兜底。
-- ---------------------------------------------------------------------------
WITH missing_grant AS (
    SELECT v.role_id,
           v.menu_id,
           ROW_NUMBER() OVER (ORDER BY v.role_id, v.menu_id) AS seq
    FROM (VALUES
        (1,   31342, 'erp:account:transfer:query'),
        (1,   31343, 'erp:account:transfer:create'),
        (1,   31344, 'erp:account:transfer:void'),
        (1,   31345, 'erp:fund-ledger:entry:create'),
        (1,   31346, 'erp:fund-ledger:entry:void'),
        (300, 31342, 'erp:account:transfer:query'),
        (300, 31343, 'erp:account:transfer:create'),
        (300, 31344, 'erp:account:transfer:void'),
        (300, 31345, 'erp:fund-ledger:entry:create'),
        (300, 31346, 'erp:fund-ledger:entry:void')
    ) AS v(role_id, menu_id, permission)
    WHERE EXISTS (
        SELECT 1
        FROM system_menu m
        WHERE m.id = v.menu_id
          AND m.permission = v.permission
          AND m.deleted = 0
    )
      AND NOT EXISTS (
        SELECT 1
        FROM system_role_menu rm
        WHERE rm.role_id = v.role_id
          AND rm.menu_id = v.menu_id
          AND rm.deleted = 0
    )
), id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + missing_grant.seq,
       missing_grant.role_id,
       missing_grant.menu_id,
       'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, 1
FROM missing_grant
CROSS JOIN id_base
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 推进序列
-- ---------------------------------------------------------------------------
SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
