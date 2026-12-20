# GLOSSARY.md

| 术语（Term） | 定义 | 所属模块（Module） |
| :--- | :--- | :--- |
| `AiProviderClient` | 多供应商原生 HTTP 模型调用端口（`chat` / `listModels`），背后由 OpenAI/DeepSeek、Gemini、Anthropic、Ollama 四个协议适配器实现 | `yudao-module-mcp` (`framework/provider/`) |
| `AiProviderEndpointConfig` | 供应商端点归一化、超时上限与回环文件名头检测共享规则 | `yudao-module-mcp` (`framework/provider/`) |
| `McpGatewayIdentityExecutor` | 唯一的 `ai-gateway` 受限身份校验（禁 `super_admin`）与线程级安全/审计上下文切换执行器 | `yudao-module-mcp` (`framework/security/`) |
| `AiUploadImageStager` | 上传图片的格式/大小/路径校验、本地白名单目录暂存与 `FileService` 上传模块 | `yudao-module-mcp` (`framework/support/`) |
| `PayableSource` | 应付与付款明细源单生命周期端口（快照读取、收款方校验、加锁过账/分摊或写成本、反冲、应付台账行与分项目未付汇总） | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `PayableSourceRegistry` | 按 `PaymentItemBizTypeEnum` 索引全部 11 类活跃 `PayableSource` 的唯一注册表（已退役 `LoanPayableSource`），并提供应付查询分组筛选（`PURCHASE`/`MACHINE`/`MEAL`） | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `CounterpartyResolver` | 跨财务服务的往来方名称批量解析端口（含 `SUBCONTRACTOR` 归并 `SUPPLIER`、报销/餐费自由收款方兜底） | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `DocumentNoResolver` | 按来源单据类型（`DocumentBizTypeConstants`）批量反查单据号的共享解析端口 | `yudao-module-erp` (`construction/service/finance/payable/`) |

| `ErpDocumentAttachmentService` | 单据附件（`erp_fin_attachment`）唯一存储与单写者，统一 STO-2 文件名提取、UTF-8 解码、255 字符保后缀截断、按 URL 归一化去重（同 URL 保留元数据更全项）与批量读取，统一承载报销凭证与变更签证图片（移除 `proof_images`/`image_urls` JSON 双写） | `yudao-module-erp` (`construction/service/finance/`) |
| `PaymentReservationQuery` | 统一应付反向查询端口：单一口径校验待确认付款（`DRAFT`/`APPROVED`）、生效付款及付款明细审计记录 | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `ReimbursePurchaseAdvanceService` | 报销关联私户采购入库的在途预占、DB-1 升序行锁校验、核销回写、反冲与列表填充唯一所有者 | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `PricingCatalog` | 计价清单唯一数据源与已计量端口（`ErpPricingItemService`）：统一维护 `CONTRACT_IN`/`CONTRACT_OUT`、解析下游单据计价快照、DB-1 按 `pricing_item_id` 升序加行锁实时防超量校验，并批量聚合已计量/剩余量（取消 BOQ 同步与累计列双写） | `yudao-module-erp` (`construction/service/finance/`) |
| `ReimburseClaimantResolver` | 报销人身份解析器：集中负责报销人写入校验与档案姓名一致性归一化、分页关键字 ID 反查、列表/树状只读档案姓名批量解析与同人判定 | `yudao-module-erp` (`construction/service/finance/`) |