# 未启用模块残留清理报告（B5–B10，2026-11-18）

> 来源：用户 2026-11-18 指示「先别关，找找还有些多啥余的东西删掉」，并批准执行 `B5+B6+B7 + B9 的 web-ele`。
> 决策：`D-013`（删除未启用模块的菜单/字典/前端文件）。阶段六本身尚未关闭。
> 备份与证据：`.local/module-cleanup-20261118/`；运行日志 `/tmp/phase6/`；截图 `/tmp/phase6/b5-*.png`、`/tmp/phase6/b7-*.png`。
> **阶段六已于 2026-11-18 关闭（D-014）；本报告是其收尾清理记录。**

## 1. 范围

| 批次 | 内容 | 结果 |
|---|---|---|
| B5 | web-antd 前端残留：IM 按钮、FMS 账套切换、禁用模块 views/api/路由、Vben 演示 dashboard | 删除 2,788 文件 + 修改 3 文件 |
| B6 | 数据库字典：未启用模块的 `system_dict_type` / `system_dict_data` | 类型 345 → 27，数据 1558 → 127 |
| B7 | 数据库菜单：20 个停用根整树 + 对应角色授权 | 菜单 2153 → 328，授权 1803 → 722 |
| B9 | web-ele 同类模块文件（不含 dashboard） | 删除 2,780 文件 + 修改 1 文件 |
| B10 | apps 精简（用户追加） | 删除 web-ele / web-naive / web-tdesign / web-antdv-next 四个模板 app 整目录（7,424 跟踪文件）；同步删根脚本、workspace/launch/CI 条目、changeset 并更新 lockfile |

保留范围：`system/infra/erp/workbench` 的菜单与字典、共享包、web-antd（本项目唯一前端 app）。

## 2. B5 web-antd 前端清理

- `layouts/basic.vue`：删除右上角 IM 聊天按钮（`handleOpenImHome`、`ElTooltip`/`IconifyIcon`）与 `FmsAccountSetSwitch` 静态 import（FMS 后端未启用，组件仅 `/fms*` 渲染）。
- 删除禁用模块目录：`views/{ai,bpm,crm,fms,hrm,im,iot,mall,member,mes,mp,oa,pay,pms,report,wms}`、`api/{同名 16 个}`、`router/routes/modules/` 14 个文件、`router/routes/external/pms.ts`、`store/mall/kefu.ts`，合计 **2,781 文件**。
- 删除 Vben 演示 dashboard：`views/dashboard` 7 文件；`dashboard.ts` 改为 `/dashboard/*` → `/workbench` 重定向，保留 `Profile` 段；`preferences.ts` 的 `defaultHomePath` 改为 `/workbench`。
- 删除合计 **2,788 文件**（2,781 模块 + 7 dashboard），修改 `basic.vue` / `dashboard.ts` / `preferences.ts`。

验证：
- `pnpm -F @vben/web-antd typecheck` 退出码 0。
- `pnpm build:antd` 11/11 成功，`dist.zip` 5,284,035 bytes（清理前 10,867,193 bytes）。
- Playwright：登录后落点 `/workbench`；`/dashboard/workspace` 自动重定向 `/workbench`；`/im/home`、`/pay/cashier` 均显示 404；页面无「IM 聊天」「租户」「账套」文本；IM 按钮数量 0；`http://www.w3.org/2000/svg` 文本节点 0。
- 控制台仅有百度统计占位符请求失败（`VITE_APP_BAIDU_CODE` 未配置，见 §7），无 JS 错误。

## 3. B6 字典清理（V9）

- 备份：`pre-b6.dump`（592,677 bytes，SHA256 `934756ca357aa4091bca4ff34e1418be454fffe6fa67d66bff5d83abe42969ea`）、`dict-before.sql`（data-only INSERT，355,048 bytes，SHA256 `c05dd2f9902be43fa80ec764584b427f38b80a0b474125996e3c56afc1ca619a`）。
- 新增 `backend/yudao-server/src/main/resources/db/migration/V9__delete_unused_module_dicts.sql`（81 行，SHA256 `ac7d65a5b1beb667b53267683080e072862e0c10767b8154b69c31c510562777`）。
- 保留白名单 29 个类型名（27 个有类型行 / 127 条数据；`system_data_scope`、`system_menu_type` 仅数据行一并保留）；其余 318 类型 / 1,431 数据删除。
- 预检断言 `keep_types=27`、`keep_data=127`，删除后断言 `deleted_data=1431`、`deleted_types=318`；读数漂移即失败。
- 干跑 `BEGIN; V9; ROLLBACK;` 通过，回滚后仍为 345/1558。
- 应用：Flyway `Migrating schema "public" to version "9 - delete unused module dicts"` → `Successfully applied 1 migration`。
- 后置读数：`system_dict_type=27`、`system_dict_data=127`；`infra_codegen_column.dict_type` 0 行，无外键/触发器依赖。

## 4. B7 菜单清理（V10）

- 备份：`pre-b7.dump`（556,296 bytes，SHA256 `cdc182e31a9aa4c52f3285363b751687a6e7e5982c60be4878e549bf2e3d906c`）、`menu-before.sql`（data-only INSERT，684,023 bytes，SHA256 `e4be1a3e03414242216250b12dd5fbdb8390ee9970764c06a436a1a5f9408247`）。
- 新增 `backend/yudao-server/src/main/resources/db/migration/V10__delete_disabled_module_menus.sql`（99 行，SHA256 `43304c32240ef57b5cf69a23635b8f3afa704c559ef0a3cb7482c2651e6f128d`）。
- 锚点：`status=1 AND parent_id=0 AND deleted=0` 的 20 个根，递归 `UNION` 收集子树（防环）；预检断言 20 根 / 1,825 菜单 / 1,081 授权，并断言启用根 `1/2/597/30000` 不在子树内；先删 `system_role_menu` 再删 `system_menu`。
- 干跑 `BEGIN; V10; ROLLBACK;` 通过，回滚后仍为 2153/1803。
- 应用：Flyway v10 成功；后置读数 `system_menu=328`（325 active + 3 条软删 E2E）、`system_role_menu=722`（715 active + 7 条软删）；根菜单只剩 `1 系统管理 / 2 基础设施 / 597 ERP 系统 / 30000 工作台`；`parent` 缺失的菜单 0 行。
- Redis：删除 `menu_role_ids:*` 27 个与 `permission_menu_ids:*` 27 个旧键（未使用 `FLUSHDB`）；重新登录后 `get-permission-info` 返回 4 个根菜单 / 84 节点 / 247 权限，`code=0`。
- 浏览器：侧边栏仅 4 个根；`/system/user` 与 `/erp/product/product` 正常渲染。

## 5. B9 web-ele 清理

- `layouts/basic.vue`：删除 IM 聊天按钮与 `FmsAccountSetSwitch` import/挂载（`ElTooltip`、`IconifyIcon` 一并移除；`TenantDropdown` 属阶段六未清理范围，保留）。
- 删除 `views`/`api` 16 个禁用模块目录、14 个 route 文件、`external/pms.ts`、`store/mall`，合计 **2,780 文件**（views 2,295 + api 469 = 2,764 模块文件，+14 路由 +1 external +1 store）；保留 `views/dashboard`。
- 验证：`pnpm -F @vben/web-ele typecheck` 退出码 0；`pnpm -F @vben/web-ele build` 成功，`dist.zip` 5,334,814 bytes。

## 6. B10 apps 精简

用户 2026-11-18 追加决定：`frontend/apps` **只保留 web-antd**，四个模板 app 全部删除。

- 删除 `apps/web-ele`（3,401 跟踪文件）、`apps/web-antdv-next`（3,401）、`apps/web-naive`（298）、`apps/web-tdesign`（324），并清理其 `dist` / `node_modules` 残留；合计 **7,424 个跟踪文件**。
- 根 `package.json` 删除 `dev:ele` / `dev:naive` / `dev:tdesign` / `dev:antdv-next` / `build:ele` / `build:naive` / `build:tdesign` / `build:antdv-next` 八个脚本；`vben-admin.code-workspace` 删 4 个目录项；`.vscode/launch.json` 删 ele/naive/antdv-next 启动项；`.github/workflows/deploy.yml` 删 `deploy-ele-ftp` / `deploy-naive-ftp` 两个上游演示 job 及 `needs` 引用；删除引用已删 app 的 `.changeset/fresh-tiptap-model.md`。
- `pnpm install` 更新 `pnpm-lock.yaml`，只剩 `apps/web-antd` 一个 importer。
- 验证：`pnpm -F @vben/web-antd typecheck` 0、`build:antd` 11/11；浏览器冒烟复跑通过。
- web-antdv-next 即使关闭 `VITE_APP_TENANT_ENABLE` 可以登录，它仍是未清理的上游模板（全套未启用模块、Vben 演示首页、无工作台/ERP 本地修复），与本项目维护的 web-antd 是两份重复代码，故一并删除。

## 7. 汇总读数

| 项 | 清理前 | 清理后 |
|---|---:|---:|
| web-antd 文件 | — | 删除 2,788 |
| web-ele / web-antdv-next | 3,401 / 3,401 跟踪 | 整目录删除（含 B9 的 2,780） |
| web-naive / web-tdesign | 298 / 324 跟踪 | 整目录删除 |
| 前端删除合计 | — | 10,213 个文件（含 1 个 changeset） |
| `system_menu` | 2,153 | 328 |
| `system_role_menu` | 1,803 | 722 |
| `system_dict_type` | 345 | 27 |
| `system_dict_data` | 1,558 | 127 |
| web-antd `dist.zip` | 10,867,193 B | 5,284,035 B |
| Flyway | V8 | V10 |

## 8. 残留与风险

- 48 条孤儿 `system_role_menu`（菜单已不存在）+ 7 条软删授权未处理；E2E 软删菜单/角色/用户保留。
- 前端 E2E 残留：3 条软删菜单（30002–30004）、角色 302、用户 244 仍在库中（本次未动）。
- `frontend/apps` 只剩 web-antd；其余四个模板 app 已从工作区删除，可从 git 历史或上游恢复，但恢复后需重新做租户/模块清理。
- 百度统计脚本 URL 含未替换的 `VITE_APP_BAIDU_CODE` 占位符，产生一条 `ERR_CONNECTION_CLOSED` 控制台错误；与本次清理无关，建议后续移除或配置。
- 删除为破坏性操作：重启用某模块需重新导入官方种子中的菜单/字典（P-08 官方 SQL 不改）；Flyway V9/V10 已应用后不会重跑。

## 9. 回滚

1. 恢复数据库：先停应用，使用容器恢复 B6 前快照（含 B7 前状态需用 `pre-b6.dump`；仅回滚菜单可用 `pre-b7.dump` 并重放字典）：
   ```bash
   docker exec -i postgresql pg_restore -U postgres --clean --if-exists -d my-workbench \
     < .local/module-cleanup-20261118/pre-b6.dump
   ```
2. 移除 V9/V10 迁移文件或用旧 jar（V8）启动，避免 Flyway 再次执行删除。
3. 前端：`git checkout` 回退本次删除（当前改动尚未提交，可用 `git restore`/`git checkout -- .`），或从阶段六 commit `f7fbcbb` 取回 web-antd 文件。
4. 重启后端，确认 Flyway 最新为 V8；前端重新 build。

## 10. 验证命令（可复现）

```bash
docker exec postgresql psql -U postgres -d my-workbench -tAc \
  "SELECT (SELECT count(*) FROM system_menu) AS menu, (SELECT count(*) FROM system_role_menu) AS role_menu, (SELECT count(*) FROM system_dict_type) AS dict_type, (SELECT count(*) FROM system_dict_data) AS dict_data;"
# 期望 328 | 722 | 27 | 127

cd frontend && pnpm -F @vben/web-antd typecheck && pnpm build:antd
```
