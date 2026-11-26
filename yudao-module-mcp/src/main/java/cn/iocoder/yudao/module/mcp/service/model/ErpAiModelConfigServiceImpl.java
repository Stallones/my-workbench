package cn.iocoder.yudao.module.mcp.service.model;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigPageReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigSaveReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigTestRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.dal.mysql.model.ErpAiModelConfigMapper;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import cn.iocoder.yudao.module.mcp.enums.AiModelPurposeEnum;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_MODEL_CONFIG_NAME_EXISTS;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_MODEL_CONFIG_NOT_EXISTS;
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
            modelConfigMapper.clearDefaultByPurpose(purpose);
        }
        modelConfigMapper.insert(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateModelConfig(AiModelConfigSaveReqVO reqVO) {
        ErpAiModelConfigDO existing = validateModelConfigExists(reqVO.getId());
        String provider = normalizeProvider(reqVO.getProvider());
        String purpose = normalizePurpose(reqVO.getPurpose());
        validateNameUnique(reqVO.getId(), reqVO.getName());

        ErpAiModelConfigDO updateObj = BeanUtils.toBean(reqVO, ErpAiModelConfigDO.class);
        updateObj.setProvider(provider);
        updateObj.setPurpose(purpose);
        updateObj.setBaseUrl(StrUtil.removeSuffix(reqVO.getBaseUrl().trim(), "/"));

        // 编辑时若传入空或包含 **** 脱敏占位符，保留原密文不变
        if (modelCryptoService.isMaskedOrBlank(reqVO.getApiKey())) {
            updateObj.setApiKeyEncrypted(existing.getApiKeyEncrypted());
            updateObj.setApiKeyMasked(existing.getApiKeyMasked());
        } else {
            updateObj.setApiKeyEncrypted(modelCryptoService.encrypt(reqVO.getApiKey()));
            updateObj.setApiKeyMasked(modelCryptoService.maskKey(reqVO.getApiKey()));
        }

        if (Boolean.TRUE.equals(updateObj.getIsDefault())) {
            modelConfigMapper.clearDefaultByPurpose(purpose);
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
        ErpAiModelConfigDO existing = validateModelConfigExists(id);
        modelConfigMapper.clearDefaultByPurpose(existing.getPurpose());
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
    public ErpAiModelConfigDO getActiveVisionModelConfig() {
        ErpAiModelConfigDO config = modelConfigMapper.selectActiveByPurpose(
                AiModelPurposeEnum.VISION_OCR.getCode(), Boolean.TRUE);
        if (config != null) {
            return config;
        }
        config = modelConfigMapper.selectActiveByPurpose(
                AiModelPurposeEnum.VISION_OCR.getCode(), null);
        if (config != null) {
            return config;
        }
        config = modelConfigMapper.selectActiveByPurpose(
                AiModelPurposeEnum.GENERAL.getCode(), Boolean.TRUE);
        if (config != null) {
            return config;
        }
        throw exception(AI_VISION_MODEL_NOT_CONFIGURED);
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
            case OPENAI_COMPAT -> {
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

}
