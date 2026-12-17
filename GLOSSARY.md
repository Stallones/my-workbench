# GLOSSARY.md

| 术语（Term） | 定义 | 所属模块（Module） |
| :--- | :--- | :--- |
| `AiProviderClient` | 多供应商原生 HTTP 模型调用端口（`chat` / `listModels`），背后由 OpenAI/DeepSeek、Gemini、Anthropic、Ollama 四个协议适配器实现 | `yudao-module-mcp` (`framework/provider/`) |
| `AiProviderEndpointConfig` | 供应商端点归一化、超时上限与回环文件名头检测共享规则 | `yudao-module-mcp` (`framework/provider/`) |
| `McpGatewayIdentityExecutor` | 唯一的 `ai-gateway` 受限身份校验（禁 `super_admin`）与线程级安全/审计上下文切换执行器 | `yudao-module-mcp` (`framework/security/`) |
| `AiUploadImageStager` | 上传图片的格式/大小/路径校验、本地白名单目录暂存与 `FileService` 上传模块 | `yudao-module-mcp` (`framework/support/`) |
| `PayableSource` | 应付与付款明细源单生命周期端口（快照读取、收款方校验、加锁过账/分摊或写成本、反冲、应付台账行与分项目未付汇总） | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `PayableSourceRegistry` | 按 `PaymentItemBizTypeEnum` 索引全部 12 类 `PayableSource` 的唯一注册表，并提供应付查询分组筛选（`PURCHASE`/`MACHINE`/`MEAL`） | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `CounterpartyResolver` | 跨财务服务的往来方名称批量解析端口（含 `SUBCONTRACTOR` 归并 `SUPPLIER`、报销/餐费自由收款方兜底） | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `DocumentNoResolver` | 按来源单据类型（`DocumentBizTypeConstants`）批量反查单据号的共享解析端口 | `yudao-module-erp` (`construction/service/finance/payable/`) |

| `ErpDocumentAttachmentService` | 单据附件（`erp_fin_attachment`）单写者，统一 STO-2 文件名提取、UTF-8 解码与 255 字符保后缀截断，服务报销/记工/变更/返工 | `yudao-module-erp` (`construction/service/finance/`) |
| `PaymentReservationQuery` | 统一应付反向查询端口：单一口径校验待确认付款（`DRAFT`/`APPROVED`）、生效付款及付款明细审计记录 | `yudao-module-erp` (`construction/service/finance/payable/`) |
| `ReimbursePurchaseAdvanceService` | 报销关联私户采购入库的在途预占、DB-1 升序行锁校验、核销回写、反冲与列表填充唯一所有者 | `yudao-module-erp` (`construction/service/finance/payable/`) |