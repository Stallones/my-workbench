# `my-workbench` 前端 UI 与交互体验升级设计方案（终版）

> 适用基线：提交 `1ade65f0`（Flyway `V77`、Vben5 + Ant Design Vue `^4.2.6` + VxeTable `4.23.14`）
> 已确认产品决策：`1-无感全局状态（2026-12-23 修订，移除顶栏切换器与财务提示条）`、`2-A`、`3-C`、`4-①+①`、`5-A`
> 目标读者：前端/全栈开发与 Coding Agent（可按 4 个独立 PR 顺序落地到 `dev`）

---

## 0. 背景、硬约束与明确不做（Non-Goals）

### 0.1 已核实的一手现状

- **VxeGrid 与项目筛选**：`frontend/apps/web-antd/src/views/erp/` 下共 **68 个** `useVbenVxeGrid`，其中 **28 个**带 `projectId` 筛选（18 个现场/运营页 + 9 个财务/报表全局页 + 1 个 `ai/mcp-log`），40 个不带（如子表、主数据与使用 `scopeType`/`scopeId` 的 `payroll-page.vue`）。
- **金额与数值排版**：全站 ERP 金额均按「元」存储与展示（`formatFenToYuanAmount` / `fenToYuan` 使用数为 **0**）；但 `tabular-nums` 为 **0 处**，关键 20 张财务/采购/库存表中 `headerAlign: 'right'` 为 **0 处**，老表（`purchase/in`、`purchase/return`、`purchase/order`、`stock/batch`、`stock/consumption`、`stock/owner-supplied-in`、`stock/owner-return` 等）存在明显右对齐缺失。
- **表单容器**：4 个 `form-page.vue`（`purchase/order`、`construction-log`、`owner-supplied-in`、`owner-return`）已全部使用 `<Page auto-content-height>`，其中 3 个已有固定底栏、`construction-log` 为左编右览实时 PDF 编辑器且操作栏固定在顶部；仓库已有 **19 个 `useVbenDrawer`**（含 2 个编辑表单）。
- **路由参数与映射**：**0 个**业务列表页消费 `route.query` 中的 `projectId`/`status`/`id`/`no`/`creator`；[mcp-log/data.ts](file:///home/marcus/project/my-workbench/frontend/apps/web-antd/src/views/erp/ai/mcp-log/data.ts#L46-L72) 已维护覆盖 **16 种 `bizType`** 的 `BIZ_ROUTE_MAP`。
- **AI 快捷指令**：`ai-assistant-panel.vue` 中的 `WRITE_IMAGE_PRESETS` 全部受 `v-if="isDev"` 保护，生产环境尚无快捷指令区。
- **后端约束**：`BaseDO.creator` 写入的是 `userId.toString()`（数字主键字符串），非用户名 `'ai-gateway'`；付款查询权限码为 `erp:payment:query`；`erp_payroll` 仅含 `scope_type`/`scope_id` 无 `project_id`；`erp_machine_settlement` 与 `erp_fin_payment` 存在跨项目单据（头表 `project_id` 可为空）。

### 0.2 必须遵守的硬约束

1. **禁止修改框架底层**：前端改动收敛在 `frontend/apps/web-antd/src/`，**不修改 `frontend/packages/`**。
2. **暗黑模式与语义色**：禁止业务组件写死 HEX 色值，统一使用语义 Token（`text-destructive`、`text-muted-foreground`、`text-foreground`、`bg-card`、`border-border`、`text-primary`、`bg-primary/5`）。
3. **仓库不变量（`AGENTS.md`）**：
   - `FIN-1`：首页待办仅查状态与计数，不重推任何成本或金额口径；财务余额/应付汇总只留在 `/erp/finance/overview`。
   - `DB-1`：涉及 PostgreSQL 特有查询语义与多表 `EXISTS` 过滤需跑实库测试验证。
   - `MCP-1`：AI `pageContext` 仅作只读参考，不替代 RBAC 权限、确认/幂等与数据库实查；严禁污染 System Prompt。
   - `API-1`：后端 VO 扩展与前端 TypeScript 类型、页面消费在同一 PR 内对齐。
   - `UI-1`：保持 `prod-origin-invariant.test.ts` 通过，禁止硬编码域名或 Origin。
4. **`keep-alive` 性能边界**：切全局项目时后台缓存标签页禁止并发发请求，统一通过 `onActivated` 对比本地记录的 `lastProjectId` 懒刷新。

### 0.3 明确不做（Non-Goals）

- 不重构 4 个已有 `<Page auto-content-height>` 的 `form-page.vue`（不强改 `<Page #footer>`）。
- 不新增 VxeTable `CellAmount` / `CellQuantity` 自定义 `cellRender` 渲染器（实测不如 `formatter + className`，见 §0.4）。
- 不新建与 `mcp-log/data.ts` 平行的 `doc-route-resolver.ts` 路由映射表。
- 不在 `/erp/home` 重复展示账户余额或应付汇总金额卡片（由 `/erp/finance/overview` 单源承接）。
- 不在本轮改造 40 个不含 `projectId` 的子表/主数据表，也不改动 `ai-gateway` 权限模型。

### 0.4 原型实验定案摘要（隔离栈 `verify-web-antd` + PostgreSQL `V77`）

| 实验项 | 关键实测结果 | 最终技术选型 |
| :--- | :--- | :--- |
| 顶栏插槽位置（`1280×800` / `1440×900`） | `header` 宽 `1056px`，右侧工具占 `515px`，左侧折叠/刷新约 `50px`，留给「面包屑 + 切换器」`491px`；放 `220px` 时两插槽面包屑均被压至 `256px` 折行到 `h: 50px`；`#header-left-1` 与右侧间距 `0px`，`#header-left-101` 间距 `8px` 且面包屑紧贴侧栏 | **`#header-left-101`** + 响应式宽度 **`w-[180px] xl:w-[220px]`**（1280px 下留足 `295px` 给面包屑单行显示） |
| VxeTable 金额列方案（`vxe-table@4.23.14`，亮/暗双模式） | 常规宽度下两者表头/文字右缘偏差均为 `-1px`、`tabular-nums` 与亮/暗色均生效；但在 `28px` 极窄列下，`CellAmount`（`block w-full`）移除了原生 `.vxe-cell--label`，内层 `span` 宽 `38px` 越界 `-16px` 硬裁切且 `cellScrollW === cellClientW` | **`formatter` + `align: 'right'` + `headerAlign: 'right'` + `className` helper**（保留 `.vxe-cell--label` 与原生复制/导出/表尾汇总）；`<AmountText>` 仅用于非表格 KPI/汇总区 |
| `useVbenDrawer` 与 `AiAssistantDock` 共存 | `1280×800` + Dock（`420px`）+ 侧栏（`224px`）时 `#__vben_main_content` 仅剩 **`636px`**；`appendToMain: true` 下 `640px/760px/880px` 分别溢出 `4/124/244px`；默认 `appendToMain: false` 挂载 `BODY`（`position: fixed; z-index: 2000`）干净覆盖 Dock | **迁移抽屉统一使用 `appendToMain: false`**，宽 `w-[780px] max-w-[92vw]`（多子表表单 `w-[960px] max-w-[94vw]`） |
| PostgreSQL `V77` 待办 SQL（事务回滚实测，`ai-gateway` 实为 `id = 2`） | `creator = 'ai-gateway'` 实测命中 **`0`**，改为 `creator = '2'` 命中 **`2`**；`erp_machine_settlement` 仅查头表漏跨项目（`1` vs `2`）；`erp_fin_payment` 仅查 `status=0` 头表漏 `APPROVED(10)` 待过账与分摊（`1` vs `3`）；组合 `EXPLAIN` 总估计代价 `71.70..120.76` | 必须使用真实 **`gatewayUserId`** 字符串 + **`status IN (0,10)`** + **`EXISTS`** 跨项目明细/分摊子查询 |

### 0.5 已确认的产品决策

- **PR 1 修订（无感全局项目状态，替代原顶栏切换器 + 财务提示条）**：不新增顶栏项目下拉框（`ErpProjectSwitcher`）和 9 个财务全局页顶部提示条（`ErpProjectScopeBanner`），直接复用各业务页既有项目筛选框：
  1. 项目台账存在 `defaultStatus = true` 的默认项目时，全局统一以该默认项目为准（单页内临时切换不覆写全局默认）；
  2. 项目台账无默认项目时，任意菜单选择项目 A 后切到其他菜单自动默认带出 A，改选 B 后跟随 B，清空筛选后跟随保持「全部项目」（`'ALL'`）。
- **2-A（首页与财务概览分工）**：`/erp/home` 只负责「全站行动收件箱 + 项目/出勤快报」；账户余额与应付汇总只留在 `/erp/finance/overview`。
- **3-C（单项目下工资单计数口径）**：选中单项目时，`PAYROLL_DRAFT` 严格统计 `scope_type = 'PROJECT' AND scope_id = :projectId`，后端同步返回 `extraGlobalCount`（覆盖 `ALL`/`TEAM`），前端加注「另有 X 张全局/班组工资单待确认」。
- **4-①+①（AI 上下文与带图快捷指令）**：`pageContext` **默认开启**（附一键关闭勾选框）；需传图的快捷指令点击后**填入输入框并提示粘贴/上传图片**（不自动发送纯文本，也不强行弹出文件选择框）；只读查询指令点击直接发送。
- **5-A（表格金额前缀）**：表格金额列统一使用**纯千分位数字**（不带 `¥` 前缀），单位 `（元）` 留在列头，保证宽表高密度并可直接复制贴入 Excel 参与计算；KPI/汇总等非表格区域可使用 `<AmountText>`（支持可选 `¥` 前缀）。

---

## 1. PR 1（迭代一）：顶栏全局项目工作区上下文切换器

### 1.1 涉及文件清单

| 操作 | 文件路径 | 职责 |
| :--- | :--- | :--- |
| 新增 | `frontend/apps/web-antd/src/store/erp-project.ts` | 全局项目工作区 Pinia Store（含显式 `$reset()`） |
| 新增 | `frontend/apps/web-antd/src/components/erp-project-switcher/index.vue` | 顶栏项目切换胶囊（`#header-left-101`，响应式宽 `w-[180px] xl:w-[220px]`） |
| 新增 | `frontend/apps/web-antd/src/components/erp-project-scope-banner/index.vue` | 财务全局页单项目锁定提示条（决策 `1-C`） |
| 新增 | `frontend/apps/web-antd/src/views/erp/construction/shared/use-project-sync.ts` | `keep-alive` 感知的项目变化懒刷新 Hook |
| 修改 | `frontend/apps/web-antd/src/store/auth.ts` | 登出/切换账号时调用 `invalidateDefaultProjectCache()`（依赖 `resetAllStores()` 触发 Store `$reset()`） |
| 修改 | `frontend/apps/web-antd/src/layouts/basic.vue` | 通过 `<template #header-left-101>` 挂载切换器 |
| 修改 | `frontend/apps/web-antd/src/views/erp/construction/shared/use-default-project.ts` | 拆分 `getWorkspaceFilterProjectId()` 与 `getCreateFormProjectId()` |
| 修改 | `frontend/apps/web-antd/src/adapter/vxe-table.ts` | `useVbenVxeGrid` 统一接入列表筛选项目（不回落）+ `keep-alive` 懒刷新 + `route.query` 受控白名单回填（供迭代三/四下钻复用） |
| 修改 | 4 个独立单据编辑页：`purchase/order/form-page.vue`、`construction-log/form-page.vue`、`owner-supplied-in/form-page.vue`、`owner-return/form-page.vue` | 将直接调用 `resolveDefaultProjectId(projects)` 改为优先取 `getCreateFormProjectId()` |
| 修改 | 9 个财务/报表全局页（`account-ledger`、`cash-settlement`、`invoice-tax`、`payable`、`project-cost`、`receivable`、`reimburse`、`retention`、`project-profit`） | 在 `currentProjectId !== undefined` 时挂载 `<ErpProjectScopeBanner>` |
| 修改 | `frontend/apps/web-antd/src/views/erp/home/index.vue` 及 `modules/time-summary-chart.vue` | 首页绑定全局项目；`TimeSummaryChart` 在标题注明「全部项目」或随 `projectId` 联动过滤（避免单项目视图误导） |
| 修改 | `frontend/apps/web-antd/src/components/erp-ai-assistant/ai-assistant-panel.vue` | `selectedProjectId` 默认跟随全局 Store 变化 |

### 1.2 核心实现规格

1. **Pinia Store（`src/store/erp-project.ts`）**：
   - 状态：`currentProjectId: number | undefined`（`undefined` = 全部项目）、`projects: ErpConstructionProjectApi.Project[]`、`loaded: boolean`。
   - 持久化 Key：`erp:workspace:project:${username || 'anon'}`（按登录账号隔离；必须显式导出 `$reset()` 清理内存态，以兼容 `auth.ts` 的 `resetAllStores()`）。
   - 初始化：复用 `fetchProjectSimpleListCached()`（`ErpProjectController.getProjectSimpleList()` 无 `@PreAuthorize` 限制）；若本地无有效缓存且存在 `defaultStatus === true` 的项目，**仅用于新建表单兜底或首次默认选中**（按用户显式选择为准）；若缓存的项目 ID 已不在最新列表中，自动回退为 `undefined`。
   - 登出/重登：`auth.ts` 中同步调用 `invalidateDefaultProjectCache()`，杜绝 30 秒 TTL 内跨账号读到旧项目缓存。
2. **语义拆分（修复原方案阻塞项）**：
   - `getWorkspaceFilterProjectId()`：直接返回 `useErpProjectStore().currentProjectId`，为 `undefined`（全部项目）时**返回 `undefined`，严禁回落到 `defaultStatus`**。
   - `getCreateFormProjectId()`：供新增弹窗与 4 个 `form-page.vue` 使用；优先返回 `currentProjectId`，仅在为 `undefined` 时再回落到 `resolveDefaultProjectId(list)`。
   - `applyDefaultProjectToForm()` 默认改走 `getCreateFormProjectId()`；`useVbenVxeGrid` 的 `beforeAutoLoad` 改走 `getWorkspaceFilterProjectId()`。
3. **`useVbenVxeGrid` 统一接入 `keep-alive` 与受控 `route.query`**：
   - 对 schema 中含 `fieldName: 'projectId'` 的 28 个列表页，自动监听 `erpProjectStore.currentProjectId`：
     - 处于激活态（`isActive`）时同步更新 `formApi.setFieldValue('projectId', nextId)` 并刷新；
     - 处于后台缓存态时仅置 `dirty = true`，待 `onActivated` 时补发一次查询。
   - 统一支持白名单 `route.query`（如 `projectId`、`status`、`no`、`bizId`、`keyword`）在首次加载/激活时回填至匹配表单项，供迭代三首页下钻和迭代四单据直跳复用（跳过 `tab`/`layout` 等页面私有参数）。
4. **财务全局页锁定提示条（决策 `1-C`）**：
   - `<ErpProjectScopeBanner>` 仅在 `currentProjectId !== undefined` 时渲染：`当前已锁定项目：{{ currentProjectName }}`，右侧提供 `[切回全部项目]` 按钮（调用 `setCurrentProject(undefined)`）。
   - 使用语义样式 `border-primary/30 bg-primary/5 text-foreground`，亮暗色自适应。

### 1.3 验收断言（PR 1）

- **单测**：`erp-project` Store 单测覆盖按用户名持久化隔离、失效 ID 自动回退、`logout`/`$reset()` 清空内存态与旧缓存；`getWorkspaceFilterProjectId()` 在“全部项目”下返回 `undefined`，`getCreateFormProjectId()` 回落 `defaultStatus`。
- **Playwright**：
  - 后台缓存 3 个 ERP 标签页，在顶栏切换项目时产生 **`0` 次**对应列表 API 并发请求；切回目标标签页后触发且仅触发 **`1` 次**刷新。
  - `1280×800` 亮/暗模式下，`#header-left-101` 切换器与面包屑、`headerRight` 之间无重叠、无溢出、面包屑保持单行（`h <= 24px`）。
  - 在 9 个财务全局页任一页中锁定单项目时，`<ErpProjectScopeBanner>` 可见且点击 `[切回全部项目]` 后恢复全量数据。

---

## 2. PR 2（迭代二）：表格数值排版统一 + 3 个重型表单迁 Drawer

### 2.1 涉及文件清单

| 操作 | 文件路径 | 职责 |
| :--- | :--- | :--- |
| 修改 | `frontend/apps/web-antd/src/adapter/vxe-table.ts` | 导出统一数值列 helper（`numericAmountColumnClass` / `alignRight` 预设），不新增 `CellAmount`/`CellQuantity` 渲染器 |
| 新增 | `frontend/apps/web-antd/src/views/erp/construction/shared/amount-text.vue` | 供 KPI/汇总栏等**非表格场景**使用（支持可选 `¥` 与语义色） |
| 修改（集中补齐右对齐 + `headerAlign: 'right'` + `tabular-nums`） | `purchase/in/data.ts`（12 处）、`purchase/return/data.ts`（10 处）、`purchase/order/data.ts`（6 处）、`stock/batch/modules/detail.vue`（5 处）、`stock/owner-supplied-in/data.ts`、`stock/owner-return/data.ts`、`stock/batch/index.vue`、`stock/consumption/index.vue`、`construction/finance/account-ledger/index.vue`、`construction/finance/cash-settlement/data.ts`、`construction/finance/project-cost/data.ts`、`construction/finance/reimburse/data.ts`、`construction/report/project-profit/data.ts`、`construction/finance/payable/data.ts`、`construction/finance/receivable/data.ts`、`construction/finance/measurement/data.ts`、`construction/finance/retention/data.ts`、`construction/labor/payroll/data.ts`、`construction/machine/shift/data.ts`、`stock/shared/stock-ledger-view.vue` | 全面补齐 `align: 'right'`、`headerAlign: 'right'`、`tabular-nums` 与正/零/负语义色（决策 `5-A`：表内不加 `¥` 前缀，单位统一放表头 `（元）`） |
| 修改（Modal → Drawer） | `construction/finance/measurement/modules/form.vue`（901 行，3 子表）及其宿主页 `measurement/index.vue` | 迁移为 `useVbenDrawer`（`appendToMain: false`，`w-[960px] max-w-[94vw]`） |
| 修改（Modal → Drawer） | `construction/engineering/change-order/modules/form.vue`（858 行，上传+子表）及其宿主页 `change-order/index.vue` | 迁移为 `useVbenDrawer`（`appendToMain: false`，`w-[820px] max-w-[92vw]`） |
| 修改（Modal → Drawer） | `construction/finance/reimburse/modules/form.vue`（584 行，附件上传）及其宿主页 `reimburse/reimburse-page.vue` | 迁移为 `useVbenDrawer`（`appendToMain: false`，`w-[780px] max-w-[92vw]`） |

### 2.2 核心实现规格

1. **数值列统一规范（决策 `5-A` + 实验 2 结论）**：
   - 在 `adapter/vxe-table.ts` 提供轻量 helper：
     - `getNumericToneClass(val, { positiveColor = false })`：返回 `tabular-nums` + `< 0`（`text-destructive font-medium`）/ `=== 0`（`text-muted-foreground`）/ `> 0`（`text-foreground font-medium`，仅在毛利/利润列开启正向高亮）。
     - 金额列统一使用既有 `formatter: 'formatAmount2'`（或数量列 `formatAmount3` / `formatAmount4`）+ `align: 'right'` + `headerAlign: 'right'` + `className: ({ row, column }) => getNumericToneClass(row[column.field])`。
     - 禁止在单元格正文拼接 `¥` 前缀；表头明确标注 `（元）` 或业务单位，保留原生 `.vxe-cell--label` 与剪贴板纯数字复制体验。
   - **顺带校验项**：若需在窄列截断时弹出完整数值 tooltip，可在 `vxe-table.ts` 局部验证 `showOverflow: 'tooltip'`（当前 `showOverflow: true` 在 `28px` 下实测未触发 tooltip）。
2. **Modal → Drawer 迁移红线（实验 3 结论）**：
   - 保留原有 `onOpenChange`、`lock`、`confirmLoading` 及未保存关闭确认语义。
   - **严禁开启 `appendToMain: true`**（实测 `1280px` + Dock 展开时主内容区仅 `636px`）；统一使用默认 `appendToMain: false`（`BODY` 级 `z-index: 2000`）。
   - 轻型弹窗（≤5 个字段、确认框、审批意见）继续保留 `useVbenModal`。

### 2.3 验收断言（PR 2）

- **静态与构建**：`cd frontend && pnpm -F @vben/web-antd typecheck && pnpm test:unit && pnpm -F @vben/web-antd build` 零错误。
- **Playwright**：
  - 采购入库、退货、库存及核心财务台账金额列：`getComputedStyle(td).fontVariantNumeric === 'tabular-nums'`、`textAlign === 'right'`、`th` 的 `textAlign === 'right'`，表头与内容右缘像素差 `<= 2px`，且单元格文本不含 `¥`。
  - 亮/暗双模式下负值渲染语义红（`text-destructive`），零值淡灰（`text-muted-foreground`）。
  - 3 个迁移后的 Drawer 在 `1280×800` 且右侧 `AiAssistantDock` 展开时干净覆盖 Dock（无水平溢出、无遮罩错位）。

---

## 3. PR 3（迭代三）：首页 `/erp/home` 升级为“行动工作台”

### 3.1 涉及文件清单

| 操作 | 文件路径 | 职责 |
| :--- | :--- | :--- |
| 修改 | `backend/yudao-module-erp/.../controller/admin/statistics/vo/overview/ErpOverviewRespVO.java` | `TodoItem` 新增可选 `extraGlobalCount` 字段（供 `PAYROLL_DRAFT` 携带全局/班组待办数，遵守 `API-1`） |
| 修改 | `backend/yudao-module-erp/.../dal/mysql/statistics/ErpOverviewMapper.java` & `ErpOverviewMapper.xml` | 新增 4 项财务红线待办与 `AI_GATEWAY_PENDING` 查询（支持 `gatewayUserId` + 跨项目 `EXISTS`） |
| 修改 | `backend/yudao-module-erp/.../service/statistics/ErpOverviewServiceImpl.java` | 解析 `ai-gateway` 数字 `userId`、聚合并回填新增待办与 `extraGlobalCount`（严守 `FIN-1`） |
| 修改 | `frontend/apps/web-antd/src/api/erp/statistics/overview/index.ts` | 对齐 `TodoItem.extraGlobalCount` DTO 类型（遵守 `API-1`） |
| 修改 | `frontend/apps/web-antd/src/views/erp/home/index.vue` | 两栏分组待办收件箱 + KPI 下钻 + `PAYROLL_DRAFT` 全局附注 + 低噪零项折叠 |

### 3.2 核心实现规格

1. **新增 5 项待办口径（严守 `FIN-1` 与实验 4 实测结论）**：

| 待办 Key | 权限码（真实 `@PreAuthorize`） | 查询口径（单项目 `projectId != null` 时） | 点击跳转目标 |
| :--- | :--- | :--- | :--- |
| `REIMBURSE_PENDING` | `erp:reimburse:query` | `erp_fin_reimburse`：`deleted = 0 AND status = 0 AND project_id = #{projectId}` | `/erp/reimburse?status=0` |
| `PAYROLL_DRAFT` | `erp:payroll:query` | 主计数：`erp_payroll` `deleted = 0 AND status = 0 AND scope_type = 'PROJECT' AND scope_id = #{projectId}`；伴随 `extraGlobalCount`：`scope_type IN ('ALL', 'TEAM')`（决策 `3-C`） | `/erp/labor/payroll`（或对应页签） |
| `MACHINE_SETTLEMENT_DRAFT` | `erp:machine-settlement:query` | `erp_machine_settlement s`：`deleted = 0 AND status = 0` 且 `(s.project_id = #{projectId} OR EXISTS (SELECT 1 FROM erp_machine_settlement_item i WHERE i.settlement_id = s.id AND i.deleted = 0 AND i.project_id = #{projectId}))` | `/erp/finance/payable-hub?tab=...` |
| `PAYMENT_PENDING` | **`erp:payment:query`**（修复原误写 `erp:fin-payment:query`） | `erp_fin_payment p`：`deleted = 0 AND status IN (0, 10)`（草稿+已审批待过账）且 `(p.project_id = #{projectId} OR EXISTS (... erp_fin_payment_item ...) OR EXISTS (... erp_fin_payment_item_project ...))` | `/erp/finance/cash-settlement` |
| `AI_GATEWAY_PENDING` | `erp:ai-mcp-log:query` | 在 `ErpOverviewServiceImpl` 按配置 `gatewayUsername`（默认 `'ai-gateway'`）解析 `system_users.id` 为字符串 `gatewayUserId`；**禁止硬编码 `creator = 'ai-gateway'`**；覆盖表与待审状态严格对齐 [McpLogBizStatusResolver.java](file:///home/marcus/project/my-workbench/backend/yudao-module-mcp/src/main/java/cn/iocoder/yudao/module/mcp/service/log/McpLogBizStatusResolver.java#L29-L89) 单一事实源 | `/ai/mcp-log` |

   - 若 `gatewayUserId` 不存在或停用，`AI_GATEWAY_PENDING` 显式返回 `0` 并记录 warn 日志，不影响其他统计返回。
   - 同步评估 [ErpOverviewMapper.xml](file:///home/marcus/project/my-workbench/backend/yudao-module-erp/src/main/resources/mapper/statistics/ErpOverviewMapper.xml#L164-L171) 中 `selectActiveProjects.pending_count`：若决定不纳入财务跨项目待办，需在表格表头 tooltip 注明「仅含该项目现场/业务待办数」，避免与上方汇总卡数字冲突。
2. **前端工作台布局（决策 `2-A`）**：
   - **不新增**账户余额或应付金额汇总卡（保留在 `/erp/finance/overview`）。
   - **KPI 卡片可下钻**：点击「在建项目」跳转 `/erp/project/list`，「今日出勤」跳转 `/erp/labor/work-log`（因已接入全局项目 Store，无需冗余传参，必要时通过 `route.query` 白名单携带筛选状态）。
   - **待办区两栏分组**：
     - 左栏 **「待人工确认（财务红线）」**：置顶 `PAYMENT_PENDING`、`REIMBURSE_PENDING`、`PAYROLL_DRAFT`（单项目下若有 `extraGlobalCount > 0`，显示次级提示「另有 X 张全局/班组工资单待确认」）、`MACHINE_SETTLEMENT_DRAFT`、`MEASUREMENT_PENDING`；`count > 0` 使用语义徽标高亮。
     - 右栏 **「业务待办与 AI 待复核」**：顶部突出 `AI_GATEWAY_PENDING`（点击跳 `/ai/mcp-log`），下方承接采购/甲供/记工/签证/台班待办，默认折叠 `count === 0` 的零项并提供「展开全部」开关。

### 3.3 验收断言（PR 3）

- **后端单测**：扩展 `ErpOverviewServiceImplTest` 覆盖 `projectId` 为空 / 单项目、`gatewayUserId` 数字 ID 解析、无 `ai-gateway` 账号降级、`PAYROLL_DRAFT.extraGlobalCount` 独立计数。
- **PostgreSQL 实库验证**：在隔离库验证跨项目 `erp_machine_settlement_item`、跨项目 `erp_fin_payment_item_project`、`status IN (0, 10)` 与 `creator = '<gatewayUserId>'` 精确命中（参考 `EXPLAIN` 计划，无类型错误）。
- **权限与前端**：无 `erp:payment:query` / `erp:ai-mcp-log:query` 权限角色不可见对应待办；点击任一待办卡片准确落到目标页并触发相应筛选（通过 PR 1 的 `route.query` 白名单承接）。

---

## 4. PR 4（迭代四）：`AiAssistantDock` 上下文感知与单据直跳

### 4.1 涉及文件清单

| 操作 | 文件路径 | 职责 |
| :--- | :--- | :--- |
| 抽离共享 | `frontend/apps/web-antd/src/views/erp/ai/shared/biz-route-map.ts` | 从 `mcp-log/data.ts` 抽离现有 16 种 `BIZ_ROUTE_MAP` 与 `resolveBizRoute()`（单一事实源，供 `mcp-log` 与 `ai-assistant-panel` 共用） |
| 修改 | `frontend/apps/web-antd/src/views/erp/ai/mcp-log/data.ts` | 改为 re-export 共享 `BIZ_ROUTE_MAP` / `resolveBizRoute` |
| 新增 | `frontend/apps/web-antd/src/components/erp-ai-assistant/page-context.ts` | 当前页面上下文采集、`useAiDocumentContext()` 与**真实路由前缀**快捷指令表 |
| 修改 | `frontend/apps/web-antd/src/components/erp-ai-assistant/ai-assistant-panel.vue` | 移除重复 `BIZ_TYPE_ROUTE_NAMES`；接入 `page-context.ts`、顶部上下文提示条（默认开启附带）、区分「直接发送」与「预填+引导选图」两类快捷指令、可点击单据胶囊 |
| 修改 | `frontend/apps/web-antd/src/api/erp/ai/agent.ts` | `streamAgentChat` 新增可选 `pageContext`（JSON 序列化随 FormData 发送） |
| 新增 | `backend/yudao-module-agent/.../controller/admin/vo/AgentPageContextVO.java` | 严格白名单字段 DTO（`routePath`、`routeTitle`、`docType`、`docId`、`docNo`）及长度/字符集校验 |
| 修改 | `backend/yudao-module-agent/.../controller/admin/ErpAgentChatController.java` | `/erp/ai/agent/chat/stream` 接收可选 `pageContext` JSON 字符串并做严格反序列化与校验 |
| 修改 | `backend/yudao-module-agent/.../service/runtime/ErpAgentServiceImpl.java` | 将校验后的 `pageContext` 作为**当轮用户消息前的只读上下文块**注入（**不修改 `ErpAgentPromptBuilder` System Prompt**） |

### 4.2 核心实现规格

1. **页面上下文自动采集与默认开关（决策 `4-①`）**：
   - 自动采集：`routePath`、`routeTitle`（`route.meta.title`）、`projectId` / `projectName`（来自 `useErpProjectStore`）。
   - 可选主动上报：`useAiDocumentContext()` 供详情 Drawer/编辑页在打开时上报 `{ docType, docId, docNo }`，关闭/卸载自动清空。
   - 面板顶部展示单行提示条（如 `当前上下文：XX 项目 · 应付管理`，附复选框「附带当前页上下文」，**默认开启**）。
2. **随真实路由前缀切换的快捷指令（决策 `4-①`）**：

| 当前路由前缀（已核对真实菜单） | 快捷指令 | 动作类型 |
| :--- | :--- | :--- |
| `/erp/finance`、`/erp/reimburse` | 「分析当前项目本月成本构成与异常」「查询当前项目未付应付汇总」 | 直接发送（只读） |
| `/erp/purchase`、`/erp/engineering/owner-supplied-in`、`/erp/engineering/owner-return` | 「查询当前项目待审核入库单」 / 「录入送货单并生成待入库单」 | 只读直接发送 / 带图**预填输入框并提示上传或粘贴图片** |
| `/erp/labor` | 「核对今日考勤与餐费记录差异」 / 「按默认流程登记今日打卡」 | 只读直接发送 / 带图**预填并提示上传合照** |
| `/erp/engineering` | 「汇总当前项目本月待审计量项」 / 「根据现场照片创建签证草稿」 | 只读直接发送 / 带图**预填并提示上传现场照片** |
| `/erp/machine` | 「查询当前项目本月待确认台班汇总」 | 直接发送（只读） |
| 其他页面（默认） | 「查询当前项目在建概况」「查看我的待办指引」 | 直接发送（只读） |

3. **单据直跳（复用 `BIZ_ROUTE_MAP`）**：
   - 从 `AgentToolTraceVO` 读取 `bizType`、`bizId`、`bizNo`，通过共享 `resolveBizRoute(bizType)` 解析目标路由。
   - 携带标准 `route.query`（如 `?no=<bizNo>` 或 `?id=<bizId>`）执行 `router.push(...)`；由 PR 1 中 `useVbenVxeGrid` 的白名单 `route.query` 回填机制承接定位。右侧 `AiAssistantDock` 因 `:close-on-navigate="false"` 保持展开不打断对话。
4. **后端注入位置与安全边界（修复 System Prompt 缓存失效问题）**：
   - **严禁把 `pageContext` 拼接到 `ErpAgentPromptBuilder.buildSystemPrompt()`**（避免每次切页击穿大模型 Prompt Cache，且避免 `AgentCompactionService` 上下文估算漂移）。
   - `ErpAgentChatController` 接收 `pageContext`（总长度 `<= 500` 字符，反序列化到 `AgentPageContextVO` 并校验 `routePath` 仅允许 `/` 开头路径字符、`docNo` 等排除换行/控制字符），在 `ErpAgentServiceImpl` 中作为**当轮用户消息前的只读参考前缀块**注入，明确提示「仅为用户当前浏览页面参考，不替代 RBAC 权限与工具实查结果」。

### 4.3 验收断言（PR 4）

- **后端单测**：`cd backend && mvn -pl yudao-module-agent -am test`，验证：
  - 不传 `pageContext` 时 100% 向后兼容；
  - 超长（`> 500`）或含非法字段/换行符的 `pageContext` 被拒绝或安全过滤；
  - `ErpAgentPromptBuilder.buildSystemPrompt(projectId)` 输出在不同 `pageContext` 下保持字节级一致（未受污染）。
- **前端与 Playwright**：
  - `pnpm -F @vben/web-antd typecheck && pnpm test:unit && pnpm -F @vben/web-antd build` 通过。
  - 切换 `/erp/reimburse` ↔ `/erp/labor/work-log` 时快捷指令实时切换；点击带图指令仅预填输入框并显示传图提示，不发网络请求。
  - 点击 AI 消息底部单据胶囊后主内容区跳转并按 `no`/`id` 自动筛选，右侧 `AiAssistantDock` 保持展开且会话不丢失。

---

## 5. 统一验证命令（每个 PR 合并前必跑）

```bash
# 前端（所有 PR 必跑）
cd frontend && pnpm -F @vben/web-antd typecheck
cd frontend && pnpm test:unit
cd frontend && pnpm -F @vben/web-antd build

# 后端（PR 3 跑 erp + PG 实库；PR 4 跑 agent）
cd backend && mvn -pl yudao-module-erp -am test
cd backend && IT_DB_PASSWORD='...' mvn -pl yudao-module-erp -am \
  -Dtest=ErpP0PostgresIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test
cd backend && mvn -pl yudao-module-agent -am test
```

> 提示：严禁用跳过测试的部署脚本代替验证；涉及 UI 布局与跨页交互的 PR（PR 1–4），建议在隔离的 `verify-web-antd` 栈上补跑对应 Playwright 断言后再合并。
