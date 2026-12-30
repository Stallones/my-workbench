-- Deterministic Playwright fixtures for verify-web-antd.
-- Runs only against the disposable PostgreSQL container created by verify.mjs.
-- All rows use verify-specific IDs/prefixes and can be upserted repeatedly.

BEGIN;

-- ----------------------------
-- File storage config (switch id=4 DBFileClient to master with relative domain)
-- ----------------------------
UPDATE infra_file_config
SET master = (id = 4),
    config = CASE
      WHEN id = 4 THEN '{"@class":"cn.iocoder.yudao.module.infra.framework.file.core.client.db.DBFileClientConfig","domain":""}'
      ELSE config
    END
WHERE deleted = 0;

-- ----------------------------
-- Projects
-- ----------------------------
INSERT INTO erp_project (
  id, no, name, status, location, start_date, end_date, contract_amount,
  default_status, remark, creator, create_time, updater, update_time, deleted
)
VALUES
  (
    900001, 'VP-202611', '验收项目 2026年11月', 10, '验收工地',
    DATE '2026-11-01', DATE '2026-11-30', 1000000.000000,
    true, 'verify-web-antd matrix fixture',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    900002, 'VP-EMPTY-202611', '验收空项目 2026年11月', 10, '验收空工地',
    DATE '2026-11-01', DATE '2026-11-30', 0.000000,
    false, 'verify-web-antd empty-state fixture',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    900003, 'VP-FULL-202612', '验收整月项目 2026年12月', 10, '验收整月工地',
    DATE '2026-12-01', DATE '2026-12-31', 1000000.000000,
    false, 'verify-web-antd full-month 31-day layout fixture',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  )
ON CONFLICT (id) DO UPDATE
SET no             = EXCLUDED.no,
    name           = EXCLUDED.name,
    status         = EXCLUDED.status,
    location       = EXCLUDED.location,
    start_date     = EXCLUDED.start_date,
    end_date       = EXCLUDED.end_date,
    contract_amount = EXCLUDED.contract_amount,
    default_status = EXCLUDED.default_status,
    remark         = EXCLUDED.remark,
    updater        = EXCLUDED.updater,
    update_time    = CURRENT_TIMESTAMP,
    deleted        = 0;

-- ----------------------------
-- Work type and workers
-- ----------------------------
INSERT INTO erp_work_type (
  id, code, name, default_daily_wage, status, sort, remark,
  creator, create_time, updater, update_time, deleted
)
VALUES (
  900001, 'WGVERIFY-TYPE', '验收工种', 300.000000, 0, 1,
  'verify-web-antd fixture',
  'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
)
ON CONFLICT (id) DO UPDATE
SET code               = EXCLUDED.code,
    name               = EXCLUDED.name,
    default_daily_wage = EXCLUDED.default_daily_wage,
    status             = EXCLUDED.status,
    sort               = EXCLUDED.sort,
    remark             = EXCLUDED.remark,
    updater            = EXCLUDED.updater,
    update_time        = CURRENT_TIMESTAMP,
    deleted            = 0;

INSERT INTO erp_worker (
  id, no, name, work_type_id, default_daily_wage, entry_date, leave_date,
  status, tax_type, remark, creator, create_time, updater, update_time, deleted
)
VALUES
  (
    900101, 'WGVERIFY-001', '验收甲', 900001, 300.000000,
    DATE '2026-11-01', NULL, 0, 'NONE', 'verify-web-antd active worker A',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    900102, 'WGVERIFY-002', '验收乙', 900001, 270.000000,
    DATE '2026-11-05', DATE '2026-11-20', 0, 'NONE', 'verify-web-antd active worker B',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    900103, 'WGVERIFY-003', '验收丙', 900001, 240.000000,
    DATE '2026-11-08', NULL, 0, 'NONE', 'verify-web-antd zero-record worker C',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    900104, 'WGVERIFY-004', '验收丁', 900001, 300.000000,
    DATE '2026-10-01', DATE '2026-10-31', 10, 'NONE', 'verify-web-antd left worker D',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    900105, 'WGVERIFY-005', '验收戊', 900001, 260.000000,
    DATE '2026-11-12', NULL, 0, 'NONE', 'verify-web-antd future worker E',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    900106, 'WGVERIFY-006', '验收全月', 900001, 300.000000,
    DATE '2026-12-01', NULL, 0, 'NONE', 'verify-web-antd full-month worker F',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  )
ON CONFLICT (id) DO UPDATE
SET no                 = EXCLUDED.no,
    name               = EXCLUDED.name,
    work_type_id       = EXCLUDED.work_type_id,
    default_daily_wage = EXCLUDED.default_daily_wage,
    entry_date         = EXCLUDED.entry_date,
    leave_date         = EXCLUDED.leave_date,
    status             = EXCLUDED.status,
    tax_type           = EXCLUDED.tax_type,
    remark             = EXCLUDED.remark,
    updater            = EXCLUDED.updater,
    update_time        = CURRENT_TIMESTAMP,
    deleted            = 0;

-- ----------------------------
-- Attendance work logs
-- L1 confirmed on 2026-11-02 (worker A FULL 300)
-- L2 submitted on 2026-11-10 (worker A HALF + 1h OT = 200, worker B FULL = 270)
-- L3 confirmed on 2026-11-11 (worker A LEAVE = 0)
-- ----------------------------
INSERT INTO erp_work_log (
  id, no, project_id, team_id, work_date, weather, recorder_user_id, status,
  total_amount, confirm_user_id, confirm_time, remark,
  creator, create_time, updater, update_time, deleted
)
VALUES
  (
    9001001, 'WGVERIFY-WL-20261102', 900001, NULL, DATE '2026-11-02', '晴',
    1, 10, 300.000000, 1, TIMESTAMP '2026-11-02 18:00:00',
    'verify-web-antd confirmed attendance',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9001002, 'WGVERIFY-WL-20261110', 900001, NULL, DATE '2026-11-10', '多云',
    1, 5, 470.000000, NULL, NULL,
    'verify-web-antd submitted attendance',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9001003, 'WGVERIFY-WL-20261111', 900001, NULL, DATE '2026-11-11', '阴',
    1, 10, 0.000000, 1, TIMESTAMP '2026-11-11 18:00:00',
    'verify-web-antd confirmed leave',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9001004, 'WGVERIFY-WL-20261231', 900003, NULL, DATE '2026-12-31', '晴',
    1, 10, 300.000000, 1, TIMESTAMP '2026-12-31 18:00:00',
    'verify-web-antd full-month layout anchor',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  )
ON CONFLICT (id) DO UPDATE
SET no              = EXCLUDED.no,
    project_id      = EXCLUDED.project_id,
    team_id         = EXCLUDED.team_id,
    work_date       = EXCLUDED.work_date,
    weather         = EXCLUDED.weather,
    recorder_user_id = EXCLUDED.recorder_user_id,
    status          = EXCLUDED.status,
    total_amount    = EXCLUDED.total_amount,
    confirm_user_id = EXCLUDED.confirm_user_id,
    confirm_time    = EXCLUDED.confirm_time,
    remark          = EXCLUDED.remark,
    updater         = EXCLUDED.updater,
    update_time     = CURRENT_TIMESTAMP,
    deleted         = 0;

INSERT INTO erp_work_log_item (
  id, log_id, worker_id, team_id, work_type_id, work_date, attendance_type,
  normal_hours, overtime_hours, rate_id, unit_price, overtime_multiplier,
  daily_wage, overtime_pay, amount, payroll_id, remark,
  creator, create_time, updater, update_time, deleted
)
VALUES
  (
    9002001, 9001001, 900101, NULL, 900001, DATE '2026-11-02', 'FULL',
    9.00, 0.00, NULL, 33.333333, 1.000000,
    300.000000, 0.000000, 300.000000, NULL, '已确认全勤',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9002002, 9001002, 900101, NULL, 900001, DATE '2026-11-10', 'HALF',
    4.50, 1.00, NULL, 33.333333, 1.500000,
    300.000000, 50.000000, 200.000000, NULL, '待确认半勤加班',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9002003, 9001002, 900102, NULL, 900001, DATE '2026-11-10', 'FULL',
    9.00, 0.00, NULL, 30.000000, 1.000000,
    270.000000, 0.000000, 270.000000, NULL, '待确认全勤',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9002004, 9001003, 900101, NULL, 900001, DATE '2026-11-11', 'LEAVE',
    0.00, 0.00, NULL, 33.333333, 1.000000,
    300.000000, 0.000000, 0.000000, NULL, '已确认请假',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9002005, 9001004, 900106, NULL, 900001, DATE '2026-12-31', 'FULL',
    9.00, 0.00, NULL, 33.333333, 1.000000,
    300.000000, 0.000000, 300.000000, NULL, '整月矩阵末日出勤',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  )
ON CONFLICT (id) DO UPDATE
SET log_id               = EXCLUDED.log_id,
    worker_id            = EXCLUDED.worker_id,
    team_id              = EXCLUDED.team_id,
    work_type_id         = EXCLUDED.work_type_id,
    work_date            = EXCLUDED.work_date,
    attendance_type      = EXCLUDED.attendance_type,
    normal_hours         = EXCLUDED.normal_hours,
    overtime_hours       = EXCLUDED.overtime_hours,
    rate_id              = EXCLUDED.rate_id,
    unit_price           = EXCLUDED.unit_price,
    overtime_multiplier  = EXCLUDED.overtime_multiplier,
    daily_wage           = EXCLUDED.daily_wage,
    overtime_pay         = EXCLUDED.overtime_pay,
    amount               = EXCLUDED.amount,
    payroll_id           = EXCLUDED.payroll_id,
    remark               = EXCLUDED.remark,
    updater              = EXCLUDED.updater,
    update_time          = CURRENT_TIMESTAMP,
    deleted              = 0;

-- ----------------------------
-- Meal records
-- 2026-11-02: confirmed lunch (A 1), draft dinner (A 2) -> mixed cell for A
-- 2026-11-10: draft lunch (A 1, B 2)
-- 2026-11-11: confirmed dinner (A 1, B 1)
-- ----------------------------
INSERT INTO erp_meal_record (
  id, no, project_id, meal_date, meal_type, meal_count, unit_price,
  total_amount, payee_name, status, paid_amount, recorder_user_id,
  confirm_user_id, confirm_time, remark,
  creator, create_time, updater, update_time, deleted
)
VALUES
  (
    9003001, 'WGVERIFY-CF-20261102-L', 900001, DATE '2026-11-02', 'LUNCH',
    1, 20.000000, 20.000000, '验收食堂', 10, 0.000000, 1,
    1, TIMESTAMP '2026-11-02 12:30:00', 'verify-web-antd confirmed lunch',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9003002, 'WGVERIFY-CF-20261102-D', 900001, DATE '2026-11-02', 'DINNER',
    2, 25.000000, 50.000000, '验收食堂', 0, 0.000000, 1,
    NULL, NULL, 'verify-web-antd draft dinner',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9003003, 'WGVERIFY-CF-20261110-L', 900001, DATE '2026-11-10', 'LUNCH',
    3, 22.000000, 66.000000, '验收食堂', 0, 0.000000, 1,
    NULL, NULL, 'verify-web-antd draft lunch',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9003004, 'WGVERIFY-CF-20261111-D', 900001, DATE '2026-11-11', 'DINNER',
    2, 25.000000, 50.000000, '验收食堂', 10, 0.000000, 1,
    1, TIMESTAMP '2026-11-11 18:30:00', 'verify-web-antd confirmed dinner',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  )
ON CONFLICT (id) DO UPDATE
SET no              = EXCLUDED.no,
    project_id      = EXCLUDED.project_id,
    meal_date       = EXCLUDED.meal_date,
    meal_type       = EXCLUDED.meal_type,
    meal_count      = EXCLUDED.meal_count,
    unit_price      = EXCLUDED.unit_price,
    total_amount    = EXCLUDED.total_amount,
    payee_name      = EXCLUDED.payee_name,
    status          = EXCLUDED.status,
    settlement_id   = NULL,
    paid_amount     = EXCLUDED.paid_amount,
    recorder_user_id = EXCLUDED.recorder_user_id,
    confirm_user_id = EXCLUDED.confirm_user_id,
    confirm_time    = EXCLUDED.confirm_time,
    remark          = EXCLUDED.remark,
    updater         = EXCLUDED.updater,
    update_time     = CURRENT_TIMESTAMP,
    deleted         = 0;

INSERT INTO erp_meal_record_item (
  id, record_id, worker_id, work_type_id, meal_portions,
  unit_price, amount, remark,
  creator, create_time, updater, update_time, deleted
)
VALUES
  (
    9004001, 9003001, 900101, 900001, 1,
    20.000000, 20.000000, '中餐已确认',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9004002, 9003002, 900101, 900001, 2,
    25.000000, 50.000000, '晚餐草稿',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9004003, 9003003, 900101, 900001, 1,
    22.000000, 22.000000, '中餐草稿甲',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9004004, 9003003, 900102, 900001, 2,
    22.000000, 44.000000, '中餐草稿乙',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9004005, 9003004, 900101, 900001, 1,
    25.000000, 25.000000, '晚餐已确认甲',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  ),
  (
    9004006, 9003004, 900102, 900001, 1,
    25.000000, 25.000000, '晚餐已确认乙',
    'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
  )
ON CONFLICT (id) DO UPDATE
SET record_id     = EXCLUDED.record_id,
    worker_id     = EXCLUDED.worker_id,
    work_type_id  = EXCLUDED.work_type_id,
    meal_portions = EXCLUDED.meal_portions,
    unit_price    = EXCLUDED.unit_price,
    amount        = EXCLUDED.amount,
    remark        = EXCLUDED.remark,
    updater       = EXCLUDED.updater,
    update_time   = CURRENT_TIMESTAMP,
    deleted       = 0;

SELECT setval('erp_project_seq', GREATEST(900003, COALESCE((SELECT MAX(id) FROM erp_project), 0)), true);
SELECT setval('erp_work_type_seq', GREATEST(900001, COALESCE((SELECT MAX(id) FROM erp_work_type), 0)), true);
SELECT setval('erp_worker_seq', GREATEST(900106, COALESCE((SELECT MAX(id) FROM erp_worker), 0)), true);
SELECT setval('erp_work_log_seq', GREATEST(9001004, COALESCE((SELECT MAX(id) FROM erp_work_log), 0)), true);
SELECT setval('erp_work_log_item_seq', GREATEST(9002005, COALESCE((SELECT MAX(id) FROM erp_work_log_item), 0)), true);
SELECT setval('erp_meal_record_seq', GREATEST(9003004, COALESCE((SELECT MAX(id) FROM erp_meal_record), 0)), true);
SELECT setval('erp_meal_record_item_seq', GREATEST(9004006, COALESCE((SELECT MAX(id) FROM erp_meal_record_item), 0)), true);
SELECT setval('erp_meal_settlement_seq', GREATEST(1, COALESCE((SELECT MAX(id) FROM erp_meal_settlement), 1)), (SELECT COUNT(*) > 0 FROM erp_meal_settlement));

-- ----------------------------
-- Baseline master fixtures (warehouse, project warehouse, supplier, account)
-- ----------------------------
INSERT INTO erp_warehouse (
  id, name, address, sort, remark, status, default_status,
  creator, create_time, updater, update_time, deleted
)
VALUES (
  900001, '验收一号现场仓', '验收工地仓库', 1, 'verify-web-antd warehouse fixture',
  0, true, 'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
)
ON CONFLICT (id) DO UPDATE
SET name           = EXCLUDED.name,
    address        = EXCLUDED.address,
    sort           = EXCLUDED.sort,
    remark         = EXCLUDED.remark,
    status         = EXCLUDED.status,
    default_status = EXCLUDED.default_status,
    updater        = EXCLUDED.updater,
    update_time    = CURRENT_TIMESTAMP,
    deleted        = 0;

INSERT INTO erp_project_warehouse (
  id, project_id, warehouse_id, is_default, remark,
  creator, create_time, updater, update_time, deleted
)
VALUES (
  900001, 900001, 900001, true, 'verify-web-antd project warehouse fixture',
  'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
)
ON CONFLICT (id) DO UPDATE
SET project_id   = EXCLUDED.project_id,
    warehouse_id = EXCLUDED.warehouse_id,
    is_default   = EXCLUDED.is_default,
    remark       = EXCLUDED.remark,
    updater      = EXCLUDED.updater,
    update_time  = CURRENT_TIMESTAMP,
    deleted      = 0;

INSERT INTO erp_supplier (
  id, name, supplier_type, status, sort, remark,
  creator, create_time, updater, update_time, deleted
)
VALUES (
  900001, '验收建材供应商', 'MATERIAL', 0, 1, 'verify-web-antd supplier fixture',
  'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
)
ON CONFLICT (id) DO UPDATE
SET name          = EXCLUDED.name,
    supplier_type = EXCLUDED.supplier_type,
    status        = EXCLUDED.status,
    sort          = EXCLUDED.sort,
    remark        = EXCLUDED.remark,
    updater       = EXCLUDED.updater,
    update_time   = CURRENT_TIMESTAMP,
    deleted       = 0;

INSERT INTO erp_account (
  id, name, no, status, sort, default_status,
  account_type, holder_name, account_holder_name, bank_account_no,
  bank_name, bank_branch_name, bank_province, bank_city, bank_union_no,
  remark, creator, create_time, updater, update_time, deleted
)
VALUES (
  900001, '验收建行基准户', 'ACC-VERIFY-001', 0, 1, true,
  'PUBLIC', NULL, '验收建设工程有限公司', '6227000012345678901',
  '中国建设银行', '中国建设银行股份有限公司验收支行', '湖北省', '武汉市', '105521000001',
  'verify-web-antd public account fixture',
  'verify-web-antd', CURRENT_TIMESTAMP, 'verify-web-antd', CURRENT_TIMESTAMP, 0
)
ON CONFLICT (id) DO UPDATE
SET name                = EXCLUDED.name,
    no                  = EXCLUDED.no,
    status              = EXCLUDED.status,
    sort                = EXCLUDED.sort,
    default_status      = EXCLUDED.default_status,
    account_type        = EXCLUDED.account_type,
    holder_name         = EXCLUDED.holder_name,
    account_holder_name = EXCLUDED.account_holder_name,
    bank_account_no     = EXCLUDED.bank_account_no,
    bank_name           = EXCLUDED.bank_name,
    bank_branch_name    = EXCLUDED.bank_branch_name,
    bank_province       = EXCLUDED.bank_province,
    bank_city           = EXCLUDED.bank_city,
    bank_union_no       = EXCLUDED.bank_union_no,
    remark              = EXCLUDED.remark,
    updater             = EXCLUDED.updater,
    update_time         = CURRENT_TIMESTAMP,
    deleted             = 0;

SELECT setval('erp_warehouse_seq', GREATEST(900001, COALESCE((SELECT MAX(id) FROM erp_warehouse), 0)), true);
SELECT setval('erp_project_warehouse_seq', GREATEST(900001, COALESCE((SELECT MAX(id) FROM erp_project_warehouse), 0)), true);
SELECT setval('erp_supplier_seq', GREATEST(900001, COALESCE((SELECT MAX(id) FROM erp_supplier), 0)), true);
SELECT setval('erp_account_seq', GREATEST(900001, COALESCE((SELECT MAX(id) FROM erp_account), 0)), true);

COMMIT;
