-- =============================================================================
-- V66: 施工日志材料汇总表可选列配置（material_optional_columns）与扩展字段（extra_fields）
-- =============================================================================

-- 1. 主表新增可选列配置（NULL 表示 V66 之前历史日志，按兼容默认 ["positionNo","qualityCertStatus"] 处理；
--    空串 '' 表示显式不勾选任何可选列；逗号分隔字符串表示已勾选的可选列编码）
ALTER TABLE erp_construction_log
    ADD COLUMN IF NOT EXISTS material_optional_columns varchar(500) NULL;

COMMENT ON COLUMN erp_construction_log.material_optional_columns
    IS '第 2 页材料汇总表启用的可选列编码（逗号分隔；NULL 兼容历史默认 positionNo,qualityCertStatus；空串表示无可选列）';

-- 2. 材料明细快照表新增扩展列 JSON 字段（如 ownerCode 甲方编码、spec 规格型号及后续扩展列）
ALTER TABLE erp_construction_log_material
    ADD COLUMN IF NOT EXISTS extra_fields text NOT NULL DEFAULT '{}';

COMMENT ON COLUMN erp_construction_log_material.extra_fields
    IS '材料汇总表可扩展可选列 JSON 值（如 {"ownerCode":"...","spec":"..."}）';
