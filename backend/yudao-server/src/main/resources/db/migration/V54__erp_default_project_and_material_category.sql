-- V54: 默认项目（default_status）+ 物料清单独立分类字典 erp_material_category（与历史数据迁移）

-- ---------------------------------------------------------------------------
-- 1. erp_project 新增是否默认项目字段
-- ---------------------------------------------------------------------------
ALTER TABLE erp_project
    ADD COLUMN IF NOT EXISTS default_status boolean NOT NULL DEFAULT false;

COMMENT ON COLUMN erp_project.default_status IS '是否默认项目';

CREATE INDEX IF NOT EXISTS idx_erp_project_default_status
    ON erp_project (default_status)
    WHERE deleted = 0;

-- ---------------------------------------------------------------------------
-- 2. 新增独立字典 erp_material_category（物料清单分类，可在字典管理自由增改）
-- ---------------------------------------------------------------------------
INSERT INTO system_dict_type (id, name, type, status, remark,
                              creator, create_time, updater, update_time, deleted, deleted_time)
VALUES (810, '物料清单分类', 'erp_material_category', 0,
        '自购辅材/物料清单独立分类，可在字典管理自由增改',
        'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, css_class, remark,
                              creator, create_time, updater, update_time, deleted)
VALUES
  (3550, 1, '管材管件', 'PIPE_FITTING', 'erp_material_category', 0, 'blue', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3551, 2, '阀门法兰', 'VALVE_FLANGE', 'erp_material_category', 0, 'cyan', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3552, 3, '焊材耗材', 'WELDING_CONSUMABLE', 'erp_material_category', 0, 'orange', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3553, 4, '紧固件垫片', 'FASTENER_GASKET', 'erp_material_category', 0, 'purple', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3554, 5, '防腐保温', 'ANTICORROSION_INSULATION', 'erp_material_category', 0, 'geekblue', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3555, 6, '电气仪表', 'ELECTRIC_INSTRUMENT', 'erp_material_category', 0, 'green', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3556, 7, '五金劳保', 'HARDWARE_PPE', 'erp_material_category', 0, 'gold', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (3557, 8, '其他', 'OTHER', 'erp_material_category', 0, 'default', '', NULL,
   'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO NOTHING;

SELECT setval('system_dict_type_seq', COALESCE((SELECT MAX(id) FROM system_dict_type), 810), true);
SELECT setval('system_dict_data_seq', COALESCE((SELECT MAX(id) FROM system_dict_data), 3557), true);

-- ---------------------------------------------------------------------------
-- 3. 历史物料清单与采购订单明细分类迁移（从 erp_boq_category 迁到 erp_material_category）
-- ---------------------------------------------------------------------------
UPDATE erp_purchase_catalog
SET category = 'PIPE_FITTING', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE category IN ('LOW_PRESSURE', 'MID_PRESSURE', 'NON_METAL');

UPDATE erp_purchase_catalog
SET category = 'OTHER', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE category = 'EQUIPMENT';

UPDATE erp_purchase_order_items
SET category = 'PIPE_FITTING', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE category IN ('LOW_PRESSURE', 'MID_PRESSURE', 'NON_METAL');

UPDATE erp_purchase_order_items
SET category = 'OTHER', updater = 'flyway', update_time = CURRENT_TIMESTAMP
WHERE category = 'EQUIPMENT';
