package cn.iocoder.yudao.module.mcp.service.model;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigPageReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigSaveReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigTestRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelFetchReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelFetchRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.dal.mysql.model.ErpAiModelConfigMapper;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import cn.iocoder.yudao.module.mcp.enums.AiModelPurposeEnum;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_MODEL_CONFIG_NAME_EXISTS;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_MODEL_CONFIG_NOT_EXISTS;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_MODEL_TEST_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_VISION_MODEL_NOT_CONFIGURED;

/**
 * ERP AI 模型配置 Service 实现类
 */
@Service
@Validated
@Slf4j
@RequiredArgsConstructor
public class ErpAiModelConfigServiceImpl implements ErpAiModelConfigService {

    private static final String TEST_UNTESTED = "UNTESTED";
    private static final String TEST_SUCCESS = "SUCCESS";
    private static final String TEST_FAILED = "FAILED";

    private final ErpAiModelConfigMapper modelConfigMapper;
    private final ModelCryptoService modelCryptoService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createModelConfig(AiModelConfigSaveReqVO reqVO) {
        String provider = normalizeProvider(reqVO.getProvider());
        String purpose = normalizePurpose(reqVO.getPurpose());
        validateNameUnique(null, reqVO.getName());

        ErpAiModelConfigDO entity = BeanUtils.toBean(reqVO, ErpAiModelConfigDO.class);
        entity.setProvider(provider);
        entity.setPurpose(purpose);
        entity.setBaseUrl(StrUtil.removeSuffix(reqVO.getBaseUrl().trim(), "/"));
        if (StrUtil.isNotBlank(reqVO.getApiKey()) && !modelCryptoService.isMaskedOrBlank(reqVO.getApiKey())) {
            entity.setApiKeyEncrypted(modelCryptoService.encrypt(reqVO.getApiKey()));
            entity.setApiKeyMasked(modelCryptoService.maskKey(reqVO.getApiKey()));
        } else {
            entity.setApiKeyEncrypted("");
            entity.setApiKeyMasked("");
        }
        applyDefaults(entity);

        if (Boolean.TRUE.equals(entity.getIsDefault())) {
            modelConfigMapper.clearAllDefaults();
        }
        modelConfigMapper.insert(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateModelConfig(AiModelConfigSaveReqVO reqVO) {
        ErpAiModelConfigDO existing = validateModelConfigExists(reqVO.getId());
        String provider = normalizeProvider(reqVO.getProvider());
        String purpose = StrUtil.isNotBlank(reqVO.getPurpose())
                ? normalizePurpose(reqVO.getPurpose())
                : StrUtil.blankToDefault(existing.getPurpose(), AiModelPurposeEnum.GENERAL.getCode());
        validateNameUnique(reqVO.getId(), reqVO.getName());

        ErpAiModelConfigDO updateObj = BeanUtils.toBean(reqVO, ErpAiModelConfigDO.class);
        updateObj.setProvider(provider);
        updateObj.setPurpose(purpose);
        updateObj.setBaseUrl(StrUtil.removeSuffix(reqVO.getBaseUrl().trim(), "/"));
        updateObj.setContextWindow(normalizeContextWindow(reqVO.getContextWindow(), existing.getContextWindow()));
        updateObj.setReasoningEffort(normalizeReasoningEffort(reqVO.getReasoningEffort(), existing.getReasoningEffort()));

        // 编辑时若传入空或包含 **** 脱敏占位符，保留原密文不变
        if (modelCryptoService.isMaskedOrBlank(reqVO.getApiKey())) {
            updateObj.setApiKeyEncrypted(existing.getApiKeyEncrypted());
            updateObj.setApiKeyMasked(existing.getApiKeyMasked());
        } else {
            updateObj.setApiKeyEncrypted(modelCryptoService.encrypt(reqVO.getApiKey()));
            updateObj.setApiKeyMasked(modelCryptoService.maskKey(reqVO.getApiKey()));
        }

        if (Boolean.TRUE.equals(updateObj.getIsDefault())) {
            modelConfigMapper.clearAllDefaults();
        }
        modelConfigMapper.updateById(updateObj);
    }

    @Override
    public void deleteModelConfig(Long id) {
        validateModelConfigExists(id);
        modelConfigMapper.deleteById(id);
    }

    @Override
    public ErpAiModelConfigDO getModelConfig(Long id) {
        return validateModelConfigExists(id);
    }

    @Override
    public PageResult<ErpAiModelConfigDO> getModelConfigPage(AiModelConfigPageReqVO pageReqVO) {
        return modelConfigMapper.selectPage(pageReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setDefaultModelConfig(Long id) {
        validateModelConfigExists(id);
        modelConfigMapper.clearAllDefaults();
        modelConfigMapper.updateById(ErpAiModelConfigDO.builder()
                .id(id)
                .isDefault(true)
                .build());
    }

    @Override
    public AiModelConfigTestRespVO testConnection(Long id) {
        ErpAiModelConfigDO config = validateModelConfigExists(id);
        String rawApiKey = StrUtil.isNotBlank(config.getApiKeyEncrypted())
                ? modelCryptoService.decrypt(config.getApiKeyEncrypted())
                : "";

        long startNanos = System.nanoTime();
        LocalDateTime testTime = LocalDateTime.now();
        boolean success;
        String message;

        try {
            String responsePreview = executeProbeRequest(config, rawApiKey);
            success = true;
            message = StrUtil.maxLength("连通成功" + (StrUtil.isNotBlank(responsePreview) ? "：" + responsePreview : ""), 480);
        } catch (Exception ex) {
            success = false;
            message = StrUtil.maxLength("连通失败：" + StrUtil.blankToDefault(ex.getMessage(), ex.getClass().getSimpleName()), 480);
            log.warn("[testConnection][modelConfigId={}, provider={}, modelId={}] 探测失败: {}",
                    id, config.getProvider(), config.getModelId(), message);
        }

        long latencyMs = Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
        String testStatus = success ? TEST_SUCCESS : TEST_FAILED;
        modelConfigMapper.updateById(ErpAiModelConfigDO.builder()
                .id(id)
                .lastTestStatus(testStatus)
                .lastTestTime(testTime)
                .lastTestMessage(message)
                .build());

        return AiModelConfigTestRespVO.builder()
                .success(success)
                .status(testStatus)
                .message(message)
                .latencyMs(latencyMs)
                .testTime(testTime)
                .build();
    }

    @Override
    public ErpAiModelConfigDO getActiveDefaultModelConfig() {
        ErpAiModelConfigDO config = modelConfigMapper.selectActiveDefault();
        if (config != null) {
            return config;
        }
        config = modelConfigMapper.selectLatestActive();
        if (config != null) {
            return config;
        }
        throw exception(AI_VISION_MODEL_NOT_CONFIGURED);
    }

    @Override
    public ErpAiModelConfigDO getActiveVisionModelConfig() {
        return getActiveDefaultModelConfig();
    }

    @Override
    public AiModelFetchRespVO fetchRemoteModels(AiModelFetchReqVO reqVO) {
        String apiKey = resolveFetchApiKey(reqVO);
        String baseUrl = normalizeBaseUrlForModels(reqVO.getBaseUrl());
        String primaryUrl = baseUrl.endsWith("/models") ? baseUrl : baseUrl + "/models";
        String provider = normalizeProvider(StrUtil.blankToDefault(reqVO.getProvider(), AiModelProviderEnum.OPENAI_COMPAT.getCode()));

        String resolvedUrl = primaryUrl;
        String rawBody;
        try {
            rawBody = doFetchModelsJson(primaryUrl, apiKey);
        } catch (HttpClientErrorException.NotFound notFound) {
            if (!baseUrl.endsWith("/v1") && !baseUrl.endsWith("/models")) {
                String fallbackUrl = baseUrl + "/v1/models";
                try {
                    rawBody = doFetchModelsJson(fallbackUrl, apiKey);
                    resolvedUrl = fallbackUrl;
                } catch (Exception ex) {
                    throw exception(AI_MODEL_TEST_FAILED, StrUtil.blankToDefault(ex.getMessage(), ex.getClass().getSimpleName()));
                }
            } else {
                throw exception(AI_MODEL_TEST_FAILED, StrUtil.blankToDefault(notFound.getMessage(), "404 Not Found"));
            }
        } catch (Exception ex) {
            throw exception(AI_MODEL_TEST_FAILED, StrUtil.blankToDefault(ex.getMessage(), ex.getClass().getSimpleName()));
        }

        List<AiModelFetchRespVO.ModelOption> options = parseAndEnrichModels(rawBody, provider);
        return AiModelFetchRespVO.builder()
                .resolvedModelsUrl(resolvedUrl)
                .total(options.size())
                .models(options)
                .build();
    }

    protected String doFetchModelsJson(String modelsUrl, String apiKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(15_000);
        RestClient client = RestClient.builder().requestFactory(requestFactory).build();
        RestClient.RequestHeadersSpec<?> spec = client.get().uri(modelsUrl)
                .accept(MediaType.APPLICATION_JSON);
        if (StrUtil.isNotBlank(apiKey)) {
            spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        }
        return spec.retrieve().body(String.class);
    }

    private String resolveFetchApiKey(AiModelFetchReqVO reqVO) {
        if (!modelCryptoService.isMaskedOrBlank(reqVO.getApiKey())) {
            return reqVO.getApiKey().trim();
        }
        if (reqVO.getId() != null) {
            ErpAiModelConfigDO existing = validateModelConfigExists(reqVO.getId());
            if (StrUtil.isNotBlank(existing.getApiKeyEncrypted())) {
                return modelCryptoService.decrypt(existing.getApiKeyEncrypted());
            }
        }
        return "";
    }

    private String normalizeBaseUrlForModels(String rawBaseUrl) {
        String url = StrUtil.removeSuffix(StrUtil.blankToDefault(rawBaseUrl, "").trim(), "/");
        if (url.endsWith("/chat/completions")) {
            url = StrUtil.removeSuffix(url, "/chat/completions");
        }
        return url;
    }

    List<AiModelFetchRespVO.ModelOption> parseAndEnrichModels(String rawBody, String provider) {
        if (StrUtil.isBlank(rawBody)) {
            return Collections.emptyList();
        }
        try {
            JsonNode root = JsonUtils.getObjectMapper().readTree(rawBody);
            JsonNode listNode = root.isArray() ? root : root.path("data");
            if (!listNode.isArray()) {
                return Collections.emptyList();
            }
            Map<String, AiModelFetchRespVO.ModelOption> unique = new LinkedHashMap<>();
            for (JsonNode item : listNode) {
                String modelId = item.path("id").asText("").trim();
                if (StrUtil.isBlank(modelId)) {
                    continue;
                }
                String ownedBy = item.path("owned_by").asText("");
                AiModelFetchRespVO.ModelOption option = buildModelOption(modelId, ownedBy, item, provider);
                unique.putIfAbsent(modelId, option);
            }
            return new ArrayList<>(unique.values());
        } catch (Exception ex) {
            throw exception(AI_MODEL_TEST_FAILED, "解析 /models 响应失败：" + ex.getMessage());
        }
    }

    private AiModelFetchRespVO.ModelOption buildModelOption(String modelId, String ownedBy, JsonNode node, String provider) {
        Integer remoteContext = extractRemoteContextWindow(node);
        Boolean remoteThinking = extractRemoteThinkingSupport(node);
        String remoteEffort = extractRemoteReasoningEffort(node);

        ModelSpecInference inferred = inferModelSpec(modelId, provider);
        int effectiveContext = remoteContext != null ? remoteContext : inferred.contextWindow();
        boolean supportsThinking = remoteThinking != null ? remoteThinking : inferred.supportsThinking();
        String recommendedEffort;
        if (remoteEffort != null) {
            recommendedEffort = remoteEffort;
        } else if (supportsThinking) {
            recommendedEffort = "NONE".equals(inferred.recommendedEffort()) ? "MEDIUM" : inferred.recommendedEffort();
        } else {
            recommendedEffort = "NONE";
        }
        String source = (remoteContext != null || remoteThinking != null || remoteEffort != null)
                ? "REMOTE" : "INFERRED";

        return AiModelFetchRespVO.ModelOption.builder()
                .modelId(modelId)
                .ownedBy(ownedBy)
                .contextWindow(effectiveContext)
                .supportsThinking(supportsThinking)
                .recommendedReasoningEffort(recommendedEffort)
                .metadataSource(source)
                .build();
    }

    private Integer extractRemoteContextWindow(JsonNode node) {
        int[] candidates = {
                node.path("context_length").asInt(-1),
                node.path("context_window").asInt(-1),
                node.path("max_context_length").asInt(-1),
                node.path("max_model_len").asInt(-1),
                node.path("input_token_limit").asInt(-1),
                node.path("limits").path("context").asInt(-1),
                node.path("architecture").path("context_length").asInt(-1),
                node.path("top_provider").path("context_length").asInt(-1)
        };
        for (int v : candidates) {
            if (v >= 1024 && v <= 4_000_000) {
                return v;
            }
        }
        return null;
    }

    private Boolean extractRemoteThinkingSupport(JsonNode node) {
        if (node.path("capabilities").path("reasoning").isBoolean()) {
            return node.path("capabilities").path("reasoning").asBoolean();
        }
        if (node.path("reasoning").isBoolean()) {
            return node.path("reasoning").asBoolean();
        }
        JsonNode supportedParams = node.path("supported_parameters");
        if (supportedParams.isArray()) {
            for (JsonNode p : supportedParams) {
                String val = p.asText("").toLowerCase(Locale.ROOT);
                if ("reasoning".equals(val) || "include_reasoning".equals(val) || "reasoning_effort".equals(val)) {
                    return true;
                }
            }
        }
        return null;
    }

    private String extractRemoteReasoningEffort(JsonNode node) {
        String raw = node.path("default_reasoning_effort").asText("");
        if (StrUtil.isBlank(raw)) {
            raw = node.path("reasoning_effort").asText("");
        }
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        return normalizeReasoningEffort(raw, "NONE");
    }

    private ModelSpecInference inferModelSpec(String modelId, String provider) {
        String lower = modelId.toLowerCase(Locale.ROOT);
        if (lower.contains("deepseek-reasoner") || lower.contains("deepseek-r1")) {
            return new ModelSpecInference(131072, true, "MEDIUM");
        }
        if (lower.contains("deepseek")) {
            return new ModelSpecInference(131072, false, "NONE");
        }
        if (lower.startsWith("gpt-5") || lower.matches("^(?:o1|o3|o4)(?:$|[-_].*)")) {
            return new ModelSpecInference(200000, true, "MEDIUM");
        }
        if (lower.startsWith("gpt-4.1")) {
            return new ModelSpecInference(1047576, false, "NONE");
        }
        if (lower.startsWith("gpt-4o")) {
            return new ModelSpecInference(128000, false, "NONE");
        }
        if (lower.startsWith("qwen3") || lower.contains("qwq")) {
            return new ModelSpecInference(131072, true, "MEDIUM");
        }
        if (lower.contains("qwen")) {
            return new ModelSpecInference(131072, false, "NONE");
        }
        if (lower.contains("claude-3.7") || lower.contains("claude-4") || lower.contains("claude-sonnet-4") || lower.contains("claude-opus-4")) {
            return new ModelSpecInference(200000, true, "MEDIUM");
        }
        if (lower.contains("gemini-2.5") || lower.contains("gemini-3")) {
            return new ModelSpecInference(1048576, true, "MEDIUM");
        }
        if (lower.contains("glm-4.5") || lower.contains("glm-z1") || lower.contains("kimi-k2-thinking")) {
            return new ModelSpecInference(131072, true, "MEDIUM");
        }
        if (lower.contains("reasoner") || lower.contains("thinking") || lower.contains("-r1")) {
            return new ModelSpecInference(65536, true, "MEDIUM");
        }
        if ("DEEPSEEK".equalsIgnoreCase(provider)) {
            return new ModelSpecInference(131072, false, "NONE");
        }
        return new ModelSpecInference(32768, false, "NONE");
    }

    private record ModelSpecInference(int contextWindow, boolean supportsThinking, String recommendedEffort) {
    }

    private String executeProbeRequest(ErpAiModelConfigDO config, String apiKey) {
        int timeoutMs = (config.getTimeoutSeconds() != null && config.getTimeoutSeconds() > 0
                ? Math.min(config.getTimeoutSeconds(), 30) : 15) * 1000;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeoutMs);
        requestFactory.setReadTimeout(timeoutMs);
        RestClient client = RestClient.builder().requestFactory(requestFactory).build();

        String baseUrl = StrUtil.removeSuffix(config.getBaseUrl().trim(), "/");
        AiModelProviderEnum provider = AiModelProviderEnum.of(config.getProvider());
        if (provider == null) {
            provider = AiModelProviderEnum.OPENAI_COMPAT;
        }

        return switch (provider) {
            case OPENAI_COMPAT, DEEPSEEK -> {
                String url = baseUrl.endsWith("/chat/completions") ? baseUrl : baseUrl + "/chat/completions";
                Map<String, Object> body = Map.of(
                        "model", config.getModelId(),
                        "messages", List.of(Map.of("role", "user", "content", "ping")),
                        "max_tokens", 5,
                        "temperature", 0
                );
                RestClient.RequestBodySpec spec = client.post().uri(url)
                        .contentType(MediaType.APPLICATION_JSON);
                if (StrUtil.isNotBlank(apiKey)) {
                    spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
                }
                yield spec.body(body).retrieve().body(String.class);
            }
            case GEMINI -> {
                String url = baseUrl + "/models/" + config.getModelId() + ":generateContent?key=" + apiKey;
                Map<String, Object> body = Map.of(
                        "contents", List.of(Map.of("parts", List.of(Map.of("text", "ping")))),
                        "generationConfig", Map.of("maxOutputTokens", 5, "temperature", 0)
                );
                yield client.post().uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(String.class);
            }
            case ANTHROPIC -> {
                String url = baseUrl.endsWith("/messages") ? baseUrl : baseUrl + "/v1/messages";
                Map<String, Object> body = Map.of(
                        "model", config.getModelId(),
                        "max_tokens", 5,
                        "messages", List.of(Map.of("role", "user", "content", "ping"))
                );
                yield client.post().uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("x-api-key", apiKey)
                        .header("anthropic-version", "2023-06-01")
                        .body(body)
                        .retrieve()
                        .body(String.class);
            }
            case OLLAMA -> {
                String url = baseUrl.endsWith("/api/chat") ? baseUrl : baseUrl + "/api/chat";
                Map<String, Object> body = Map.of(
                        "model", config.getModelId(),
                        "stream", false,
                        "messages", List.of(Map.of("role", "user", "content", "ping"))
                );
                yield client.post().uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(String.class);
            }
        };
    }

    private ErpAiModelConfigDO validateModelConfigExists(Long id) {
        ErpAiModelConfigDO config = modelConfigMapper.selectById(id);
        if (config == null) {
            throw exception(AI_MODEL_CONFIG_NOT_EXISTS);
        }
        return config;
    }

    private void validateNameUnique(Long id, String name) {
        ErpAiModelConfigDO existing = modelConfigMapper.selectByName(name.trim());
        if (existing != null && !Objects.equals(existing.getId(), id)) {
            throw exception(AI_MODEL_CONFIG_NAME_EXISTS, name);
        }
    }

    private String normalizeProvider(String provider) {
        AiModelProviderEnum parsed = AiModelProviderEnum.of(provider);
        return parsed != null ? parsed.getCode() : provider.trim().toUpperCase();
    }

    private String normalizePurpose(String purpose) {
        if (StrUtil.isBlank(purpose)) {
            return AiModelPurposeEnum.GENERAL.getCode();
        }
        AiModelPurposeEnum parsed = AiModelPurposeEnum.of(purpose);
        return parsed != null ? parsed.getCode() : purpose.trim().toUpperCase();
    }

    private void applyDefaults(ErpAiModelConfigDO entity) {
        entity.setContextWindow(normalizeContextWindow(entity.getContextWindow(), 32768));
        entity.setReasoningEffort(normalizeReasoningEffort(entity.getReasoningEffort(), "NONE"));
        if (entity.getTemperature() == null) {
            entity.setTemperature(new BigDecimal("0.10"));
        }
        if (entity.getTimeoutSeconds() == null) {
            entity.setTimeoutSeconds(60);
        }
        if (entity.getMaxRetries() == null) {
            entity.setMaxRetries(1);
        }
        if (entity.getIsDefault() == null) {
            entity.setIsDefault(false);
        }
        if (entity.getStatus() == null) {
            entity.setStatus(CommonStatusEnum.ENABLE.getStatus());
        }
        if (StrUtil.isBlank(entity.getLastTestStatus())) {
            entity.setLastTestStatus(TEST_UNTESTED);
        }
    }

    private Integer normalizeContextWindow(Integer value, Integer fallback) {
        int resolved = value != null ? value : (fallback != null ? fallback : 32768);
        return Math.max(1024, Math.min(4_000_000, resolved));
    }

    private String normalizeReasoningEffort(String effort, String fallback) {
        String candidate = StrUtil.isNotBlank(effort) ? effort.trim().toUpperCase(Locale.ROOT)
                : StrUtil.blankToDefault(fallback, "NONE").trim().toUpperCase(Locale.ROOT);
        return switch (candidate) {
            case "LOW", "MEDIUM", "HIGH" -> candidate;
            default -> "NONE";
        };
    }

}
