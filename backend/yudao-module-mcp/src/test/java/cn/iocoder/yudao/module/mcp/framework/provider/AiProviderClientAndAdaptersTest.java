package cn.iocoder.yudao.module.mcp.framework.provider;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiProviderClientAndAdaptersTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void openAiCompatAndDeepSeekAdapter_buildsUrlHeadersMultimodalAndParsesToolCalls() throws Exception {
        OpenAiCompatProtocolAdapter adapter = new OpenAiCompatProtocolAdapter();
        ErpAiModelConfigDO config = ErpAiModelConfigDO.builder()
                .provider("DEEPSEEK").baseUrl("https://api.deepseek.com/v1/").modelId("deepseek-chat").build();

        assertThat(adapter.buildChatUrl(config, "sk-1"))
                .isEqualTo("https://api.deepseek.com/v1/chat/completions");
        assertThat(adapter.buildHeaders("sk-1"))
                .containsEntry(HttpHeaders.AUTHORIZATION, "Bearer sk-1");

        Map<String, Object> visionBody = adapter.buildRequestBody(AiProviderRequest.forVision(
                config, "sk-1", "hi", new AiImageAttachment("image/png", "QUJD"), "a.png"));
        assertThat((List<?>) visionBody.get("messages")).hasSize(1);

        List<Map<String, Object>> tools = List.of(Map.of("type", "function", "function", Map.of("name", "erp_query")));
        Map<String, Object> chatBody = adapter.buildRequestBody(AiProviderRequest.forChat(
                config, "sk-1", List.of(Map.of("role", "user", "content", "查项目")), tools, null));
        assertThat(chatBody).containsKey("tools");

        AiProviderResponse parsed = adapter.parseResponse("""
                {"choices":[{"message":{"content":[{"text":"部分1"},{"text":"部分2"}],"tool_calls":[{"id":"c1","type":"function","function":{"name":"erp_query","arguments":"{}"}}]}}]}
                """, objectMapper);
        assertThat(parsed.content()).isEqualTo("部分1部分2");
        assertThat(parsed.toolCalls()).hasSize(1);
        assertThat(parsed.toolCalls().get(0)).containsEntry("id", "c1");
    }

    @Test
    void geminiAnthropicOllamaAdapters_buildUrlsHeadersBodiesAndParseResponses() throws Exception {
        GeminiProtocolAdapter gemini = new GeminiProtocolAdapter();
        ErpAiModelConfigDO geminiCfg = ErpAiModelConfigDO.builder()
                .provider("GEMINI").baseUrl("https://generativelanguage.googleapis.com/v1beta").modelId("gemini-2.5-flash").build();
        assertThat(gemini.buildChatUrl(geminiCfg, "g-key"))
                .isEqualTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=g-key");
        assertThat(gemini.buildHeaders("g-key")).isEmpty();
        Map<String, Object> geminiBody = gemini.buildRequestBody(AiProviderRequest.forVision(
                geminiCfg, "g-key", "hi", new AiImageAttachment("image/jpeg", "QUJD"), null));
        assertThat(geminiBody).containsKeys("contents", "generationConfig");
        assertThat(gemini.parseResponse(
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"ok\\\":true}\"}]}}]}", objectMapper).content())
                .isEqualTo("{\"ok\":true}");

        AnthropicProtocolAdapter anthropic = new AnthropicProtocolAdapter();
        ErpAiModelConfigDO anthropicCfg = ErpAiModelConfigDO.builder()
                .provider("ANTHROPIC").baseUrl("https://api.anthropic.com").modelId("claude-3-7-sonnet").build();
        assertThat(anthropic.buildChatUrl(anthropicCfg, "a-key"))
                .isEqualTo("https://api.anthropic.com/v1/messages");
        assertThat(anthropic.buildHeaders("a-key"))
                .containsEntry("x-api-key", "a-key")
                .containsEntry("anthropic-version", "2023-06-01");
        Map<String, Object> anthropicBody = anthropic.buildRequestBody(AiProviderRequest.forVision(
                anthropicCfg, "a-key", "hi", new AiImageAttachment("image/webp", "QUJD"), null));
        assertThat(anthropicBody).containsEntry("max_tokens", 2048);
        assertThat(anthropic.parseResponse(
                "{\"content\":[{\"type\":\"text\",\"text\":\"{\\\"ok\\\":true}\"}]}", objectMapper).content())
                .isEqualTo("{\"ok\":true}");

        OllamaProtocolAdapter ollama = new OllamaProtocolAdapter();
        ErpAiModelConfigDO ollamaCfg = ErpAiModelConfigDO.builder()
                .provider("OLLAMA").baseUrl("http://127.0.0.1:11434").modelId("qwen2.5vl").build();
        assertThat(ollama.buildChatUrl(ollamaCfg, ""))
                .isEqualTo("http://127.0.0.1:11434/api/chat");
        assertThat(ollama.buildHeaders("")).isEmpty();
        Map<String, Object> ollamaBody = ollama.buildRequestBody(AiProviderRequest.forVision(
                ollamaCfg, "", "hi", new AiImageAttachment("image/png", "QUJD"), null));
        assertThat(ollamaBody).containsEntry("stream", false);
        assertThat(ollama.parseResponse(
                "{\"message\":{\"content\":\"{\\\"ok\\\":true}\"}}", objectMapper).content())
                .isEqualTo("{\"ok\":true}");
    }

    @Test
    void defaultAiProviderClient_handlesLoopbackHeaderRetriesAndModels404Fallback() {
        List<Map<String, String>> seenHeaders = new ArrayList<>();
        List<String> seenGetUrls = new ArrayList<>();
        AtomicInteger postAttempts = new AtomicInteger();

        DefaultAiProviderClient client = new DefaultAiProviderClient(objectMapper) {
            @Override
            protected String executePost(String url, Map<String, String> headers, Map<String, Object> body, int timeoutMs) {
                seenHeaders.add(headers);
                int attempt = postAttempts.incrementAndGet();
                if (attempt == 1 && url.contains("127.0.0.1")) {
                    throw new RuntimeException("transient glitch");
                }
                return "{\"choices\":[{\"message\":{\"content\":\"pong\"}}]}";
            }

            @Override
            protected String executeGet(String url, String apiKey, int connectTimeoutMs, int readTimeoutMs) {
                seenGetUrls.add(url);
                if (url.endsWith("/models") && !url.endsWith("/v1/models")) {
                    throw HttpClientErrorException.create(
                            HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8);
                }
                return "{\"data\":[{\"id\":\"gpt-4o\"}]}";
            }
        };

        // 1. Loopback retries + attaches encoded X-ERP-Source-Filename
        ErpAiModelConfigDO localCfg = ErpAiModelConfigDO.builder()
                .provider(AiModelProviderEnum.OPENAI_COMPAT.getCode())
                .baseUrl("http://127.0.0.1:18080/v1")
                .modelId("fake-v1")
                .maxRetries(1)
                .temperature(new BigDecimal("0.10"))
                .build();
        AiProviderResponse localResp = client.chat(AiProviderRequest.forVision(
                localCfg, "k", "hi", new AiImageAttachment("image/png", "QUJD"), "采购单.png"));
        assertThat(localResp.content()).isEqualTo("pong");
        assertThat(postAttempts.get()).isEqualTo(2);
        assertThat(seenHeaders.get(1)).containsKey(AiProviderEndpointConfig.HEADER_SOURCE_FILENAME);

        // 2. External host never receives X-ERP-Source-Filename
        ErpAiModelConfigDO remoteCfg = ErpAiModelConfigDO.builder()
                .provider(AiModelProviderEnum.OPENAI_COMPAT.getCode())
                .baseUrl("https://api.openai.com/v1")
                .modelId("gpt-4o")
                .build();
        client.chat(AiProviderRequest.forVision(
                remoteCfg, "k", "hi", new AiImageAttachment("image/png", "QUJD"), "secret.png"));
        assertThat(seenHeaders.get(2)).doesNotContainKey(AiProviderEndpointConfig.HEADER_SOURCE_FILENAME);

        // 3. listModels 404 fallback /models -> /v1/models
        AiModelsFetchResult modelsResult = client.listModels(new AiModelsFetchRequest("https://proxy.example.com", "k"));
        assertThat(seenGetUrls).containsExactly(
                "https://proxy.example.com/models",
                "https://proxy.example.com/v1/models");
        assertThat(modelsResult.resolvedModelsUrl()).isEqualTo("https://proxy.example.com/v1/models");
    }

    @Test
    void defaultAiProviderClient_throwsStructuredExceptionOnBlankResponse() {
        DefaultAiProviderClient client = new DefaultAiProviderClient(objectMapper) {
            @Override
            protected String executePost(String url, Map<String, String> headers, Map<String, Object> body, int timeoutMs) {
                return "   ";
            }
        };
        ErpAiModelConfigDO cfg = ErpAiModelConfigDO.builder()
                .provider("OPENAI_COMPAT").baseUrl("https://api.openai.com/v1").modelId("gpt-4o").build();

        assertThatThrownBy(() -> client.chat(AiProviderRequest.forProbe(cfg, "k")))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_EXTRACT_FAILED.getCode());
    }

    @Test
    void endpointConfig_isLoopbackUrl_matchesOnlyLocalLoopbackHosts() {
        assertThat(AiProviderEndpointConfig.isLoopbackUrl("http://127.0.0.1:18080/v1/chat/completions")).isTrue();
        assertThat(AiProviderEndpointConfig.isLoopbackUrl("http://localhost:18080/api/chat")).isTrue();
        assertThat(AiProviderEndpointConfig.isLoopbackUrl("http://[::1]:18080/v1/messages")).isTrue();

        assertThat(AiProviderEndpointConfig.isLoopbackUrl("https://api.openai.com/v1/chat/completions")).isFalse();
        assertThat(AiProviderEndpointConfig.isLoopbackUrl("")).isFalse();
        assertThat(AiProviderEndpointConfig.isLoopbackUrl(null)).isFalse();
        assertThat(AiProviderEndpointConfig.isLoopbackUrl("http://[::1")).isFalse();
    }

}
