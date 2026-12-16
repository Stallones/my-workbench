-- V70: 合并每日考勤餐费入口，新增只读考勤就餐汇总，并保留原单据台账

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon,
                         component, component_name, status, visible, keep_alive, always_show,
                         creator, create_time, updater, update_time, deleted)
VALUES
  (31747, '每日考勤餐费', 'erp:daily-labor:query', 2, 3, 31010, 'daily-record', 'ep:calendar',
   'erp/construction/labor/daily-record/index', 'ErpConstructionLaborDailyRecord',
   0, true, true, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31748, '考勤就餐汇总', 'erp:attendance-meal-matrix:query', 2, 4, 31010, 'attendance-meal-matrix', 'ep:grid',
   'erp/construction/labor/attendance-meal-matrix/index', 'ErpConstructionLaborAttendanceMealMatrix',
   0, true, true, false, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0),
  (31749, '考勤就餐汇总查询', 'erp:attendance-meal-matrix:query', 3, 1, 31748, '', '',
   NULL, NULL, 0, true, true, true, 'flyway', CURRENT_TIMESTAMP, 'flyway', CURRENT_TIMESTAMP, 0)
ON CONFLICT (id) DO UPDATE
SET name           = EXCLUDED.name,
    permission     = EXCLUDED.permission,
    type           = EXCLUDED.type,
    sort           = EXCLUDED.sort,
    parent_id      = EXCLUDED.parent_id,
    path           = EXCLUDED.path,
    icon           = EXCLUDED.icon,
    component      = EXCLUDED.component,
    component_name = EXCLUDED.component_name,
    status         = 0,
    visible        = EXCLUDED.visible,
    keep_alive     = EXCLUDED.keep_alive,
    always_show    = EXCLUDED.always_show,
    deleted        = 0,
    updater        = 'flyway',
    update_time    = CURRENT_TIMESTAMP;

UPDATE system_menu
SET name       = '餐费台账',
    visible    = true,
    updater    = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31740
  AND deleted = 0;

UPDATE system_menu
SET visible    = false,
    keep_alive = false,
    updater    = 'flyway',
    update_time = CURRENT_TIMESTAMP
WHERE id = 31014
  AND deleted = 0;

WITH target_roles AS (
    SELECT DISTINCT role_id
    FROM system_role_menu
    WHERE deleted = 0
      AND menu_id IN (31014, 31740)
    UNION
    SELECT 1::bigint
    UNION
    SELECT 300::bigint
),
target_grants AS (
    SELECT r.role_id, m.id AS menu_id
    FROM target_roles r
    CROSS JOIN system_menu m
    WHERE m.id IN (31747, 31748, 31749)
      AND m.deleted = 0
      AND EXISTS (SELECT 1 FROM system_role sr WHERE sr.id = r.role_id AND sr.deleted = 0)
      AND NOT EXISTS (
        SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id = r.role_id AND rm.menu_id = m.id AND rm.deleted = 0
      )
),
ordered_grants AS (
    SELECT role_id, menu_id, ROW_NUMBER() OVER (ORDER BY role_id, menu_id) AS seq
    FROM target_grants
),
id_base AS (
    SELECT COALESCE(MAX(id), 0) AS base_id FROM system_role_menu
)
INSERT INTO system_role_menu (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT id_base.base_id + ordered_grants.seq,
       ordered_grants.role_id,
       ordered_grants.menu_id,
       'flyway',
       CURRENT_TIMESTAMP,
       'flyway',
       CURRENT_TIMESTAMP,
       0,
       1
FROM ordered_grants
CROSS JOIN id_base;

SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 31749), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 1), true);
