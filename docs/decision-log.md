# 架构决策日志

仅保留当前仍生效、无法仅从源码推断的非显而易见决策与被否决备选。历史变更与过程记录查 `git log` 与 `backend/yudao-server/src/main/resources/db/migration/`。

## 平台与域边界（D-001 / D-003 / D-011 / D-012 / D-013 / D-024）

- **单域单端**：仅保留 `yudao-module-erp`（施工子域包 `cn.iocoder.yudao.module.erp.construction`）与前端 `apps/web-antd`（Ant Design Vue）；无独立 `workbench` 模块或前缀，已移除产品/销售及未启用模板 app/模块。
- **多用户无多租户**：保留角色、菜单、按钮权限；已删除多租户代码与表（保留 `system_*`/`infra_*` 的 `tenant_id` 列）。数据权限仅对 `system` 内置表生效，ERP 全量可见（不加 `dept_id`）。
- **范围裁剪**：无分包、无借支、无进度/日报、无领料/退料/盘点；短信、站内信、邮件、OAuth2、岗位、部门层级、操作日志、地区 IP 等未使用系统域问题一律 won't-fix，不为未启用功能改 `yudao-framework`/`system`/`infra` 核心代码。

## 对象存储（D-016）

- 本地与私有化对象存储使用冻结社区版 MinIO `RELEASE.2025-04-22T22-12-26Z`（最后带完整 Console 的版本，已停止维护）；仅绑 `127.0.0.1` 或内网，bucket 私有并经 `/admin-api/infra/file/...` 代理，禁匿名直连。
- **否决**：RustFS（年轻）、SeaweedFS（单节点过重）、MinIO AIStor Free（专有许可）。

## 业务编号（D-018）

- 所有主数据与单据业务编号 `no` 由服务端按规则自动生成（`ErpNoRedisDAO`），创建时覆盖请求值，更新时忽略伪造编号、保持原号不可改。

## 劳务（D-021 / D-022）

- **日工价与 9 小时折算**：取值优先级为「请求值 → 工人默认 → 工种默认」，`0` 视为未配置继续回退，均未配置拒绝生成；小时单价 = 日工价 ÷ 9，加班费 = 日工价 × 加班工时 × 倍率 ÷ 9。班组仅保留主数据，不进签到与记工流。
- **每日单一有效工单**：同一项目同一日期仅允许一张草稿/待确认/已确认记工单（`deleted = 0` 且有效状态），作废/逻辑删除不占用日期、可重新生成。

## 计价、库存、财务与工程边界（D-025 / D-026 / D-027 / D-028）

- **计价单源（V72）**：已退役旧 `erp_boq_item` / `erp_eng_quota` 写入与累计字段，以 `erp_pricing_item` 为单一清单源。
- **库存账（`ErpStockLedgerService`）**：唯一写入口，仅留采购退货与甲供退回两类退库，禁止调拨、领料、退料与盘点。A 料（甲供）仅记数量、成本恒 `0`；B 料（自购）按批次 FIFO 计价。`remain_count = 0` 不等于批次作废；仅反审核且无引用时置作废。消耗按绝对用量录入，不随审定量比例缩放。
- **项目成本账（`erp_project_cost`）**：收敛为 `LABOR`/`MATERIAL`/`MACHINE`/`EXPENSE`/`TAX`/`OTHER` 6 类；材料采用方案 B（采购入库 − 退货按原批次成本冲减，退货价差单列 `PURCHASE_RETURN_DIFF` 记 `OTHER`）。业务证据单据（订单、台班、记工、草稿、未计量变更/返工）绝不过财务账。
- **资金总账**：账户余额、期末余额与逐笔流水由同一批资金来源实时聚合，不建第二套余额表；内部转账不计收支。
- **统一应付/付款**：跨项目工资/报销/机械付款通过 `erp_fin_payment_item_project` 固化分摊；`erp_fin_payment_item` 允许 `PURCHASE_RETURN` 负数抵扣明细，单头实付维持 `> 0`。
- **机械租赁**：`OWNED` 自有机械禁录台班与月结（`supplier_id` 为空）；`LEASED` 外租按天台班，月结按明细逐条入成本；`fuel_included`/`repair_included` 防油修双计。
- **工程计量与返工**：月度计量合并 4 类（`NEW_INSTALL`/`DEMOLITION`/`CHANGE_VISA`/`REWORK`），仅 `NEW_INSTALL` 计入主合同累计；`approved_unit_price` 为 `NULL` 表示沿用申报价，`0` 表示零价。`SELF`/`SUPPLIER` 返工不计量、不重复记成本，赔款现金走 `OTHER_ENTRY (REWORK_CLAIM)`。

## 报销第三方人员（D-029）

- 第三方人员复用 `claimant_type=OTHER`（`claimant_id` 必空、`claimant_name` 必填）作为一次性快照，不建第三方档案表；不得随工资发放或冲借支。
- 显式传 `OTHER` 禁按姓名绑定同名工人；显式传 `WORKER` 未唯一匹配时拒绝，不静默降级为 `OTHER`。

## 前端工作区与排版约定（D-030）

- **无感全局项目**：不设顶栏项目切换器与财务页顶部锁定提示条。项目台账存在 `defaultStatus = true` 默认项目时全局以此为准（单页切换不覆写）；无默认项目时跨菜单记忆最近选择（清空保持「全部项目」`'ALL'`）。
- **表格数值**：`VxeTable` 金额/数量列使用纯千分位数字 + 右对齐表头/内容 + `tabular-nums`，单元格不加 `¥` 前缀，单位放列头 `（元）`；`¥` 仅用于 KPI/汇总等非表格区。
- **首页与财务概览分工**：`/erp/home` 仅承担行动收件箱与项目/出勤快报；账户余额与应付汇总单源留在 `/erp/finance/overview`。
- **宽表单抽屉**：`measurement`、`change-order`、`reimburse` 表单抽屉统一 `appendToMain: false`（挂载 `body`），避免窄屏展开 AI Dock 时溢出。

## 餐费汇总与应付退回（D-031 / V76 / V77）

- 每日考勤餐费页仅保存草稿餐费（`status = 0`，`0` 条成本）；在餐费台账确认后聚合生成 `CFHZ` 餐费汇总应付单并写入 `MEAL_SETTLEMENT` 成本。
- 已确认未付餐费汇总单退回统一收口在 `/erp/finance/payable-hub?tab=payable`（`erp:payable:return`），必填退回原因；执行追加式红冲成本与逻辑删除汇总单（不物理删成本行），并释放餐费记录回草稿。

## 公共成本中心项目（D-032 / V85）

- `erp_project.project_type` 区分 `PROJECT`（工程项目）与 `OVERHEAD`（公司公共费用成本中心）；数据库约束 `ck_erp_project_type`、`ck_erp_project_overhead_not_default` 与局部唯一索引 `uk_erp_project_overhead` 保证全库至多 1 个生效 `OVERHEAD`、禁设默认且禁删，并由迁移幂等初始化 `PRJ-OVERHEAD`（「公司（公共费用）」）。
- 工程域（合同、计量、日常工程量、变更、返工、施工日志、甲供料）强校验拦截 `OVERHEAD`；毛利报表将其置底且 `projectCount` 仅计真实工程项目，展示「工程项目毛利小计 − 公司公共费用 = 公司参考净利」；首页概览同步排除 `OVERHEAD`。

## 统一月度合并工资单与固定月薪（D-033 / V86）

- `erp_worker.pay_mode` 区分 `DAILY`（按日记工）与 `MONTHLY`（固定月薪，配合 `default_monthly_salary`）。
- 月工资单收敛为公司级统一合并单（`scope_type = ALL`，`uk_erp_payroll_draft_all` 保证按月唯一草稿）；`erp_payroll_item` 按工人唯一（`project_id IS NULL` 时走 `uk_erp_payroll_item_worker`，保留 `uk_erp_payroll_item_legacy` 兼容历史按项目行），同一工人统一算一次个税/扣款/实发。
- `erp_payroll_item_alloc` 记录按项目/公共成本中心的拆解来源（`WORK_LOG`/`MONTHLY_SALARY`）并带 4 个复合活外键；确认时按拆解行写入 `erp_project_cost`（`LABOR`），付款时 `PayrollPayableSource` 按含 `OVERHEAD` 的全口径权重分摊实付至 `erp_fin_payment_item_project`，杜绝公共人员工资错摊入真实工程项目。
