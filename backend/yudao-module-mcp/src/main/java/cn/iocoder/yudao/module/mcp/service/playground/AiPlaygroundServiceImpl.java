package cn.iocoder.yudao.module.mcp.service.playground;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mcp.controller.admin.playground.vo.AiPlaygroundChatRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.playground.vo.AiPlaygroundMenuRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderClient;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderRequest;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderResponse;
import cn.iocoder.yudao.module.mcp.framework.security.McpGatewayIdentityExecutor;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager.StagedUploadImage;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpResourceCatalog;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

/**
 * AI 链路测试台 Service 实现类
 *
 * 将默认模型（文本 + 图片）与收敛后的 3 个统一 MCP 工具（erp_schema / erp_query / erp_write）对接，
 * 并以 ai-gateway 受限身份执行工具调用，实现端到端联调与权限红线验证。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AiPlaygroundServiceImpl implements AiPlaygroundService {

    private static final int MAX_HISTORY_MESSAGES = 24;
    private static final int MAX_TOOL_ROUNDS = 6;

    private static final List<AiPlaygroundMenuRespVO.MenuCommand> DEFAULT_COMMANDS = List.of(
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("0").label("查看菜单").description("列出全部数字快捷指令与固定图片触发剧本").sampleInput("0").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("1").label("项目记忆").description("调用 erp_query(MEMORY) 读取全局与项目记忆").sampleInput("1").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("2").label("打卡候选人").description("调用 erp_query(CHECKIN_CANDIDATE) 查询今日可签到工人").sampleInput("2").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("3").label("报销列表").description("调用 erp_query(REIMBURSE) 查询报销单据与审批状态").sampleInput("3").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("4").label("采购库存").description("调用 erp_query(STOCK) 查询库存与采购入库").sampleInput("4").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("5").label("成本毛利").description("调用 erp_query(FINANCE_OVERVIEW) 查询财务只读总览").sampleInput("5").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("6").label("应收应付").description("调用 erp_query(PAYABLE) 查询往来款项").sampleInput("6").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("7").label("批量建工人").description("调用 erp_write(WORKER) 直接批量新建工人档案（停用态入库，页面确认启用）").sampleInput("7").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("8").label("红线越权测试").description("故意调用 erp_write(FIN_PAYMENT)，验证 ai-gateway 返回 403 FORBIDDEN").sampleInput("8").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("9").label("项目搜索").description("调用 erp_query(PROJECT) 检索当前启用项目列表").sampleInput("9").build(),
            AiPlaygroundMenuRespVO.MenuCommand.builder()
                    .code("12").label("操作手册").description("调用 erp_schema 查看全部可读写资源目录与字段白名单").sampleInput("12").build()
    );

    private static final List<AiPlaygroundMenuRespVO.ImageFlow> DEFAULT_IMAGE_FLOWS = List.of(
            AiPlaygroundMenuRespVO.ImageFlow.builder()
                    .fileName("checkin_daily.png").label("日常打卡（不识图）")
                    .description("查候选工人并直传原图挂接 WORK_LOG，严禁视觉算人头").build(),
            AiPlaygroundMenuRespVO.ImageFlow.builder()
                    .fileName("checkin_laowang.png").label("打卡消歧+记忆沉淀")
                    .description("读记忆 -> 查老王 -> 追问确认后提交打卡并写入 .md 记忆").build(),
            AiPlaygroundMenuRespVO.ImageFlow.builder()
                    .fileName("reimburse_ok.png").label("报销截图建草稿")
                    .description("校验截图金额后创建待审批报销草稿并挂载凭证").build(),
            AiPlaygroundMenuRespVO.ImageFlow.builder()
                    .fileName("reimburse_mismatch.png").label("报销金额不一致拦截")
                    .description("演示口述 500 vs 截图 328.50 触发 NEED_CONFIRM 二次确认").build(),
            AiPlaygroundMenuRespVO.ImageFlow.builder()
                    .fileName("purchase_ok.png").label("采购下单生成待入库单")
                    .description("BigDecimal 核算下单 -> 生成待入库单(status=10) -> 采购入库页面审核").build(),
            AiPlaygroundMenuRespVO.ImageFlow.builder()
                    .fileName("purchase_diff.png").label("采购算术偏差拦截")
                    .description("故意触发金额偏差 >0.01 元，验证 VALIDATION_ERROR 拦截").build()
    );

    private final ErpAiModelConfigService modelConfigService;
    private final ModelCryptoService modelCryptoService;
    private final ToolCallbackProvider toolCallbackProvider;
    private final ErpResourceCatalog resourceCatalog;
    private final AiProviderClient aiProviderClient;
    private final McpGatewayIdentityExecutor gatewayIdentityExecutor;
    private final AiUploadImageStager uploadImageStager;
    private final ObjectMapper objectMapper;

    @Override
    public AiPlaygroundMenuRespVO getMenuInfo() {
        String activeModelName = null;
        String activeProvider = null;
        boolean modelReady = false;
        try {
            ErpAiModelConfigDO active = modelConfigService.getActiveDefaultModelConfig();
            activeModelName = StrUtil.blankToDefault(active.getName(), active.getModelId());
            activeProvider = active.getProvider();
            modelReady = true;
        } catch (ServiceException ignored) {
            modelReady = false;
        }

        List<String> registeredTools = new ArrayList<>();
        for (ToolCallback callback : toolCallbackProvider.getToolCallbacks()) {
            if (callback != null && callback.getToolDefinition() != null) {
                registeredTools.add(callback.getToolDefinition().name());
            }
        }
        Collections.sort(registeredTools);

        return AiPlaygroundMenuRespVO.builder()
                .activeModelName(activeModelName)
                .activeProvider(activeProvider)
                .modelReady(modelReady)
                .commands(DEFAULT_COMMANDS)
                .imageFlows(DEFAULT_IMAGE_FLOWS)
                .registeredTools(registeredTools)
                .build();
    }

    @Override
    public AiPlaygroundChatRespVO chat(String message, List<MultipartFile> files, String historyJson, Long projectId) {
        List<MultipartFile> validFiles = filterNonEmptyFiles(files);
        if (StrUtil.isBlank(message) && validFiles.isEmpty()) {
            throw new IllegalArgumentException("消息内容与图片不能同时为空");
        }

        ErpAiModelConfigDO config = modelConfigService.getActiveDefaultModelConfig();
        String apiKey = StrUtil.isNotBlank(config.getApiKeyEncrypted())
                ? modelCryptoService.decrypt(config.getApiKeyEncrypted())
                : "";
        String modelDisplayName = StrUtil.blankToDefault(config.getName(), config.getModelId());

        // 1. 保存随消息上传的测试图片至白名单本地目录并上传文件服务
        List<StagedUploadImage> stagedImages = uploadImageStager.stage(validFiles, "ai-playground");
        List<AiPlaygroundChatRespVO.UploadedMedia> uploadedMedia = stagedImages.stream()
                .map(img -> AiPlaygroundChatRespVO.UploadedMedia.builder()
                        .fileName(img.fileName())
                        .localPath(img.localPath())
                        .fileUrl(img.fileUrl())
                        .build())
                .toList();

        // 2. 构建/整理精简对话历史（不保留 Base64，避免多轮膨胀）
        List<Map<String, Object>> history = parseAndTrimHistory(historyJson);
        ensureSystemPrompt(history, projectId);

        String userText = buildUserTurnText(message, stagedImages);
        history.add(buildSimpleMessage("user", userText));

        // 3. 准备 ToolCallback 映射与 OpenAI tools schema
        Map<String, ToolCallback> callbackMap = buildToolCallbackMap();
        List<Map<String, Object>> openAiTools = buildOpenAiToolSchemas(callbackMap.values());
        String primaryFilename = !stagedImages.isEmpty() ? stagedImages.get(0).fileName() : null;

        // 4. 运行最多 MAX_TOOL_ROUNDS 轮工具调用循环
        List<AiPlaygroundChatRespVO.ToolTrace> toolTraces = new ArrayList<>();
        String finalReply = "";
        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            List<Map<String, Object>> outboundMessages = buildOutboundMessages(history, stagedImages);
            AiProviderResponse turn = aiProviderClient.chat(
                    AiProviderRequest.forChat(config, apiKey, outboundMessages, openAiTools, primaryFilename));

            if (CollUtil.isEmpty(turn.toolCalls())) {
                finalReply = StrUtil.blankToDefault(turn.content(), "");
                history.add(buildSimpleMessage("assistant", finalReply));
                break;
            }

            Map<String, Object> assistantToolMsg = new LinkedHashMap<>();
            assistantToolMsg.put("role", "assistant");
            assistantToolMsg.put("content", turn.content());
            assistantToolMsg.put("tool_calls", turn.toolCalls());
            history.add(assistantToolMsg);

            for (Map<String, Object> tc : turn.toolCalls()) {
                ToolExecutionOutcome outcome = executeToolCall(tc, callbackMap);
                toolTraces.add(outcome.trace());

                Map<String, Object> toolResultMsg = new LinkedHashMap<>();
                toolResultMsg.put("role", "tool");
                toolResultMsg.put("tool_call_id", outcome.toolCallId());
                toolResultMsg.put("content", outcome.rawResultJson());
                history.add(toolResultMsg);
            }

            if (round == MAX_TOOL_ROUNDS - 1) {
                finalReply = "已达到单轮最大工具调用步数（" + MAX_TOOL_ROUNDS + " 步），请查看工具执行轨迹。";
                history.add(buildSimpleMessage("assistant", finalReply));
            }
        }

        List<Map<String, Object>> trimmedReturnedHistory = trimHistoryToMax(history);
        return AiPlaygroundChatRespVO.builder()
                .reply(finalReply)
                .modelName(modelDisplayName)
                .provider(config.getProvider())
                .uploadedImages(uploadedMedia)
                .toolTraces(toolTraces)
                .messages(trimmedReturnedHistory)
                .build();
    }

    private ToolExecutionOutcome executeToolCall(Map<String, Object> tc, Map<String, ToolCallback> callbackMap) {
        String callId = String.valueOf(tc.getOrDefault("id", "call_" + UUID.randomUUID().toString().substring(0, 8)));
        @SuppressWarnings("unchecked")
        Map<String, Object> fn = tc.get("function") instanceof Map<?, ?> m ? (Map<String, Object>) m : Collections.emptyMap();
        String toolName = fn.get("name") != null ? String.valueOf(fn.get("name")) : "";
        String argumentsJson = fn.get("arguments") != null ? String.valueOf(fn.get("arguments")) : "{}";

        ToolCallback callback = callbackMap.get(toolName);
        long startNanos = System.nanoTime();
        String status;
        String summary;
        String bizType = null;
        Long bizId = null;
        String bizNo = null;
        List<String> warnings = Collections.emptyList();
        Object rawResultObj;
        String rawResultJson;

        if (callback == null) {
            status = "ERROR";
            summary = "未找到已注册的 MCP 工具：" + toolName;
            Map<String, Object> errMap = Map.of("status", status, "summary", summary);
            rawResultObj = errMap;
            rawResultJson = writeJsonSafe(errMap);
        } else {
            try {
                rawResultJson = gatewayIdentityExecutor.executeAsGateway(() -> callback.call(argumentsJson));
                rawResultObj = parseJsonObjectOrString(rawResultJson);
                if (rawResultObj instanceof Map<?, ?> parsedMap) {
                    status = parsedMap.get("status") != null ? String.valueOf(parsedMap.get("status")) : "OK";
                    summary = parsedMap.get("summary") != null ? String.valueOf(parsedMap.get("summary")) : "";
                    if (parsedMap.get("bizRef") instanceof Map<?, ?> ref) {
                        bizType = ref.get("bizType") != null ? String.valueOf(ref.get("bizType")) : null;
                        if (ref.get("bizId") instanceof Number num) {
                            bizId = num.longValue();
                        }
                        bizNo = ref.get("bizNo") != null ? String.valueOf(ref.get("bizNo")) : null;
                    }
                    if (parsedMap.get("warnings") instanceof List<?> warnList) {
                        warnings = warnList.stream().filter(Objects::nonNull).map(String::valueOf).toList();
                    }
                } else {
                    status = "OK";
                    summary = StrUtil.maxLength(String.valueOf(rawResultJson), 300);
                }
            } catch (Throwable ex) {
                AccessDeniedException denied = findCause(ex, AccessDeniedException.class);
                if (denied != null) {
                    status = "FORBIDDEN";
                    summary = "权限不足（ai-gateway 已被安全红线拦截）：" + StrUtil.blankToDefault(denied.getMessage(), "Access Denied");
                } else {
                    ServiceException svcEx = findCause(ex, ServiceException.class);
                    status = svcEx != null ? "VALIDATION_ERROR" : "ERROR";
                    summary = StrUtil.blankToDefault(ExceptionUtil.getRootCauseMessage(ex), ex.getClass().getSimpleName());
                }
                Map<String, Object> errMap = new LinkedHashMap<>();
                errMap.put("status", status);
                errMap.put("summary", summary);
                rawResultObj = errMap;
                rawResultJson = writeJsonSafe(errMap);
            }
        }

        int durationMs = (int) Math.max(1L, Math.min(Integer.MAX_VALUE, (System.nanoTime() - startNanos) / 1_000_000L));
        AiPlaygroundChatRespVO.ToolTrace trace = AiPlaygroundChatRespVO.ToolTrace.builder()
                .toolName(toolName)
                .argumentsJson(argumentsJson)
                .status(status)
                .summary(summary)
                .bizType(bizType)
                .bizId(bizId)
                .bizNo(bizNo)
                .warnings(warnings)
                .durationMs(durationMs)
                .rawResult(rawResultObj)
                .build();
        return new ToolExecutionOutcome(callId, rawResultJson, trace);
    }

    private <T extends Throwable> T findCause(Throwable ex, Class<T> targetType) {
        Throwable cursor = ex;
        int depth = 0;
        while (cursor != null && depth < 12) {
            if (targetType.isInstance(cursor)) {
                return targetType.cast(cursor);
            }
            cursor = cursor.getCause();
            depth++;
        }
        return null;
    }

    private List<MultipartFile> filterNonEmptyFiles(List<MultipartFile> files) {
        if (CollUtil.isEmpty(files)) {
            return Collections.emptyList();
        }
        return files.stream().filter(f -> f != null && !f.isEmpty()).toList();
    }

    private List<Map<String, Object>> parseAndTrimHistory(String historyJson) {
        if (StrUtil.isBlank(historyJson)) {
            return new ArrayList<>();
        }
        try {
            List<Map<String, Object>> parsed = objectMapper.readValue(historyJson, new TypeReference<>() {});
            if (parsed == null) {
                return new ArrayList<>();
            }
            return trimHistoryToMax(new ArrayList<>(parsed));
        } catch (IOException ex) {
            log.warn("[parseAndTrimHistory] 历史消息 JSON 解析失败，将开启新会话: {}", ex.getMessage());
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> trimHistoryToMax(List<Map<String, Object>> history) {
        if (history.size() <= MAX_HISTORY_MESSAGES) {
            return history;
        }
        List<Map<String, Object>> trimmed = new ArrayList<>(MAX_HISTORY_MESSAGES);
        if (!history.isEmpty() && "system".equals(history.get(0).get("role"))) {
            trimmed.add(history.get(0));
            int fromIndex = Math.max(1, history.size() - (MAX_HISTORY_MESSAGES - 1));
            trimmed.addAll(history.subList(fromIndex, history.size()));
            return trimmed;
        }
        int fromIndex = history.size() - MAX_HISTORY_MESSAGES;
        return new ArrayList<>(history.subList(fromIndex, history.size()));
    }

    private void ensureSystemPrompt(List<Map<String, Object>> history, Long projectId) {
        String projectHint = projectId != null ? "默认项目ID为 " + projectId + "（projectId=" + projectId + "）。" : "若未指定项目ID，可先按 projectId=2 或查询项目列表确认。";
        String catalogIndex = resourceCatalog != null ? "\n\n" + resourceCatalog.renderIndexMarkdown() : "";
        String sysPrompt = "你是工程施工 ERP 本地 AI 助手，运行在链路测试台中。系统仅暴露 3 个 MCP 工具：`erp_schema`（查阅资源操作手册与字段白名单）、`erp_query`（统一只读查询）、`erp_write`（统一直接写入单条或批量记录）。"
                + "请先按需调用 `erp_schema` 查看目标资源可写字段再执行写入；"
                + "每次 `erp_write` 必须提供唯一 `idempotencyKey`，超时重试复用原键与相同参数，修改参数或新建业务换新键；"
                + "主数据新建默认停用、业务单据默认草稿/待审批（采购入库停在待审核入库 status=10），均由人工在页面二次确认；"
                + "收到打卡合照时严禁视觉识别人头，直接传递本地图片路径给 `erp_write(WORK_LOG)`；"
                + "报销金额与截图金额不一致需等待用户明确回复确认后再提交。用户输入 0 可展示快捷测试菜单。"
                + projectHint
                + catalogIndex;
        Map<String, Object> sysMsg = buildSimpleMessage("system", sysPrompt);
        if (!history.isEmpty() && "system".equals(history.get(0).get("role"))) {
            history.set(0, sysMsg);
        } else {
            history.add(0, sysMsg);
        }
    }

    private String buildUserTurnText(String rawMessage, List<StagedUploadImage> stagedImages) {
        StringBuilder sb = new StringBuilder();
        if (StrUtil.isNotBlank(rawMessage)) {
            sb.append(rawMessage.trim());
        } else if (!stagedImages.isEmpty()) {
            sb.append("请按该图片对应默认流程处理。");
        }
        for (StagedUploadImage img : stagedImages) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append("[本地图片路径: ").append(img.localPath()).append("]");
        }
        return sb.toString();
    }

    private Map<String, Object> buildSimpleMessage(String role, String content) {
        Map<String, Object> msg = new LinkedHashMap<>();
        msg.put("role", role);
        msg.put("content", content);
        return msg;
    }

    private Map<String, ToolCallback> buildToolCallbackMap() {
        Map<String, ToolCallback> map = new LinkedHashMap<>();
        for (ToolCallback callback : toolCallbackProvider.getToolCallbacks()) {
            if (callback != null && callback.getToolDefinition() != null) {
                map.put(callback.getToolDefinition().name(), callback);
            }
        }
        return map;
    }

    private List<Map<String, Object>> buildOpenAiToolSchemas(Collection<ToolCallback> callbacks) {
        List<Map<String, Object>> list = new ArrayList<>(callbacks.size());
        for (ToolCallback callback : callbacks) {
            ToolDefinition def = callback.getToolDefinition();
            Map<String, Object> fn = new LinkedHashMap<>();
            fn.put("name", def.name());
            fn.put("description", StrUtil.nullToEmpty(def.description()));
            fn.put("parameters", parseSchemaMap(def.inputSchema()));
            list.add(Map.of("type", "function", "function", fn));
        }
        return list;
    }

    private Map<String, Object> parseSchemaMap(String inputSchema) {
        if (StrUtil.isBlank(inputSchema)) {
            return Map.of("type", "object", "properties", Collections.emptyMap());
        }
        try {
            Map<String, Object> map = objectMapper.readValue(inputSchema, new TypeReference<>() {});
            return map != null ? map : Map.of("type", "object", "properties", Collections.emptyMap());
        } catch (IOException ex) {
            return Map.of("type", "object", "properties", Collections.emptyMap());
        }
    }

    private List<Map<String, Object>> buildOutboundMessages(List<Map<String, Object>> history, List<StagedUploadImage> stagedImages) {
        List<Map<String, Object>> copy = new ArrayList<>(history.size());
        for (Map<String, Object> msg : history) {
            copy.add(new LinkedHashMap<>(msg));
        }
        if (CollUtil.isEmpty(stagedImages)) {
            return copy;
        }
        // 仅向本轮最后一条 user 消息附带图片内容，避免历史冗余 Base64
        for (int i = copy.size() - 1; i >= 0; i--) {
            if ("user".equals(copy.get(i).get("role"))) {
                Object rawContent = copy.get(i).get("content");
                String text = rawContent != null ? String.valueOf(rawContent) : "";
                List<Map<String, Object>> parts = new ArrayList<>();
                parts.add(Map.of("type", "text", "text", text));
                for (StagedUploadImage img : stagedImages) {
                    parts.add(Map.of(
                            "type", "image_url",
                            "image_url", Map.of("url", "data:" + img.mimeType() + ";base64," + img.base64())
                    ));
                }
                copy.get(i).put("content", parts);
                break;
            }
        }
        return copy;
    }

    private Object parseJsonObjectOrString(String raw) {
        if (StrUtil.isBlank(raw)) {
            return "";
        }
        try {
            return objectMapper.readValue(raw, Object.class);
        } catch (IOException ex) {
            return raw;
        }
    }

    private String writeJsonSafe(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (IOException ex) {
            return String.valueOf(value);
        }
    }

    private record ToolExecutionOutcome(String toolCallId, String rawResultJson, AiPlaygroundChatRespVO.ToolTrace trace) {
    }

}
