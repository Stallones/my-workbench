package cn.iocoder.yudao.module.mcp.framework.provider;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_VISION_EXTRACT_FAILED;

/**
 * 默认 HTTP {@link AiProviderClient} 实现：统一封装协议分发、重试、超时与回环文件名透传
 */
@Component
@Slf4j
public class DefaultAiProviderClient implements AiProviderClient {

    private static final int MODELS_CONNECT_TIMEOUT_MS = 10_000;
    private static final int MODELS_READ_TIMEOUT_MS = 15_000;

    private final ObjectMapper objectMapper;
    private final Map<AiModelProviderEnum, AiProviderProtocolAdapter> adapters =
            new EnumMap<>(AiModelProviderEnum.class);

    public DefaultAiProviderClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        registerAdapters(List.of(
                new OpenAiCompatProtocolAdapter(),
                new GeminiProtocolAdapter(),
                new AnthropicProtocolAdapter(),
                new OllamaProtocolAdapter()
        ));
    }

    private void registerAdapters(List<AiProviderProtocolAdapter> list) {
        for (AiProviderProtocolAdapter adapter : list) {
            for (AiModelProviderEnum provider : adapter.supportedProviders()) {
                adapters.put(provider, adapter);
            }
        }
    }

    public AiProviderProtocolAdapter adapterFor(AiModelProviderEnum provider) {
        AiProviderProtocolAdapter adapter = adapters.get(provider);
        if (adapter == null) {
            throw new IllegalArgumentException("Unsupported AI provider: " + provider);
        }
        return adapter;
    }

    @Override
    public AiProviderResponse chat(AiProviderRequest request) {
        AiModelProviderEnum provider = AiProviderEndpointConfig.resolveProvider(
                request.config() != null ? request.config().getProvider() : null);
        AiProviderProtocolAdapter adapter = adapterFor(provider);

        String url = adapter.buildChatUrl(request.config(), request.apiKey());
        Map<String, String> headers = new LinkedHashMap<>(adapter.buildHeaders(request.apiKey()));
        if (StrUtil.isNotBlank(request.sourceFilename()) && AiProviderEndpointConfig.isLoopbackUrl(url)) {
            headers.put(AiProviderEndpointConfig.HEADER_SOURCE_FILENAME,
                    AiProviderEndpointConfig.encodeSourceFilename(request.sourceFilename()));
        }
        Map<String, Object> body = adapter.buildRequestBody(request);

        int timeoutSeconds = request.timeoutSecondsOverride() != null && request.timeoutSecondsOverride() > 0
                ? request.timeoutSecondsOverride()
                : AiProviderEndpointConfig.resolveTimeoutSeconds(
                        request.config() != null ? request.config().getTimeoutSeconds() : null, 60, 180);
        int timeoutMs = timeoutSeconds * 1000;
        int maxRetries = Math.max(0, Math.min(request.maxRetries(), 3));

        String rawResponse = null;
        Exception lastException = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                rawResponse = executePost(url, headers, body, timeoutMs);
                lastException = null;
                break;
            } catch (Exception ex) {
                lastException = ex;
                log.warn("[AiProviderClient][provider={}, modelId={}, attempt={}/{}] 调用失败: {}",
                        provider.getCode(),
                        request.config() != null ? request.config().getModelId() : null,
                        attempt + 1,
                        maxRetries + 1,
                        ex.getMessage());
            }
        }
        if (lastException != null) {
            String errMsg = StrUtil.blankToDefault(lastException.getMessage(), lastException.getClass().getSimpleName());
            throw exception(AI_VISION_EXTRACT_FAILED, errMsg);
        }
        if (StrUtil.isBlank(rawResponse)) {
            throw exception(AI_VISION_EXTRACT_FAILED, "模型返回空响应");
        }
        try {
            return adapter.parseResponse(rawResponse, objectMapper);
        } catch (IOException ex) {
            throw exception(AI_VISION_EXTRACT_FAILED, "解析模型响应失败：" + ex.getMessage());
        }
    }

    @Override
    public AiModelsFetchResult listModels(AiModelsFetchRequest request) {
        String baseUrl = AiProviderEndpointConfig.normalizeBaseUrl(request.baseUrl());
        String primaryUrl = baseUrl.endsWith("/models") ? baseUrl : baseUrl + "/models";
        try {
            String rawBody = executeGet(primaryUrl, request.apiKey(), MODELS_CONNECT_TIMEOUT_MS, MODELS_READ_TIMEOUT_MS);
            return new AiModelsFetchResult(primaryUrl, rawBody);
        } catch (HttpClientErrorException.NotFound notFound) {
            if (!baseUrl.endsWith("/v1") && !baseUrl.endsWith("/models")) {
                String fallbackUrl = baseUrl + "/v1/models";
                String rawBody = executeGet(fallbackUrl, request.apiKey(), MODELS_CONNECT_TIMEOUT_MS, MODELS_READ_TIMEOUT_MS);
                return new AiModelsFetchResult(fallbackUrl, rawBody);
            }
            throw notFound;
        }
    }

    protected String executePost(String url, Map<String, String> headers, Map<String, Object> body, int timeoutMs) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeoutMs);
        requestFactory.setReadTimeout(timeoutMs);
        RestClient client = RestClient.builder().requestFactory(requestFactory).build();

        RestClient.RequestBodySpec spec = client.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON);
        headers.forEach(spec::header);
        return spec.body(body).retrieve().body(String.class);
    }

    protected String executeGet(String url, String apiKey, int connectTimeoutMs, int readTimeoutMs) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeoutMs);
        requestFactory.setReadTimeout(readTimeoutMs);
        RestClient client = RestClient.builder().requestFactory(requestFactory).build();

        RestClient.RequestHeadersSpec<?> spec = client.get()
                .uri(url)
                .accept(MediaType.APPLICATION_JSON);
        if (StrUtil.isNotBlank(apiKey)) {
            spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        }
        return spec.retrieve().body(String.class);
    }

}
