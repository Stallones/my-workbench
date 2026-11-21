-- =============================================================================
-- V31: 合同清单（原 BOQ 清单升级）
-- 说明：
--   * erp_boq_item 升级为「合同清单」，新增分类、表内分组、规格、材质与五个备用字段；
--   * 六个分类对应 Excel 样板：低压/中压/非金属/电气仪表/其他/设备；
--   * 设备类 ext1=单重(t)、ext2=楼层，其余分类 ext1-ext5 为备用字段；
--   * 字典 erp_boq_category（746 / 3349-3354）；
--   * 菜单 31002 及按钮 31300-31303 更名为「合同清单」，权限码不变；
--   * 全部幂等：ADD COLUMN IF NOT EXISTS / CREATE INDEX IF NOT EXISTS /
--     ON CONFLICT (id) DO NOTHING / UPDATE 带旧值条件。
-- =============================================================================

-- ---------------------------------------------------------------------------
-- 1. erp_boq_item 新增合同清单字段
-- ---------------------------------------------------------------------------

ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS category varchar(32) NOT NULL DEFAULT 'OTHER';
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS group_name varchar(128) NULL;
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS spec varchar(255) NULL;
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS material varchar(64) NULL;
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS ext1 varchar(255) NULL;
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS ext2 varchar(255) NULL;
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS ext3 varchar(255) NULL;
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS ext4 varchar(255) NULL;
ALTER TABLE erp_boq_item ADD COLUMN IF NOT EXISTS ext5 varchar(255) NULL;

COMMENT ON COLUMN erp_boq_item.category IS '合同清单分类：LOW_PRESSURE/MID_PRESSURE/NON_METAL/ELECTRIC_INSTRUMENT/OTHER/EQUIPMENT';
COMMENT ON COLUMN erp_boq_item.group_name IS '表内分组，如「一、中压碳钢电弧焊」';
COMMENT ON COLUMN erp_boq_item.spec IS '配件规格';
COMMENT ON COLUMN erp_boq_item.material IS '材质';
COMMENT ON COLUMN erp_boq_item.ext1 IS '备用字段1（设备类=单重(t)）';
COMMENT ON COLUMN erp_boq_item.ext2 IS '备用字段2（设备类=楼层）';
COMMENT ON COLUMN erp_boq_item.ext3 IS '备用字段3';
COMMENT ON COLUMN erp_boq_item.ext4 IS '备用字段4';
COMMENT ON COLUMN erp_boq_item.ext5 IS '备用字段5';

CREATE INDEX IF NOT EXISTS idx_erp_boq_item_contract_category_sort
  ON erp_boq_item (contract_id, category, sort);

-- ---------------------------------------------------------------------------
-- 2. 字典：合同清单分类
-- ---------------------------------------------------------------------------

INSERT INTO system_dict_type (id, name, type, status, remark, creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (746, '合同清单分类', 'erp_boq_category', 0, NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3349, 1, '低压', 'LOW_PRESSURE', 'erp_boq_category', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3350, 2, '中压', 'MID_PRESSURE', 'erp_boq_category', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3351, 3, '非金属', 'NON_METAL', 'erp_boq_category', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3352, 4, '电气仪表', 'ELECTRIC_INSTRUMENT', 'erp_boq_category', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3353, 5, '其他', 'OTHER', 'erp_boq_category', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark, creator, create_time, updater, update_time, deleted) VALUES (3354, 6, '设备', 'EQUIPMENT', 'erp_boq_category', 0, '', '', NULL, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0) ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 3. 菜单更名：BOQ 清单 -> 合同清单
-- ---------------------------------------------------------------------------

UPDATE system_menu
SET name = '合同清单', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31002 AND name <> '合同清单';

UPDATE system_menu
SET name = '合同清单查询', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31300 AND name <> '合同清单查询';

UPDATE system_menu
SET name = '合同清单新增', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31301 AND name <> '合同清单新增';

UPDATE system_menu
SET name = '合同清单修改', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31302 AND name <> '合同清单修改';

UPDATE system_menu
SET name = '合同清单删除', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE id = 31303 AND name <> '合同清单删除';

-- ---------------------------------------------------------------------------
-- 4. 推进字典序列
-- ---------------------------------------------------------------------------

SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 352), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 1634), true);
