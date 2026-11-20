-- =====================================================================
-- V28 库存对账（P1 必交付）
-- 1. 批次余量汇总视图
-- 2. 聚合投影 erp_stock.count 与批次余量差异视图
-- 3. 消耗行与 100 流水一致性视图
-- 4. 流水幂等键重复视图
-- 只读视图，不修改业务数据；差异由应用告警并支持按批次重建投影。
-- =====================================================================

CREATE OR REPLACE VIEW v_erp_stock_batch_balance AS
SELECT b.project_id,
       b.warehouse_id,
       b.owner_type,
       i.boq_item_id,
       SUM(i.remain_count) AS remain_count
FROM erp_stock_batch_item i
JOIN erp_stock_batch b ON b.id = i.batch_id
WHERE i.deleted = 0 AND b.deleted = 0 AND b.status = 20
GROUP BY b.project_id, b.warehouse_id, b.owner_type, i.boq_item_id;

CREATE OR REPLACE VIEW v_erp_stock_reconciliation AS
SELECT COALESCE(s.project_id, bb.project_id) AS project_id,
       COALESCE(s.warehouse_id, bb.warehouse_id) AS warehouse_id,
       COALESCE(s.owner_type, bb.owner_type) AS owner_type,
       COALESCE(s.boq_item_id, bb.boq_item_id) AS boq_item_id,
       COALESCE(s.count, 0) AS stock_count,
       COALESCE(bb.remain_count, 0) AS batch_remain_count,
       COALESCE(s.count, 0) - COALESCE(bb.remain_count, 0) AS diff_count
FROM erp_stock s
FULL OUTER JOIN v_erp_stock_batch_balance bb
  ON s.deleted = 0
 AND s.boq_item_id = bb.boq_item_id
 AND s.warehouse_id = bb.warehouse_id
 AND s.owner_type = bb.owner_type
WHERE COALESCE(s.count, 0) <> COALESCE(bb.remain_count, 0)
   OR (s.id IS NULL AND bb.boq_item_id IS NOT NULL)
   OR (s.id IS NOT NULL AND bb.boq_item_id IS NULL);

CREATE OR REPLACE VIEW v_erp_consumption_reconciliation AS
SELECT c.id AS consumption_id,
       c.source_type,
       c.source_id,
       c.source_item_id,
       c.project_id,
       c.boq_item_id,
       c.owner_type,
       c.warehouse_id,
       c.quantity,
       c.status,
       c.posting_version,
       CASE
         WHEN c.status = 20 AND r.id IS NULL THEN 'MISSING_RECORD'
         WHEN c.status <> 20 AND r.id IS NOT NULL THEN 'STATUS_MISMATCH'
       END AS issue
FROM erp_engineering_consumption c
LEFT JOIN erp_stock_record r
  ON r.deleted = 0
 AND r.biz_type = 100
 AND r.biz_id = c.source_id
 AND r.biz_item_id = c.id
 AND r.posting_version = c.posting_version
WHERE c.deleted = 0
  AND ((c.status = 20 AND r.id IS NULL) OR (c.status <> 20 AND r.id IS NOT NULL));

CREATE OR REPLACE VIEW v_erp_stock_record_duplicate AS
SELECT biz_type, biz_id, biz_item_id, batch_item_id, posting_version, COUNT(*) AS duplicate_count
FROM erp_stock_record
WHERE deleted = 0 AND batch_item_id > 0
GROUP BY biz_type, biz_id, biz_item_id, batch_item_id, posting_version
HAVING COUNT(*) > 1;
