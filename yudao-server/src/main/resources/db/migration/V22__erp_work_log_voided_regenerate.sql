-- =============================================================================
-- V22: erp 记工单作废后可重新生成
-- 背景：V21 的 uk_erp_work_log_project_date_no_team 未排除已作废单，
--       导致某项目某日唯一一张记工单作废后无法重新签到/生成新单。
-- 调整：唯一约束只约束有效单（草稿/已确认），已作废单不再占用项目日期。
-- 说明：新旧索引条件为包含关系（新条件更窄），存量数据可直接重建；
--       可重复执行：DROP INDEX IF EXISTS / CREATE UNIQUE INDEX IF NOT EXISTS。
-- =============================================================================

DROP INDEX IF EXISTS uk_erp_work_log_project_date_no_team;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_work_log_project_date_active
  ON erp_work_log (project_id, work_date)
  WHERE deleted = 0 AND team_id IS NULL AND status <> 20;
