-- V80: 修复施工日志材料快照的来源引用列与未审批甲供入库误绑问题
-- 1. 新增 source_purchase_in_id / source_purchase_in_item_id，分离 PURCHASE_IN 与 OWNER_SUPPLIED_IN 存储列，
--    防止 PURCHASE_IN 写入 source_stock_in_id/source_stock_in_item_id 污染 V74 外键 fk_clog_mat_sin_live / fk_clog_mat_sini_live。
-- 2. 迁移历史 PURCHASE_IN 行并清空其 source_stock_in_* 引用。
-- 3. 解除历史误绑的未审批/已删除甲供入库单引用（保留施工日志材料文本快照），仅保留已审批（status = 20）甲供入库引用。

ALTER TABLE erp_construction_log_material
    ADD COLUMN IF NOT EXISTS source_purchase_in_id bigint,
    ADD COLUMN IF NOT EXISTS source_purchase_in_item_id bigint;

COMMENT ON COLUMN erp_construction_log_material.source_purchase_in_id IS '来源采购入库单 ID（仅 PURCHASE_IN 使用）';
COMMENT ON COLUMN erp_construction_log_material.source_purchase_in_item_id IS '来源采购入库明细 ID（仅 PURCHASE_IN 使用）';

UPDATE erp_construction_log_material
SET source_purchase_in_id      = COALESCE(source_purchase_in_id, source_stock_in_id),
    source_purchase_in_item_id = COALESCE(source_purchase_in_item_id, source_stock_in_item_id),
    source_stock_in_id         = NULL,
    source_stock_in_item_id    = NULL
WHERE source_bill_type = 'PURCHASE_IN'
  AND (source_stock_in_id IS NOT NULL OR source_stock_in_item_id IS NOT NULL);

UPDATE erp_construction_log_material m
SET source_stock_in_id      = NULL,
    source_stock_in_item_id = NULL
WHERE m.deleted = 0
  AND m.source_bill_type = 'OWNER_SUPPLIED_IN'
  AND (m.source_stock_in_id IS NOT NULL OR m.source_stock_in_item_id IS NOT NULL)
  AND (
      (m.source_stock_in_id IS NOT NULL AND NOT EXISTS (
          SELECT 1
          FROM erp_stock_in h
          WHERE h.id = m.source_stock_in_id
            AND h.deleted = 0
            AND h.scene = 'OWNER_SUPPLIED'
            AND h.status = 20
      ))
      OR (m.source_stock_in_item_id IS NOT NULL AND NOT EXISTS (
          SELECT 1
          FROM erp_stock_in_item i
          INNER JOIN erp_stock_in h ON h.id = i.in_id
          WHERE i.id = m.source_stock_in_item_id
            AND i.deleted = 0
            AND h.deleted = 0
            AND h.scene = 'OWNER_SUPPLIED'
            AND h.status = 20
      ))
  );

CREATE INDEX IF NOT EXISTS idx_clog_mat_owner_sin_live
    ON erp_construction_log_material (source_stock_in_id)
    WHERE deleted = 0 AND source_bill_type = 'OWNER_SUPPLIED_IN';
