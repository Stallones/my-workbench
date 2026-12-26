package cn.iocoder.yudao.module.mcp.service.backup;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupConfigVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDevRefreshReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupDriveRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupRunTriggerReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupStatusRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyReqVO;
import cn.iocoder.yudao.module.mcp.controller.admin.backup.vo.BackupVerifyRespVO;
import cn.iocoder.yudao.module.mcp.framework.config.BackupRunnerProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_DEV_REFRESH_CONFIRM_INVALID;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_DEV_REFRESH_FORBIDDEN;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_FEATURE_DISABLED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUNNER_AUTH_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUNNER_OFFLINE;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUNNER_REQUEST_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.BACKUP_RUN_IN_PROGRESS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpBackupServiceImplTest {

    @Mock
    private WslBackupRunnerClient runnerClient;

    private BackupRunnerProperties properties;
    private ErpBackupServiceImpl service;
    private HttpServer httpServer;

    @BeforeEach
    void setUp() {
        properties = new BackupRunnerProperties();
        service = new ErpBackupServiceImpl();
        ReflectionTestUtils.setField(service, "properties", properties);
        ReflectionTestUtils.setField(service, "runnerClient", runnerClient);
    }

    @AfterEach
    void tearDown() {
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
    }

    @Test
    void featureDisabled_statusStillProbesRunner_andOtherOpsThrow() {
        properties.setEnabled(false);
        properties.setEnvironment("PROD");
        properties.setAllowDevRefresh(true);
        when(runnerClient.getStatus()).thenReturn(BackupStatusRespVO.builder()
                .runnerOnline(true)
                .runnerVersion("1.0.0")
                .runnerMessage("Idle")
                .build());

        BackupStatusRespVO status = service.getStatus();
        assertThat(status.getFeatureEnabled()).isFalse();
        assertThat(status.getRunnerOnline()).isTrue();
        assertThat(status.getRunnerVersion()).isEqualTo("1.0.0");
        assertThat(status.getRunnerMessage()).isEqualTo("Idle");
        assertThat(status.getAllowDevRefresh()).isFalse();
        assertThat(status.getEnvironment()).isEqualTo("PROD");
        assertThat(status.getDisabledReason()).contains("ERP_BACKUP_ENABLED=true");
        assertThat(status.getConfig()).isNotNull();

        assertThrowsCode(() -> service.listDrives(), BACKUP_FEATURE_DISABLED.getCode());
        assertThrowsCode(() -> service.updateConfig(BackupConfigVO.defaults()), BACKUP_FEATURE_DISABLED.getCode());
        assertThrowsCode(() -> service.triggerRun(BackupRunTriggerReqVO.builder().targets(List.of("COMMON_MIRROR")).build()),
                BACKUP_FEATURE_DISABLED.getCode());
        assertThrowsCode(() -> service.refreshDevDb(BackupDevRefreshReqVO.builder().confirmText("REFRESH_DEV").build()),
                BACKUP_FEATURE_DISABLED.getCode());
        assertThrowsCode(() -> service.getRuns(10), BACKUP_FEATURE_DISABLED.getCode());
        assertThrowsCode(() -> service.getRun("run-1"), BACKUP_FEATURE_DISABLED.getCode());
        assertThrowsCode(() -> service.verifySnapshot(BackupVerifyReqVO.builder().snapshotPath("/mnt/d/bk").build()),
                BACKUP_FEATURE_DISABLED.getCode());
        verify(runnerClient).getStatus();
    }

    @Test
    void featureDisabled_whenRunnerUnreachable_keepsDisabledStatus() {
        properties.setEnabled(false);
        properties.setEnvironment("DEV");
        when(runnerClient.getStatus()).thenThrow(exception(BACKUP_RUNNER_OFFLINE, "connection refused"));

        BackupStatusRespVO status = service.getStatus();

        assertThat(status.getFeatureEnabled()).isFalse();
        assertThat(status.getRunnerOnline()).isFalse();
        assertThat(status.getRunnerMessage()).contains("connection refused");
        assertThat(status.getDisabledReason()).contains("ERP_BACKUP_ENABLED=true");
    }

    @Test
    void getStatus_whenRunnerOfflineOrAuthFailed_returnsGracefulOfflineStatus() {
        properties.setEnabled(true);
        properties.setEnvironment("DEV");
        properties.setAllowDevRefresh(true);

        when(runnerClient.getStatus()).thenThrow(exception(BACKUP_RUNNER_OFFLINE, "connection refused"));
        BackupStatusRespVO offline = service.getStatus();
        assertThat(offline.getFeatureEnabled()).isTrue();
        assertThat(offline.getRunnerOnline()).isFalse();
        assertThat(offline.getRunnerMessage()).contains("connection refused");
        assertThat(offline.getConfig()).isNotNull();

        doThrow(exception(BACKUP_RUNNER_AUTH_FAILED, "bad token")).when(runnerClient).getStatus();
        BackupStatusRespVO authFailed = service.getStatus();
        assertThat(authFailed.getFeatureEnabled()).isTrue();
        assertThat(authFailed.getRunnerOnline()).isFalse();
        assertThat(authFailed.getRunnerMessage()).contains("bad token");
    }

    @Test
    void refreshDevDb_enforcesEnvironmentFlagAndConfirmText() {
        properties.setEnabled(true);
        properties.setAllowDevRefresh(false);

        assertThrowsCode(() -> service.refreshDevDb(
                        BackupDevRefreshReqVO.builder().confirmText("REFRESH_DEV").syncMinio(true).build()),
                BACKUP_DEV_REFRESH_FORBIDDEN.getCode());
        verifyNoInteractions(runnerClient);

        properties.setAllowDevRefresh(true);
        assertThrowsCode(() -> service.refreshDevDb(
                        BackupDevRefreshReqVO.builder().confirmText("refresh_dev").syncMinio(true).build()),
                BACKUP_DEV_REFRESH_CONFIRM_INVALID.getCode());
        verifyNoInteractions(runnerClient);
    }

    @Test
    void triggerRun_updateConfig_refreshDev_verify_happyPathsAndBusy409() {
        properties.setEnabled(true);
        properties.setAllowDevRefresh(true);

        BackupRunRespVO runResp = BackupRunRespVO.builder().runId("run-100").status("RUNNING").build();
        when(runnerClient.triggerRun(any())).thenReturn(runResp);

        BackupRunRespVO triggered = service.triggerRun(BackupRunTriggerReqVO.builder()
                .targets(List.of("COMMON_MIRROR", "WINDOWS_ARCHIVE"))
                .windowsArchivePath("D:\\workbench-backups")
                .windowsArchiveKeepCount(10)
                .removableSubdir("custom")
                .includeAiMemory(true)
                .build());
        assertThat(triggered.getRunId()).isEqualTo("run-100");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(runnerClient).triggerRun(payloadCaptor.capture());
        assertThat(payloadCaptor.getValue())
                .containsEntry("targets", List.of("COMMON_MIRROR", "WINDOWS_ARCHIVE"))
                .containsEntry("windowsArchivePath", "D:\\workbench-backups")
                .containsEntry("windowsArchiveKeepCount", 10)
                .containsEntry("removableSubdir", "custom")
                .containsEntry("includeAiMemory", true)
                .containsEntry("triggeredBy", "admin");

        when(runnerClient.triggerRun(any())).thenThrow(exception(BACKUP_RUN_IN_PROGRESS));
        assertThrowsCode(() -> service.triggerRun(
                        BackupRunTriggerReqVO.builder().targets(List.of("COMMON_MIRROR")).build()),
                BACKUP_RUN_IN_PROGRESS.getCode());

        BackupConfigVO cfg = BackupConfigVO.defaults();
        cfg.setScheduleEnabled(true);
        when(runnerClient.updateConfig(cfg)).thenReturn(cfg);
        assertThat(service.updateConfig(cfg).getScheduleEnabled()).isTrue();

        when(runnerClient.refreshDevDb(any())).thenReturn(BackupRunRespVO.builder().runId("dev-1").status("RUNNING").build());
        BackupRunRespVO devRun = service.refreshDevDb(
                BackupDevRefreshReqVO.builder().confirmText("REFRESH_DEV").syncMinio(false).build());
        assertThat(devRun.getRunId()).isEqualTo("dev-1");

        BackupVerifyRespVO verifyResp = BackupVerifyRespVO.builder().valid(true).checkedFiles(12).pgTocValid(true).build();
        when(runnerClient.verifySnapshot("/mnt/d/bk/20261220")).thenReturn(verifyResp);
        assertThat(service.verifySnapshot(BackupVerifyReqVO.builder().snapshotPath("/mnt/d/bk/20261220").build()).getValid())
                .isTrue();

        when(runnerClient.listRuns(30)).thenReturn(List.of(runResp));
        assertThat(service.getRuns(0)).hasSize(1);
    }

    @Test
    void httpClient_sendsBearerHeader_deserializesJson_andMapsErrors() throws IOException {
        AtomicReference<String> lastAuth = new AtomicReference<>();
        AtomicReference<String> lastPath = new AtomicReference<>();
        AtomicReference<String> lastBody = new AtomicReference<>();
        AtomicReference<Integer> nextStatus = new AtomicReference<>(200);
        AtomicReference<String> nextResponse = new AtomicReference<>("{}");

        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.createContext("/", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastPath.set(exchange.getRequestURI().toString());
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sendJson(exchange, nextStatus.get(), nextResponse.get());
        });
        httpServer.start();
        int port = httpServer.getAddress().getPort();

        BackupRunnerProperties clientProps = new BackupRunnerProperties();
        clientProps.setRunnerBaseUrl("http://127.0.0.1:" + port + "/");
        clientProps.setRunnerToken("secret-token-xyz");
        clientProps.setConnectTimeoutMs(2000);
        clientProps.setReadTimeoutMs(5000);

        HttpWslBackupRunnerClient client = new HttpWslBackupRunnerClient(clientProps, new ObjectMapper());

        // GET /api/v1/status with extra unknown field
        nextStatus.set(200);
        nextResponse.set("""
                {"runnerOnline":true,"runnerVersion":"1.2.3","stale":false,"unknownFutureField":"ok",
                 "config":{"scheduleEnabled":true,"scheduleFrequency":"DAILY","scheduleTime":"03:30"}}
                """);
        BackupStatusRespVO status = client.getStatus();
        assertThat(lastAuth.get()).isEqualTo("Bearer secret-token-xyz");
        assertThat(lastPath.get()).isEqualTo("/api/v1/status");
        assertThat(status.getRunnerOnline()).isTrue();
        assertThat(status.getRunnerVersion()).isEqualTo("1.2.3");
        assertThat(status.getConfig().getScheduleTime()).isEqualTo("03:30");

        // GET /api/v1/drives (wrapped in {"drives": [...]})
        nextResponse.set("""
                {"drives":[{"letter":"D","mountPath":"/mnt/d","windowsPath":"D:\\\\","fsType":"drvfs",
                  "totalBytes":1000,"freeBytes":500,"writable":true,"systemDrive":false,"label":"Data"}]}
                """);
        List<BackupDriveRespVO> drives = client.listDrives();
        assertThat(lastPath.get()).isEqualTo("/api/v1/drives");
        assertThat(drives).singleElement().satisfies(d -> assertThat(d.getLetter()).isEqualTo("D"));

        // GET /api/v1/runs?limit=15 (wrapped in {"runs": [...]})
        nextResponse.set("{\"runs\":[{\"runId\":\"r-1\",\"status\":\"SUCCESS\",\"pgDumpBytes\":4096}]}");
        List<BackupRunRespVO> runs = client.listRuns(15);
        assertThat(lastPath.get()).isEqualTo("/api/v1/runs?limit=15");
        assertThat(runs).singleElement().satisfies(r -> assertThat(r.getRunId()).isEqualTo("r-1"));

        // POST /api/v1/runs (202 Accepted)
        nextStatus.set(202);
        nextResponse.set("{\"runId\":\"r-2\",\"status\":\"RUNNING\"}");
        BackupRunRespVO triggered = client.triggerRun(Map.of("targets", List.of("COMMON_MIRROR"), "triggeredBy", "alice"));
        assertThat(lastPath.get()).isEqualTo("/api/v1/runs");
        assertThat(triggered.getRunId()).isEqualTo("r-2");
        assertThat(lastBody.get()).contains("COMMON_MIRROR").contains("alice");

        // 401 -> BACKUP_RUNNER_AUTH_FAILED
        nextStatus.set(401);
        nextResponse.set("{\"error\":\"invalid bearer token\"}");
        assertThrowsCode(client::getStatus, BACKUP_RUNNER_AUTH_FAILED.getCode());

        // 409 -> BACKUP_RUN_IN_PROGRESS
        nextStatus.set(409);
        nextResponse.set("{\"error\":\"busy\"}");
        assertThrowsCode(() -> client.triggerRun(Map.of("targets", List.of("COMMON_MIRROR"))),
                BACKUP_RUN_IN_PROGRESS.getCode());

        // 400 -> BACKUP_RUNNER_REQUEST_FAILED with message
        nextStatus.set(400);
        nextResponse.set("{\"error\":\"invalid snapshot path\"}");
        assertThatThrownBy(() -> client.verifySnapshot("/bad"))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> {
                    ServiceException se = (ServiceException) ex;
                    assertThat(se.getCode()).isEqualTo(BACKUP_RUNNER_REQUEST_FAILED.getCode());
                    assertThat(se.getMessage()).contains("invalid snapshot path");
                });

        // Closed port -> BACKUP_RUNNER_OFFLINE
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        clientProps.setRunnerBaseUrl("http://127.0.0.1:" + closedPort);
        HttpWslBackupRunnerClient offlineClient = new HttpWslBackupRunnerClient(clientProps, new ObjectMapper());
        assertThrowsCode(offlineClient::getStatus, BACKUP_RUNNER_OFFLINE.getCode());
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void assertThrowsCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable, int expectedCode) {
        assertThatThrownBy(callable)
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> assertThat(((ServiceException) ex).getCode()).isEqualTo(expectedCode));
    }

}
