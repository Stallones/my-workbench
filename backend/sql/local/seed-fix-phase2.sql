-- my-workbench：阶段二本地种子修正（对应 D-007 / P-05）
-- 背景：官方 PG 脚本里 system_users 有两条 username='test'（id=104、111）；
--       关闭多租户后 selectByUsername 使用 selectOne，命中两行会直接抛异常，登录不可用。
-- 做法：删除官方演示用户（id >= 100），只保留 id=1 admin；不修改官方 SQL 文件。
-- 幂等：可重复执行；若重新导入官方脚本，再跑一次本文件即可。
DELETE FROM system_user_role WHERE user_id >= 100;
DELETE FROM system_users WHERE id >= 100;
