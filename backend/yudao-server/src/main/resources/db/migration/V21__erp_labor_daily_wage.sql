-- =============================================================================
-- V21: erp 劳务打磨（日工价 / 每日签到）
-- 依据：docs/local-business-labor-polish.md §2；V12 表结构、V16 菜单。
-- 说明：
--   * 工种新增默认日工价（NOT NULL DEFAULT 0）；工人新增可空个人日工价；
--   * 记工单/明细 team_id 放开非空，记工不再使用班组（列保留供历史数据）；
--   * 明细新增日工价/加班费两列，并按旧的小时单价快照回填历史数据；
--   * 新增「项目 + 日期 + team_id IS NULL」唯一索引，保证每日签到单唯一；
--   * 菜单 31013 改名「工种管理」、31014 改名「每日签到」；
--     删除工价按钮菜单 31132-31135 及其授权（工价版本页面退役）；
--   * 可重复执行：ADD COLUMN IF NOT EXISTS / DROP NOT NULL 天然幂等；
--     历史回填仅在 0 值时执行；DELETE 先删授权再删菜单。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. 日工价列
-- ---------------------------------------------------------------------------

ALTER TABLE erp_work_type ADD COLUMN IF NOT EXISTS default_daily_wage numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_worker ADD COLUMN IF NOT EXISTS default_daily_wage numeric(24,6) NULL;

-- ---------------------------------------------------------------------------
-- 2. 记工单 / 明细：班组弱化
-- ---------------------------------------------------------------------------

ALTER TABLE erp_work_log ALTER COLUMN team_id DROP NOT NULL;
ALTER TABLE erp_work_log_item ALTER COLUMN team_id DROP NOT NULL;
ALTER TABLE erp_work_log_item ADD COLUMN IF NOT EXISTS daily_wage numeric(24,6) NOT NULL DEFAULT 0;
ALTER TABLE erp_work_log_item ADD COLUMN IF NOT EXISTS overtime_pay numeric(24,6) NOT NULL DEFAULT 0;

-- 历史明细回填（只在 0 值时）：
--   daily_wage   = unit_price * 9（旧工价为元/小时，换算为 9 小时标准日工价）
--   overtime_pay = overtime_hours * unit_price * overtime_multiplier
UPDATE erp_work_log_item
SET daily_wage = unit_price * 9
WHERE daily_wage = 0
  AND unit_price <> 0;

UPDATE erp_work_log_item
SET overtime_pay = overtime_hours * unit_price * overtime_multiplier
WHERE overtime_pay = 0
  AND overtime_hours > 0
  AND unit_price <> 0;

-- ---------------------------------------------------------------------------
-- 3. 每日签到单唯一：项目 + 日期 + team_id IS NULL
-- ---------------------------------------------------------------------------

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_work_log_project_date_no_team
  ON erp_work_log (project_id, work_date)
  WHERE deleted = 0 AND team_id IS NULL;

-- ---------------------------------------------------------------------------
-- 4. 菜单：工种管理 / 每日签到；删除工价按钮及其授权
-- ---------------------------------------------------------------------------

UPDATE system_menu
SET name = '工种管理', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31013 AND name <> '工种管理';

UPDATE system_menu
SET name = '每日签到', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31014 AND name <> '每日签到';

-- 先删除授权，再删除菜单（避免外键/孤儿授权）
DELETE FROM system_role_menu WHERE menu_id IN (31132, 31133, 31134, 31135);
DELETE FROM system_menu WHERE id IN (31132, 31133, 31134, 31135);
