package cn.iocoder.yudao.module.mcp.service.backup;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupConfigVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDriveRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupStatusRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyRespVO;
import cn.iocoder.yudao.module.mcp.framework.config.BackupRunnerProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUNNER_AUTH_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUNNER_OFFLINE;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUNNER_REQUEST_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUN_IN_PROGRESS;

/**
 * 基于 JDK java.net.http.HttpClient 的 WSL Backup Runner 客户端实现
 */
@Component
public class HttpWslBackupRunnerClient implements WslBackupRunnerClient {

    private static final TypeReference<List<BackupDriveRespVO>> DRIVE_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<BackupRunRespVO>> RUN_LIST_TYPE = new TypeReference<>() {};

    private final BackupRunnerProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public HttpWslBackupRunnerClient(BackupRunnerProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = (objectMapper == null ? new ObjectMapper() : objectMapper.copy())
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        int connectTimeoutMs = properties.getConnectTimeoutMs() > 0 ? properties.getConnectTimeoutMs() : 3000;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
    }

    @Override
    public BackupStatusRespVO getStatus() {
        String body = execute("GET", "/api/v1/status", null);
        return readValue(body, BackupStatusRespVO.class);
    }

    @Override
    public List<BackupDriveRespVO> listDrives() {
        String body = execute("GET", "/api/v1/drives", null);
        return readWrappedList(body, "drives", DRIVE_LIST_TYPE);
    }

    @Override
    public BackupConfigVO updateConfig(BackupConfigVO configVO) {
        String body = execute("PUT", "/api/v1/config", configVO);
        return readValue(body, BackupConfigVO.class);
    }

    @Override
    public BackupRunRespVO triggerRun(Map<String, Object> payload) {
        String body = execute("POST", "/api/v1/runs", payload);
        return readValue(body, BackupRunRespVO.class);
    }

    @Override
    public BackupRunRespVO refreshDevDb(Map<String, Object> payload) {
        String body = execute("POST", "/api/v1/refresh-dev", payload);
        return readValue(body, BackupRunRespVO.class);
    }

    @Override
    public List<BackupRunRespVO> listRuns(int limit) {
        String body = execute("GET", "/api/v1/runs?limit=" + limit, null);
        return readWrappedList(body, "runs", RUN_LIST_TYPE);
    }

    @Override
    public BackupRunRespVO getRun(String runId) {
        String encoded = URLEncoder.encode(StrUtil.nullToEmpty(runId), StandardCharsets.UTF_8);
        String body = execute("GET", "/api/v1/runs/" + encoded, null);
        return readValue(body, BackupRunRespVO.class);
    }

    @Override
    public BackupVerifyRespVO verifySnapshot(String snapshotPath) {
        String body = execute("POST", "/api/v1/verify", Map.of("snapshotPath", snapshotPath));
        return readValue(body, BackupVerifyRespVO.class);
    }

    private String execute(String method, String path, Object requestBody) {
        int readTimeoutMs = properties.getReadTimeoutMs() > 0 ? properties.getReadTimeoutMs() : 30000;
        String baseUrl = normalizeBaseUrl(properties.getRunnerBaseUrl());
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofMillis(readTimeoutMs))
                .header("Accept", "application/json");

        String token = properties.getRunnerToken();
        if (StrUtil.isNotBlank(token)) {
            builder.header("Authorization", "Bearer " + token.trim());
        }

        try {
            if (requestBody == null) {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            } else {
                String json = objectMapper.writeValueAsString(requestBody);
                builder.header("Content-Type", "application/json");
                builder.method(method, HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
            }
            HttpResponse<String> response = httpClient.send(
                    builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            String body = StrUtil.nullToEmpty(response.body());
            if (status >= 200 && status < 300) {
                return body;
            }
            if (status == 401 || status == 403) {
                throw exception(BACKUP_RUNNER_AUTH_FAILED, extractErrorMessage(body, status));
            }
            if (status == 409) {
                throw exception(BACKUP_RUN_IN_PROGRESS);
            }
            throw exception(BACKUP_RUNNER_REQUEST_FAILED, extractErrorMessage(body, status));
        } catch (IOException ex) {
            throw exception(BACKUP_RUNNER_OFFLINE, StrUtil.blankToDefault(ex.getMessage(), ex.getClass().getSimpleName()));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw exception(BACKUP_RUNNER_OFFLINE, "请求被中断");
        }
    }

    private <T> T readValue(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (IOException ex) {
            throw exception(BACKUP_RUNNER_REQUEST_FAILED, "响应解析失败：" + ex.getMessage());
        }
    }

    private <T> List<T> readWrappedList(String json, String wrapperKey, TypeReference<List<T>> type) {
        try {
            JsonNode root = objectMapper.readTree(json);
            if (root != null && root.isObject() && root.has(wrapperKey)) {
                return objectMapper.convertValue(root.get(wrapperKey), type);
            }
            if (root != null && root.isArray()) {
                return objectMapper.convertValue(root, type);
            }
            return List.of();
        } catch (IllegalArgumentException | IOException ex) {
            throw exception(BACKUP_RUNNER_REQUEST_FAILED, "响应解析失败：" + ex.getMessage());
        }
    }

    private String normalizeBaseUrl(String baseUrl) {
        String trimmed = StrUtil.trimToEmpty(baseUrl);
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private String extractErrorMessage(String body, int status) {
        if (StrUtil.isBlank(body)) {
            return "HTTP " + status;
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            for (String key : List.of("message", "msg", "detail", "error")) {
                JsonNode node = root.get(key);
                if (node != null && node.isTextual() && StrUtil.isNotBlank(node.asText())) {
                    return node.asText();
                }
            }
        } catch (IOException ignored) {
            // Non-JSON error body, fall back to raw text
        }
        return StrUtil.maxLength(body.trim(), 300);
    }

}
