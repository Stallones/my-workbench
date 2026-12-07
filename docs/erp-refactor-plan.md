# ERP 单域重构计划（D-024）

> 2026-11-19；状态：已完成（验收结果见 `docs/erp-refactor-report.md`）
> 来源：用户「全改 erp_，合并模块，先重构。全是测试数据，不用管哪个库是准的」

## 1. 目标

- 取消 `yudao-module-workbench` Maven 模块，代码全部并入 `yudao-module-erp`。
- 原 `workbench_*` 表、序列、索引、约束统一改为 `erp_*`，与 ERP 核心表同一 schema。
- Java 包统一为 `cn.iocoder.yudao.module.erp.construction`。不再保留 `workbench` 包名；放子包是为了避开核心 ERP 已有的 `ErrorCodeConstants`、`DictTypeConstants` 同名类。
- 接口路径 `/workbench/*` → `/erp/*`；权限字符串 `workbench:*` → `erp:*`。
- 前端 `views/workbench` → `views/erp/construction`；`api/workbench` → `api/erp/construction`。
- 菜单全部挂 ERP 根 `597`；删除独立工作台根菜单 `30000`，默认首页改 `/erp/home`。
- 字典类型 `workbench_*` → `erp_*`。
- B-pure、双域 Adapter、上游 ERP 同步全部作废；库存下一步按单域直接扩展 ERP。

## 2. 命名映射

| 旧 | 新 |
|---|---|
| `yudao-module-workbench` | 删除，并入 `yudao-module-erp` |
| `cn.iocoder.yudao.module.workbench` | `cn.iocoder.yudao.module.erp.construction` |
| `WorkbenchXxx` | `ErpXxx` |
| `workbench_*` 表/序列/索引/约束 | `erp_*` |
| `/workbench/*` | `/erp/*` |
| `workbench:*` 权限 | `erp:*` |
| `views/workbench` | `views/erp/construction` |
| `api/workbench` | `api/erp/construction` |
| `Workbench` Vue 组件名 | `ErpConstruction` 前缀（全局唯一，避开 `ErpFinancePayment` 等核心页） |
| 字典 `workbench_*` | `erp_*` |
| 菜单根 `30000`（工作台） | 删除；ERP 根 `597` + 首页 `736` |
| 菜单 `31020` path `finance` | `project-finance`（避开核心 ERP 的 `/erp/finance`） |

### 2.1 定向重命名

- `WorkbenchNoRedisDAO` 合并进核心 `ErpNoRedisDAO`：前缀常量整体迁入，Redis key 从 `workbench:seq_no:` 改为 `erp:no:`，不保留第二个编号器。
- `WorkbenchErpAdapter` → `ErpMasterDataAdapter`，包 `framework/erp` → `framework/masterdata`；同域后仍作为主数据查询辅助，不再是对外边界。
- `WorkbenchProjectErpDoc*` → `ErpProjectDoc*`；表 `erp_project_doc`；接口 `/erp/project-doc`；权限 `erp:project-doc:*`；前端 `project-doc-*`。

## 3. 执行批次

1. **备份与文档基线**：备份模块/迁移/前端/文档；写本计划与 D-024。
2. **迁移层**：V11–V23 原地改写为 `erp_` 并重命名；V4 退役为空迁移；V6 保留销售订单修复、删除工作台菜单段；V10 启用根去掉 30000；V5 注释同步。
3. **后端**：定向重命名 → 包名替换 → `Workbench`→`Erp` → `workbench`→`erp`；移动 main/test 到 ERP 模块；合并 pom；编译。
4. **前端**：目录迁移；组件名/API 命名空间/URL/字典类型替换；默认首页与 dashboard 重定向改 `/erp/home`。
5. **构建与测试**：Maven 编译 + 24 个工作台单测；前端 typecheck/lint/build。
6. **库重置与启动验收**：重建 `my-workbench`，Flyway V1–V23；确认 71 张 `erp_` 表（33 核心 + 38 施工）、0 张 `workbench_` 表；菜单/权限/页面冒烟。
7. **文档收尾**：更新蓝图、runbook、重构报告；更新项目记忆。

## 4. 验收判据

- `rg -n 'workbench'` 在 `backend/yudao-module-erp`、`backend/yudao-server/src/main/resources/db/migration`、`frontend/apps/web-antd/src` 中无命中（备份目录与历史报告除外）。
- `rg -n 'workbench_'` 在数据库中 0 张表/序列。
- Maven：`yudao-module-erp` 编译通过，工作台 24 个单测全部通过。
- 前端：`typecheck`、`lint`、`build` 通过。
- 全新库：Flyway V1–V23 全部成功；`erp_` 表 71 张（33 核心 + 38 施工）、序列 71 个；菜单无 30000，施工菜单全部挂 597 子树；无重复 id/path；`/erp/home` 可登录进入。
- 页面冒烟：项目台账、劳务工人/签到、项目财务报销/付款、甲方计量/应收/收款、报表至少各打开一次，接口 200。

## 5. 回滚

- 代码/迁移/前端原始文件在 `.local/erp-refactor-backup-20261119/`。
- 数据库全部为测试数据，回滚方式为：删除 `my-workbench`，按 `docs/runbook-local.md` 重新导入官方 PG 脚本并启动 Flyway。
- `my-workbench-demo` 不参与本次重构，保留原状；如启动会因迁移校验失败，直接删除重建即可。

## 6. 风险

- Flyway 校验和：V4/V6/V10/V11–V23 内容变化，旧库不能增量升级，必须重建；这是本次“测试数据可重置”的前提。
- 菜单组件名必须与前端 `defineOptions({ name })` 完全一致，否则 keep-alive/路由会失效。
- `ErpNoRedisDAO` 合并后 Redis key 命名空间变化，旧测试数据中的编号序列不连续；可接受。
- 工作台首页 `views/workbench/index.vue` 删除，默认首页改用 ERP 首页；如用户需要原工作台首页，后续单独加回。
