-- V55: 工人档案工号自增序列（50001 起）+ 记工单待确认状态（status = 5）

-- ---------------------------------------------------------------------------
-- 1. 工人档案工号自增序列（50001 起步；若已有纯数字工号 >= 50001 则顺延）
-- ---------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS erp_worker_no_seq MINVALUE 50000 START WITH 50001 INCREMENT BY 1;

SELECT setval(
  'erp_worker_no_seq',
  GREATEST(
    50000,
    COALESCE((SELECT MAX(no::bigint) FROM erp_worker WHERE no ~ '^[0-9]+$'), 50000)
  ),
  true
);

-- ---------------------------------------------------------------------------
-- 2. erp_work_log_status 字典补充状态 5（待确认）
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                              creator, create_time, updater, update_time, deleted)
VALUES (3558, 2, '待确认', '5', 'erp_work_log_status', 0, 'warning', '', '每日签到保存并锁定，等待工单详情确认或退回',
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

UPDATE system_dict_data
SET sort = 3, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE dict_type = 'erp_work_log_status' AND value = '10' AND deleted = 0;

UPDATE system_dict_data
SET sort = 4, updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE dict_type = 'erp_work_log_status' AND value = '20' AND deleted = 0;

SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 3558), true);
