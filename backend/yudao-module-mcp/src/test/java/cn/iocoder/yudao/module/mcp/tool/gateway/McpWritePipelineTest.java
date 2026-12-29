package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIsoJsonSupport;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_MEDIA_NOT_FOUND;

@ExtendWith(MockitoExtension.class)
class McpWritePipelineTest {

    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private McpIdempotencyService idempotencyService;

    private McpWritePipeline pipeline;
    private StubWorkerHandler handler;

    @BeforeEach
    void setUp() {
        handler = new StubWorkerHandler();
        McpResourceHandlerRegistry registry = new McpResourceHandlerRegistry(List.of(handler));
        pipeline = new McpWritePipeline(
                new ErpResourceCatalog(),
                securityFrameworkService,
                idempotencyService,
                new ObjectMapper(),
                registry);
        lenient().when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void singleWrite_mediaNotFoundReleasesReservationAndAllowsCorrectedRetry() {
        ServiceException failure = new ServiceException(
                MCP_MEDIA_NOT_FOUND.getCode(), "媒体文件不存在");
        handler.failure = failure;
        handler.result = McpToolResult.ok("创建成功", new McpToolResult.BizRef("WORKER", 9L, "W9"),
                Map.of("id", 9L));
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-reusable"),
                        McpIdempotencyService.ReservationClaim.acquired("tok-reusable"));

        assertThatThrownBy(() -> pipeline.execute(
                "WORKER", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"name\":\"张三\",\"idCard\":\"321102199001011234\"}"),
                "idem-retry"))
                .isSameAs(failure);

        handler.failure = null;
        McpToolResult retried = pipeline.execute(
                "WORKER", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"name\":\"张三\",\"idCard\":\"321102199001011234\"}"),
                "idem-retry");

        assertThat(retried.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        verify(idempotencyService).releaseReservation(anyString(), anyString(), anyString(), anyString());
        verify(idempotencyService).completeReservation(anyString(), anyString(), anyString(),
                anyString(), any());
    }

    @Test
    void singleWrite_illegalArgumentReleasesReservation() {
        handler.failure = new IllegalArgumentException("业务前置参数校验失败");
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-arg"));

        assertThatThrownBy(() -> pipeline.execute(
                "WORKER", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"name\":\"张三\",\"idCard\":\"321102199001011234\"}"),
                "idem-arg"))
                .isInstanceOf(IllegalArgumentException.class);

        verify(idempotencyService).releaseReservation(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void singleWrite_unknownRuntimeFailureReturnsAmbiguousWithoutReleasingReservation() {
        handler.failure = new IllegalStateException("写入后连接中断");
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-ambiguous"));

        McpToolResult result = pipeline.execute(
                "WORKER", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"name\":\"张三\",\"idCard\":\"321102199001011234\"}"),
                "idem-ambiguous");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_AMBIGUOUS);
        assertThat(result.getSummary()).contains("结果不确定").contains("人工核对");
        verify(idempotencyService, never()).releaseReservation(anyString(), anyString(), anyString(), anyString());
        verify(idempotencyService, never()).completeReservation(anyString(), anyString(), anyString(), anyString(), any());
    }

    private static class StubWorkerHandler implements McpResourceHandler {

        private RuntimeException failure;
        private McpToolResult result;

        @Override
        public Set<String> writableResources() {
            return Set.of("WORKER");
        }

        @Override
        public McpToolResult write(String resource,
                                   String action,
                                   Long effectiveProjectId,
                                   Map<String, Object> row,
                                   String idempotencyKey) {
            if (failure != null) {
                throw failure;
            }
            return result;
        }
    }
}
