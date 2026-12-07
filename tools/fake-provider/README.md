# ERP Fake Provider 测试服务

零外部依赖的本地假模型网关（仅使用 Python 3 标准库），用于在接入真实付费大模型 API 之前，通过**固定图片文件名**完整跑通：
1. Web 端 **AI 管理 → 模型配置** 连通性测试（支持 OpenAI / Gemini / Anthropic / Ollama 4 种协议）
2. Web 端 **报销表单 / 采购订单表单**「AI 识图自动填表」完整链路
3. 本地智能网关（如 Hermes）调用 `/mcp` 端点的多轮工具链流程（打卡不识图挂原图、记忆沉淀、报销金额核对、采购两阶段确认入库、异常拦截等）

---

## 1. 快速启动

```bash
cd /home/marcus/project/my-workbench/tools/fake-provider
bash start.sh
```

默认监听：`http://127.0.0.1:18080`（可通过环境变量 `FAKE_PROVIDER_HOST`、`FAKE_PROVIDER_PORT` 或参数 `--port` 修改）。
首次启动会自动生成全部标准测试 PNG 图片到 `fixtures/` 目录。

---

## 2. 在 ERP「AI 管理 → 模型配置」中填写参数

模型配置已简化为**全局单一默认模型**（同时处理文本对话与图片识图，无需选择用途分类或调节采样温度/超时/重试）：

| 协议 (`provider`) | 接口地址 (`baseUrl`) | 模型标识 (`modelId`) | API Key | 默认模型 |
|---|---|---|---|---|
| `OPENAI_COMPAT` | `http://127.0.0.1:18080/v1` | `fake-vision-v1` | `fake-key` | 开启 |
| `GEMINI` | `http://127.0.0.1:18080/v1beta` | `gemini-2.5-flash` | `fake-key` | 按需 |
| `ANTHROPIC` | `http://127.0.0.1:18080` | `claude-fake` | `fake-key` | 按需 |
| `OLLAMA` | `http://127.0.0.1:18080` | `qwen2.5vl` | 留空即可 | 按需 |

配置后点击 **测试连通**，返回 `ping -> pong (fake-provider)` 即连通成功；开启 **设为默认模型** 后，右侧「AI 链路测试台」与报销/采购表单 AI 识图会统一路由到该模型。

---

## 3. 右侧「AI 链路测试台」数字菜单与固定图片触发

在 **AI 管理 → 模型配置** 页面右侧的测试对话框中，可直接点击或输入数字发送指令，也可直接上传（或粘贴）`tools/fake-provider/fixtures/` 下的固定名称图片：

### 数字快捷菜单（`0`–`12`，已收敛为 `erp_schema` / `erp_query` / `erp_write` 三工具）

| 指令 | 说明 | 触发 MCP 工具 |
|---|---|---|
| `0` / `菜单` | 显示全部测试指令与图片触发说明 | 文本直接回复 |
| `12` / `手册` | 查阅资源操作手册与字段白名单 | `erp_schema` |
| `1` | 读取全局与项目记忆 | `erp_query(MEMORY)` |
| `2` | 查询今日打卡候选工人 | `erp_query(CHECKIN_CANDIDATE)` |
| `3` | 查询报销单列表与状态 | `erp_query(REIMBURSE)` |
| `4` | 查询项目库存与采购入库 | `erp_query(STOCK, queryType=ALL)` |
| `5` | 查询项目财务总览（成本/毛利） | `erp_query(FINANCE_OVERVIEW)` |
| `6` | 查询未付应付台账 | `erp_query(PAYABLE)` |
| `7` | 批量建工人直接落库（停用态20） | `erp_write(WORKER, CREATE)` |
| `8` | 财务红线越权测试 | `erp_write(FIN_PAYMENT)`（验证 `403 FORBIDDEN`） |
| `9` | 检索启用项目列表 | `erp_query(PROJECT)` |
| `10` | 写入项目记忆 | `erp_write(MEMORY, UPSERT)` |
| `11` | 登记机械台班草稿 | `erp_write(MACHINE_SHIFT, CREATE)` |

### 固定图片文件名触发矩阵

在 Web 端上传 `tools/fake-provider/fixtures/` 下对应文件名的图片，或使用已嵌入 PNG `tEXt` 元数据标签的图片，或由网关在消息中提及文件名，即可触发对应剧本：

| 图片文件名 | 场景分类 | 预期行为 / 后端验证重点 |
|---|---|---|
| `reimburse_ok.png` | Web 识图 / 网关 | 返回 `MEAL`、`328.50` 元、`2026-11-27`、微信支付，无告警 |
| `reimburse_fuel.png` | Web 识图 / 网关 | 返回 `FUEL`、`650.00` 元、`挖机柴油加注` |
| `reimburse_warn.png` | Web 识图异常校验 | 故意返回斜杠日期、负金额、未知分类 `DINNER`，验证后端降级并输出 3 条告警 |
| `reimburse_mismatch.png` | 网关工具链 | 触发 `amount=500` vs `ocrAmount=328.50` 拦截返回 `NEED_CONFIRM`，确认后建单 |
| `purchase_ok.png` | Web 识图 / 网关 | 匹配本地供应商「材料供应商1」，2 行明细合计 `1850.00` 元，生成待审核入库单（`status=10`） |
| `purchase_tax.png` | Web 识图 / 网关 | `SPECIAL` 13% 专票，10 根 × 100 + 13% 税 = `1130.00` 元 |
| `purchase_diff.png` | Web 识图 / 网关 | 行小计 `1200 != 1250`、总额 `2000 != 1850`，触发算术偏差告警 / `VALIDATION_ERROR` 拦截 |
| `purchase_unknown_supplier.png` | Web 识图异常校验 | 供应商「测试不存在建材商行」无匹配记录，触发未匹配供应商告警 |
| `checkin_daily.png` | 网关打卡流程 | **不识图**：先查候选工人，再将原图直接挂到 `WORK_LOG` |
| `checkin_laowang.png` | 网关消歧+记忆 | 先读记忆、查「老王」、向用户追问确认后提交打卡并写入 `.md` 记忆 |
| `error_bad_json.png` | 故障注入 | 返回非 JSON 文本，触发 `AI_VISION_EXTRACT_FAILED` |
| `error_500.png` | 故障注入 | 返回 HTTP 500，验证重试与失败日志 |
| `error_timeout.png` | 故障注入 | 延迟响应（默认 3 秒，可设 `FAKE_PROVIDER_TIMEOUT_DELAY`）后返回默认识别结果 |

> 剧本字段可在 [scenarios.json](./scenarios.json) 中直接修改；修改后执行 `curl -X POST http://127.0.0.1:18080/_debug/reset` 即刻热加载。

---

## 4. 调试端点

- `GET http://127.0.0.1:18080/health`：查看存活状态
- `GET http://127.0.0.1:18080/_debug/scenarios`：列出当前全部已加载场景
- `GET http://127.0.0.1:18080/_debug/requests`：查看最近 50 条模型请求日志（含匹配规则与脱敏图片摘要）
- `POST http://127.0.0.1:18080/_debug/reset`：清空请求历史并重新加载 `scenarios.json` 与 `fixtures/`

---

## 5. 接入本地网关（Hermes / OpenAI Client）

将网关的大模型 Base URL 指向 `http://127.0.0.1:18080/v1`（API Key 任意非空值如 `fake-key`），即可用 `checkin_daily.png`、`checkin_laowang.png`、`reimburse_mismatch.png`、`purchase_ok.png`、`purchase_diff.png` 跑通工具调用闭环，待全链路验收通过后再无缝切换为真实大模型 API 地址与密钥。
