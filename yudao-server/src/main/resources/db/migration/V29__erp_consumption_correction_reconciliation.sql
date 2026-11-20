-- =====================================================================
-- V29 消耗更正后的对账口径
-- 1. 已过账消耗行允许以 104 更正流水作为当前版本凭证（100 或 104）
-- 2. 已作废/已反冲消耗行需要存在对应的 101 反冲流水，不再把 40 状态误报为差异
-- 只重建 v_erp_consumption_reconciliation 视图，不改业务数据。
-- =====================================================================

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
         WHEN c.status <> 20 AND EXISTS (
           SELECT 1
           FROM erp_stock_record r0
           WHERE r0.deleted = 0
             AND r0.biz_type IN (100, 104)
             AND r0.biz_id = c.source_id
             AND r0.biz_item_id = c.id
             AND r0.batch_item_id > 0
             AND NOT EXISTS (
               SELECT 1
               FROM erp_stock_record rr
               WHERE rr.deleted = 0
                 AND rr.biz_type = 101
                 AND rr.biz_id = c.source_id
                 AND rr.biz_item_id = c.id
                 AND rr.posting_version = r0.posting_version
                 AND rr.batch_item_id > 0)
         ) THEN 'STATUS_MISMATCH'
       END AS issue
FROM erp_engineering_consumption c
LEFT JOIN erp_stock_record r
  ON r.deleted = 0
 AND r.biz_type IN (100, 104)
 AND r.biz_id = c.source_id
 AND r.biz_item_id = c.id
 AND r.posting_version = c.posting_version
 AND r.batch_item_id > 0
WHERE c.deleted = 0
  AND ((c.status = 20 AND r.id IS NULL)
    OR (c.status <> 20 AND EXISTS (
      SELECT 1
      FROM erp_stock_record r0
      WHERE r0.deleted = 0
        AND r0.biz_type IN (100, 104)
        AND r0.biz_id = c.source_id
        AND r0.biz_item_id = c.id
        AND r0.batch_item_id > 0
        AND NOT EXISTS (
          SELECT 1
          FROM erp_stock_record rr
          WHERE rr.deleted = 0
            AND rr.biz_type = 101
            AND rr.biz_id = c.source_id
            AND rr.biz_item_id = c.id
            AND rr.posting_version = r0.posting_version
            AND rr.batch_item_id > 0)
    )));
