-- =============================================================================
-- V78: 收口 ai_operator 超红线与历史残留权限
--
-- 幂等软删除角色 code = 'ai_operator' 在 system_role_menu 中持有的 6 条权限：
--   - erp:meal-record:confirm
--   - erp:meal-record:unconfirm
--   - erp:meal-record:delete
--   - erp:construction-log:delete
--   - erp:purchase-order:update-status
--   - erp:purchase-in:update-status
--
-- 不改动其他任何角色权限。
-- =============================================================================

UPDATE system_role_menu rm
SET deleted     = 1,
    updater     = 'flyway',
    update_time = CURRENT_TIMESTAMP
FROM system_role r,
     system_menu m
WHERE rm.role_id = r.id
  AND rm.menu_id = m.id
  AND r.code = 'ai_operator'
  AND r.deleted = 0
  AND m.deleted = 0
  AND rm.deleted = 0
  AND m.permission IN (
      'erp:meal-record:confirm',
      'erp:meal-record:unconfirm',
      'erp:meal-record:delete',
      'erp:construction-log:delete',
      'erp:purchase-order:update-status',
      'erp:purchase-in:update-status'
  );
