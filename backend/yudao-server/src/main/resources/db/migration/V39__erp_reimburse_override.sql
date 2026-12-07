-- =====================================================================
-- V39：报销油修防双计覆盖标记落库
--
-- 背景：草稿保存时允许勾选「仍要报销」覆盖机械租金含油/含修冲突，但此前只校验请求参数，
--       审批时无法复核该授权。现将 allow_included_override 持久化，审批时以此为准。
-- 幂等：ADD COLUMN IF NOT EXISTS / COMMENT。
-- =====================================================================

ALTER TABLE erp_fin_reimburse_item
  ADD COLUMN IF NOT EXISTS allow_included_override bool NOT NULL DEFAULT false;

COMMENT ON COLUMN erp_fin_reimburse_item.allow_included_override
  IS '是否允许覆盖机械租金含油/含修冲突：true 需在 remark 保留覆盖原因，审批时复核';
