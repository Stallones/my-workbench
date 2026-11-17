-- =============================================================================
-- V5: 推进 system 表序列，避免显式种子 ID 与后台新增 ID 冲突
-- =============================================================================
-- 背景：
--   * 官方 PG 基线把 system_menu / system_role / system_role_menu 的 ID 直接写死，
--     序列起点分别为 12940 / 163 / 9100。
--   * V2 显式写入 system_role.id=300、system_role_menu.id=13000+（role 1）与
--     13200+（role 300）；V4 再写入 system_menu.id=30000/30001、
--     system_role_menu.id=13400/13401/13500/13501。
--   * 这些显式 ID 没有推进序列。后台新建角色/菜单/授权时 nextval 仍从旧起点开始，
--     一旦追上显式 ID 就会主键冲突（role 追到 300 只差 138 个角色；
--     role_menu 追到 13000 只差约 3900 条授权）。
-- 处理：
--   * 把三个序列 setval 到表内当前最大 ID（空表时回退到官方起点前一值），
--     nextval 从 max+1 开始，后续后台新增不会与任何已有行冲突。
--   * 可重复执行：每次按当前 max(id) 设置；只改序列，不改业务数据。
-- =============================================================================

SELECT setval('system_menu_seq', COALESCE((SELECT MAX(id) FROM system_menu), 12939), true);
SELECT setval('system_role_seq', COALESCE((SELECT MAX(id) FROM system_role), 162), true);
SELECT setval('system_role_menu_seq', COALESCE((SELECT MAX(id) FROM system_role_menu), 9099), true);
