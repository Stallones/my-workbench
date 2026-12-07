# ERP BOQ 单维库存实现报告（D-026 v2.1）

> 2026-11-20；状态：后端/前端实现完成，V26–V29 已在 48082 验证实例应用
> 设计：`docs/erp-inventory-design.md` v2.1；决策：`docs/decision-log.md` D-026
> 范围：BOQ 单维库存、批次、工程量消耗、甲供入库/退回、采购 BOQ 化、产品/销售退出

## 1. 交付内容

| 层 | 内容 |
|---|---|
| 迁移 | V26 库存重构；V27 菜单/字典；V28 对账视图；V29 消耗更正对账口径 |
| 单账 | `ErpStockLedgerService.post/reverse` 单一写入口；固定锁序；幂等键 `(biz_type,biz_id,biz_item_id,batch_item_id,posting_version)` |
| 批次 | `erp_stock_batch(_item)` 权威子账；一车一单一批；`yyyyMMdd-A01/B01`；FIFO 余量 |
| 消耗 | `erp_engineering_consumption`；计量审定生成 100/101，更正 104（105 预留）；甲供只记数量 |
| 更正 | `POST /erp/measurement/correct-consumption`（管理员，权限 `erp:measurement:update-consumption`）：已审定消耗行按绝对数量差额补扣/退回原批次，写 104 流水与单据事件；更正后计量单禁止作废；消耗台账页提供“更正”入口 |
| 甲供 | 入库（90/91）、退回（110/111），均走库存单 + 批次 + 流水 |
| 采购 | 订单/入库/退货改 BOQ 材料项 + 现场仓 + 到场日/车号；退货必须指定原入库行 |
| 退出 | 产品、销售后端代码删除；客户主数据迁出 sale 包；历史收款单只读；资金台账不再统计旧销售收款 |
| 查询 | 项目库存、批次、消耗台账、库存流水、可用量、对账/重建接口 |
| 前端 | 采购三单 BOQ 化；新增项目库存/批次/甲供入库/消耗台账/甲供退回五页；计量单支持材料消耗编辑；首页改为采购口径；收款单只读 |
| 对账 | V28 四个视图：批次余量、库存投影差、消耗差、幂等重复 |

## 2. 验证

- 后端 ERP 单测：427 个用例通过（`mvn -pl yudao-module-erp -am test`；新增消耗更正 3 个用例）。
- V26/V27/V28：在回滚事务中整体 dry-run 通过；V27 幂等重复执行不产生重复菜单/授权/字典；对账视图创建 4 个。V29 已在 48082 验证库实际应用。
- V27 菜单：22 个新菜单、44 条授权；82 个旧菜单下线并删授权；6 个字典类型、49 条字典数据。
- 前端：`vue-tsc` 类型检查通过；ERP 目录 `oxlint` 0 错误；`pnpm -F @vben/web-antd build` 通过（仅有既有大 chunk 警告）。
- 启动应用：`yudao-server` 新 jar 构建通过；以 `DB_PASSWORD=inspection`、`--server.port=48082` 启动，Flyway 应用 V26–V29。
- 端到端联调（48082，测试数据）：甲供入库 10 → 审核生成 `20261120-A01`/90 流水；甲供退回 3 → 110 流水；采购订单→入库 20 → `20261120-B01`/70 流水（含税成本 565/吨）；计量审定消耗 A 2.5、B 5 → 100 流水；采购退货 2 → 80 流水；消耗更正 A 2.5→4→1→0、B 5→2，生成 104 流水且批次余量与投影一致；作废已更正计量单被 091032 阻断；`reconciliation` 始终 `consistent=true`。
- 修复：甲供入库/退回明细未回填 `warehouse_id` 导致 `erp_stock_in_item/out_item` NOT NULL 报错；已按表头现场仓写入明细。

## 3. 兼容与保留

- `erp_stock.product_id`、`erp_stock_record.product_id` 等旧列保留为 nullable；`uk_erp_stock_01` 暂留，V29 归档旧表时删除。
- `erp_finance_receipt` 历史数据只读保留；`/erp/finance-receipt` 仅查询/分页/导出。
- `ErpPurchaseStatistics` 保留；销售统计与首页销售卡片移除。
- 客户菜单 652 迁至 ERP 根 597；617 改名“仓库管理”。

## 4. 未完成 / 后续

- V33：归档旧 product/sale 表，删除 `uk_erp_stock_01`，清理旧 stock_in/out 历史入口（V30 已用于下线客户信息菜单，V31 已用于合同清单升级，V32 已将合同清单新增/修改/删除按钮置为停用并清理角色授权）。
- `update-consumptions` 独立“消耗维护”入口尚未做前端页面；已申报（未审定）计量单的消耗调整仍缺页面，草稿在计量表单内编辑，已审定在消耗台账走“更正”。
- `stock_record` 只读流水页未做前端菜单（后端接口已就绪）。
- 旧运行实例（48080，V25 jar）未重启；新实例 48082 验证后按 runbook 切换。
- 更正口径限制：已做消耗更正的计量单不允许作废（091032），避免 104 更正流水与 101 作废反冲叠加；P2 如要支持“更正后作废”，需补独立调整单模型。
