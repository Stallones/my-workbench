package cn.iocoder.yudao.module.mcp.service.model;

import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelConfigTestRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelFetchReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.model.vo.AiModelFetchRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.dal.mysql.model.ErpAiModelConfigMapper;
import cn.iocoder.yudao.module.mcp.framework.provider.AiModelsFetchRequest;
import cn.iocoder.yudao.module.mcp.framework.provider.AiModelsFetchResult;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderClient;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderEndpointConfig;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderRequest;
import cn.iocoder.yudao.module.mcp.framework.provider.AiProviderResponse;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpAiModelConfigServiceImplTest {

    @Mock
    private ErpAiModelConfigMapper modelConfigMapper;
    @Mock
    private ModelCryptoService modelCryptoService;

    private AtomicReference<String> requestedUrl;
    private AtomicReference<String> requestedApiKey;
    private AtomicReference<AiProviderRequest> lastChatRequest;
    private String stubModelsJson;
    private String stubProbeRawBody = "{\"choices\":[{\"message\":{\"content\":\"pong\"}}]}";
    private ErpAiModelConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        requestedUrl = new AtomicReference<>();
        requestedApiKey = new AtomicReference<>();
        lastChatRequest = new AtomicReference<>();
        AiProviderClient fakeClient = new AiProviderClient() {
            @Override
            public AiProviderResponse chat(AiProviderRequest request) {
                lastChatRequest.set(request);
                return new AiProviderResponse("pong", Collections.emptyList(), stubProbeRawBody);
            }

            @Override
            public AiModelsFetchResult listModels(AiModelsFetchRequest request) {
                String baseUrl = AiProviderEndpointConfig.normalizeBaseUrl(request.baseUrl());
                String modelsUrl = baseUrl.endsWith("/models") ? baseUrl : baseUrl + "/models";
                requestedUrl.set(modelsUrl);
                requestedApiKey.set(request.apiKey());
                return new AiModelsFetchResult(modelsUrl, stubModelsJson);
            }
        };
        service = new ErpAiModelConfigServiceImpl(modelConfigMapper, modelCryptoService, fakeClient);
    }

    @Test
    void fetchRemoteModelsShouldUseRemoteMetadataAndInferDeepSeekSpecs() {
        stubModelsJson = """
                {
                  "object": "list",
                  "data": [
                    {"id": "deepseek-chat", "owned_by": "deepseek"},
                    {"id": "deepseek-reasoner", "owned_by": "deepseek"},
                    {
                      "id": "custom-qwen-thinking",
                      "owned_by": "openrouter",
                      "context_length": 262144,
                      "supported_parameters": ["tools", "reasoning"],
                      "default_reasoning_effort": "high"
                    }
                  ]
                }
                """;

        AiModelFetchReqVO req = new AiModelFetchReqVO();
        req.setProvider("DEEPSEEK");
        req.setBaseUrl("https://api.deepseek.com/v1/chat/completions");
        req.setApiKey("sk-ds-plain");

        AiModelFetchRespVO resp = service.fetchRemoteModels(req);

        assertThat(requestedUrl.get()).isEqualTo("https://api.deepseek.com/v1/models");
        assertThat(requestedApiKey.get()).isEqualTo("sk-ds-plain");
        assertThat(resp.getTotal()).isEqualTo(3);

        AiModelFetchRespVO.ModelOption chat = resp.getModels().get(0);
        assertThat(chat.getModelId()).isEqualTo("deepseek-chat");
        assertThat(chat.getContextWindow()).isEqualTo(131072);
        assertThat(chat.getSupportsThinking()).isFalse();
        assertThat(chat.getRecommendedReasoningEffort()).isEqualTo("NONE");
        assertThat(chat.getMetadataSource()).isEqualTo("INFERRED");

        AiModelFetchRespVO.ModelOption reasoner = resp.getModels().get(1);
        assertThat(reasoner.getModelId()).isEqualTo("deepseek-reasoner");
        assertThat(reasoner.getContextWindow()).isEqualTo(131072);
        assertThat(reasoner.getSupportsThinking()).isTrue();
        assertThat(reasoner.getRecommendedReasoningEffort()).isEqualTo("MEDIUM");

        AiModelFetchRespVO.ModelOption custom = resp.getModels().get(2);
        assertThat(custom.getContextWindow()).isEqualTo(262144);
        assertThat(custom.getSupportsThinking()).isTrue();
        assertThat(custom.getRecommendedReasoningEffort()).isEqualTo("HIGH");
        assertThat(custom.getMetadataSource()).isEqualTo("REMOTE");
    }

    @Test
    void fetchRemoteModelsShouldDecryptStoredKeyWhenEditMasksKey() {
        stubModelsJson = """
                {"data":[{"id":"gpt-5","owned_by":"openai"}]}
                """;
        ErpAiModelConfigDO stored = ErpAiModelConfigDO.builder()
                .id(7L)
                .apiKeyEncrypted("enc-cipher")
                .build();
        when(modelCryptoService.isMaskedOrBlank("sk-****8888")).thenReturn(true);
        when(modelConfigMapper.selectById(7L)).thenReturn(stored);
        when(modelCryptoService.decrypt("enc-cipher")).thenReturn("sk-real-8888");

        AiModelFetchReqVO req = new AiModelFetchReqVO();
        req.setId(7L);
        req.setProvider("OPENAI_COMPAT");
        req.setBaseUrl("https://api.openai.com/v1");
        req.setApiKey("sk-****8888");

        AiModelFetchRespVO resp = service.fetchRemoteModels(req);

        assertThat(requestedApiKey.get()).isEqualTo("sk-real-8888");
        assertThat(resp.getModels()).hasSize(1);
        assertThat(resp.getModels().get(0).getContextWindow()).isEqualTo(200000);
        assertThat(resp.getModels().get(0).getSupportsThinking()).isTrue();
        assertThat(resp.getModels().get(0).getRecommendedReasoningEffort()).isEqualTo("MEDIUM");
    }

    @Test
    void fetchRemoteModelsShouldDefaultToMediumWhenRemoteReportsThinkingWithoutEffort() {
        stubModelsJson = """
                {
                  "data": [
                    {
                      "id": "workbuddy/hy4std",
                      "owned_by": "workbuddy",
                      "context_length": 400000,
                      "capabilities": {"reasoning": true}
                    }
                  ]
                }
                """;

        AiModelFetchReqVO req = new AiModelFetchReqVO();
        req.setProvider("OPENAI_COMPAT");
        req.setBaseUrl("http://127.0.0.1:3425/v1");
        req.setApiKey("sk-test");

        AiModelFetchRespVO resp = service.fetchRemoteModels(req);

        assertThat(resp.getModels()).hasSize(1);
        AiModelFetchRespVO.ModelOption option = resp.getModels().get(0);
        assertThat(option.getModelId()).isEqualTo("workbuddy/hy4std");
        assertThat(option.getContextWindow()).isEqualTo(400000);
        assertThat(option.getSupportsThinking()).isTrue();
        assertThat(option.getRecommendedReasoningEffort()).isEqualTo("MEDIUM");
        assertThat(option.getMetadataSource()).isEqualTo("REMOTE");
    }

    @Test
    void testConnection_delegatesProbeThroughAiProviderClientAndPersistsStatus() {
        ErpAiModelConfigDO stored = ErpAiModelConfigDO.builder()
                .id(9L)
                .provider("DEEPSEEK")
                .baseUrl("https://api.deepseek.com/v1")
                .modelId("deepseek-chat")
                .apiKeyEncrypted("enc-9")
                .build();
        when(modelConfigMapper.selectById(9L)).thenReturn(stored);
        when(modelCryptoService.decrypt("enc-9")).thenReturn("sk-9");

        AiModelConfigTestRespVO resp = service.testConnection(9L);

        assertThat(resp.getSuccess()).isTrue();
        assertThat(resp.getStatus()).isEqualTo("SUCCESS");
        assertThat(resp.getMessage()).contains("连通成功");
        assertThat(lastChatRequest.get().apiKey()).isEqualTo("sk-9");
        assertThat(lastChatRequest.get().maxTokens()).isEqualTo(5);
        verify(modelConfigMapper).updateById(any(ErpAiModelConfigDO.class));
    }

}
