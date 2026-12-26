package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpConstructionLogService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpMeasurementService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpAttendanceMealMatrixService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpMealRecordService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkLogService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkTypeService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.construction.service.report.ErpProjectProfitReportService;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.statistics.ErpOverviewService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerReturnService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerSuppliedInService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.mcp.dal.dataobject.log.ErpAiMcpLogDO;
import cn.iocoder.yudao.module.mcp.enums.McpAuditStatusEnum;
import cn.iocoder.yudao.module.mcp.framework.config.McpToolRegistrationConfiguration;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditAspect;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIsoJsonSupport;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.log.ErpAiMcpLogService;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpResourceCatalog;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpResourceHandlerRegistry;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpWritePipeline;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.FinanceQueryResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.LaborMealResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.LaborResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.MachineAndEngineeringResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.MemoryAndMasterResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.OwnerSuppliedResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.PurchaseAndStockResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.ReimburseResourceHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 验收测试 1：三工具收敛注册、动态权限拦截与 McpAuditAspect 单次 100% 审计留痕
 */
@SpringJUnitConfig(classes = McpToolSecurityAndAuditTest.TestConfig.class)
class McpToolSecurityAndAuditTest {

    @Configuration
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @EnableMethodSecurity(securedEnabled = true)
    @Import({
            McpAuditAspect.class,
            ErpResourceCatalog.class,
            MemoryAndMasterResourceHandler.class,
            LaborResourceHandler.class,
            LaborMealResourceHandler.class,
            ReimburseResourceHandler.class,
            PurchaseAndStockResourceHandler.class,
            OwnerSuppliedResourceHandler.class,
            MachineAndEngineeringResourceHandler.class,
            FinanceQueryResourceHandler.class,
            McpResourceHandlerRegistry.class,
            McpWritePipeline.class,
            ErpGatewayTool.class,
            MemoryAndMasterTool.class,
            LaborCheckInTool.class,
            LaborMealTool.class,
            ReimburseTool.class,
            PurchaseAndStockTool.class,
            OwnerSuppliedTool.class,
            MachineAndEngineeringTool.class,
            FinanceQueryTool.class,
            McpToolRegistrationConfiguration.class
    })
    static class TestConfig {

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean("ss")
        SecurityFrameworkService securityFrameworkService() {
            return mock(SecurityFrameworkService.class);
        }

        @Bean
        ErpAiMcpLogService erpAiMcpLogService() {
            return mock(ErpAiMcpLogService.class);
        }

        @Bean
        ErpAiMemoryService erpAiMemoryService() {
            return mock(ErpAiMemoryService.class);
        }

        @Bean
        McpMediaIngestService mcpMediaIngestService() {
            return mock(McpMediaIngestService.class);
        }

        @Bean
        McpIdempotencyService mcpIdempotencyService() {
            return mock(McpIdempotencyService.class);
        }

        @Bean
        ErpProjectService erpProjectService() {
            return mock(ErpProjectService.class);
        }

        @Bean
        ErpWorkerService erpWorkerService() {
            return mock(ErpWorkerService.class);
        }

        @Bean
        ErpTeamService erpTeamService() {
            return mock(ErpTeamService.class);
        }

        @Bean
        ErpWorkTypeService erpWorkTypeService() {
            return mock(ErpWorkTypeService.class);
        }

        @Bean
        ErpWorkLogService erpWorkLogService() {
            return mock(ErpWorkLogService.class);
        }

        @Bean
        ErpFinReimburseService erpFinReimburseService() {
            return mock(ErpFinReimburseService.class);
        }

        @Bean
        ErpSupplierService erpSupplierService() {
            return mock(ErpSupplierService.class);
        }

        @Bean
        ErpPurchaseCatalogService erpPurchaseCatalogService() {
            return mock(ErpPurchaseCatalogService.class);
        }

        @Bean
        ErpPurchaseOrderService erpPurchaseOrderService() {
            return mock(ErpPurchaseOrderService.class);
        }

        @Bean
        ErpPurchaseInService erpPurchaseInService() {
            return mock(ErpPurchaseInService.class);
        }

        @Bean
        ErpPurchaseInMapper erpPurchaseInMapper() {
            return mock(ErpPurchaseInMapper.class);
        }

        @Bean
        ErpStockLedgerService erpStockLedgerService() {
            return mock(ErpStockLedgerService.class);
        }

        @Bean
        ErpWarehouseService erpWarehouseService() {
            return mock(ErpWarehouseService.class);
        }

        @Bean
        ErpPricingItemService erpPricingItemService() {
            return mock(ErpPricingItemService.class);
        }

        @Bean
        ErpMachineService erpMachineService() {
            return mock(ErpMachineService.class);
        }

        @Bean
        ErpProjectWarehouseMapper erpProjectWarehouseMapper() {
            return mock(ErpProjectWarehouseMapper.class);
        }

        @Bean
        ErpFinAttachmentMapper erpFinAttachmentMapper() {
            return mock(ErpFinAttachmentMapper.class);
        }

        @Bean
        ErpProjectProfitReportService erpProjectProfitReportService() {
            return mock(ErpProjectProfitReportService.class);
        }

        @Bean
        ErpProjectCostService erpProjectCostService() {
            return mock(ErpProjectCostService.class);
        }

        @Bean
        ErpPayableQueryService erpPayableQueryService() {
            return mock(ErpPayableQueryService.class);
        }

        @Bean
        ErpFinReceivableService erpFinReceivableService() {
            return mock(ErpFinReceivableService.class);
        }

        @Bean
        ErpOwnerSuppliedInService erpOwnerSuppliedInService() {
            return mock(ErpOwnerSuppliedInService.class);
        }

        @Bean
        ErpOwnerReturnService erpOwnerReturnService() {
            return mock(ErpOwnerReturnService.class);
        }

        @Bean
        ErpMachineShiftService erpMachineShiftService() {
            return mock(ErpMachineShiftService.class);
        }

        @Bean
        ErpMachineShiftMapper erpMachineShiftMapper() {
            return mock(ErpMachineShiftMapper.class);
        }

        @Bean
        ErpEngDailyMeasureService erpEngDailyMeasureService() {
            return mock(ErpEngDailyMeasureService.class);
        }

        @Bean
        ErpEngChangeOrderService erpEngChangeOrderService() {
            return mock(ErpEngChangeOrderService.class);
        }

        @Bean
        ErpConstructionLogService erpConstructionLogService() {
            return mock(ErpConstructionLogService.class);
        }

        @Bean
        ErpContractMapper erpContractMapper() {
            return mock(ErpContractMapper.class);
        }

        @Bean
        ErpMealRecordService erpMealRecordService() {
            return mock(ErpMealRecordService.class);
        }

        @Bean
        ErpAttendanceMealMatrixService erpAttendanceMealMatrixService() {
            return mock(ErpAttendanceMealMatrixService.class);
        }

        @Bean
        ErpMeasurementService erpMeasurementService() {
            return mock(ErpMeasurementService.class);
        }

        @Bean
        ErpOverviewService erpOverviewService() {
            return mock(ErpOverviewService.class);
        }
    }

    @Autowired
    private SecurityFrameworkService ss;
    @Autowired
    private ErpAiMcpLogService mcpLogService;
    @Autowired
    private McpIdempotencyService idempotencyService;
    @Autowired
    private McpMediaIngestService mediaIngestService;
    @Autowired
    private ErpFinReimburseService reimburseService;
    @Autowired
    private ErpGatewayTool erpGatewayTool;
    @Autowired
    private ToolCallbackProvider toolCallbackProvider;

    @BeforeEach
    void setUp() {
        reset(ss, mcpLogService, idempotencyService, mediaIngestService, reimburseService);
        McpAuditContext.clear();
        LoginUser aiGateway = new LoginUser();
        aiGateway.setId(31700L);
        aiGateway.setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(aiGateway, null, Collections.emptyList()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        McpAuditContext.clear();
    }

    @Test
    void toolCallbackProvider_registersOnlyThreeConvergedTools() {
        ToolCallback[] callbacks = toolCallbackProvider.getToolCallbacks();
        List<String> names = Arrays.stream(callbacks)
                .map(cb -> cb.getToolDefinition().name())
                .toList();
        assertThat(names).containsExactlyInAnyOrder("erp_schema", "erp_query", "erp_write");
    }

    @Test
    void queryDeniedOnFinanceOverviewAndSupplier_logsForbiddenWithResourceModule() {
        Set<String> perms = Set.of("erp:project-cost:query", "erp:worker:query");
        when(ss.hasPermission(anyString())).thenAnswer(inv -> perms.contains(inv.getArgument(0)));

        assertThatThrownBy(() -> erpGatewayTool.erpQuery("FINANCE_OVERVIEW", 1024L, null, null, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> erpGatewayTool.erpQuery("SUPPLIER", 1024L, McpIsoJsonSupport.toJsonNode("{\"keyword\":\"顺达五金\"}"), null, null))
                .isInstanceOf(AccessDeniedException.class);

        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService, times(2)).recordLogInNewTx(logCaptor.capture());

        ErpAiMcpLogDO financeLog = logCaptor.getAllValues().get(0);
        assertThat(financeLog.getToolName()).isEqualTo("erp_query");
        assertThat(financeLog.getModule()).isEqualTo("FINANCE_QUERY");
        assertThat(financeLog.getActionType()).isEqualTo("READ");
        assertThat(financeLog.getBizType()).isEqualTo("FINANCE_OVERVIEW");
        assertThat(financeLog.getStatus()).isEqualTo(McpAuditStatusEnum.FORBIDDEN.getCode());
        assertThat(financeLog.getErrorCode()).isEqualTo(403);

        ErpAiMcpLogDO supplierLog = logCaptor.getAllValues().get(1);
        assertThat(supplierLog.getToolName()).isEqualTo("erp_query");
        assertThat(supplierLog.getModule()).isEqualTo("PURCHASE");
        assertThat(supplierLog.getBizType()).isEqualTo("SUPPLIER");
        assertThat(supplierLog.getStatus()).isEqualTo(McpAuditStatusEnum.FORBIDDEN.getCode());
    }

    @Test
    void writeDeniedOnMissingPermAndFinancialRedlines_logsForbidden() {
        Set<String> perms = Set.of("erp:project-cost:query");
        when(ss.hasPermission(anyString())).thenAnswer(inv -> perms.contains(inv.getArgument(0)));

        // 无 erp:reimburse:create 权限写报销 -> FORBIDDEN
        assertThatThrownBy(() -> erpGatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 1024L,
                McpIsoJsonSupport.toJsonNode("[{\"claimantName\":\"张三\",\"amount\":100,\"summary\":\"加油\"}]"), null))
                .isInstanceOf(AccessDeniedException.class);

        // 即使全权，写入财务红线资源（FIN_PAYMENT / PAYABLE）仍直接抛出 403 FORBIDDEN
        when(ss.hasPermission(anyString())).thenReturn(true);
        assertThatThrownBy(() -> erpGatewayTool.erpWrite(
                "FIN_PAYMENT", "CREATE", 1024L, McpIsoJsonSupport.toJsonNode("[{\"amount\":100}]"), null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> erpGatewayTool.erpWrite(
                "PAYABLE", "CREATE", 1024L, McpIsoJsonSupport.toJsonNode("[{\"amount\":100}]"), null))
                .isInstanceOf(AccessDeniedException.class);

        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService, times(3)).recordLogInNewTx(logCaptor.capture());
        assertThat(logCaptor.getAllValues())
                .extracting(ErpAiMcpLogDO::getToolName)
                .containsOnly("erp_write");
        assertThat(logCaptor.getAllValues())
                .extracting(ErpAiMcpLogDO::getStatus)
                .containsOnly(McpAuditStatusEnum.FORBIDDEN.getCode());
        assertThat(logCaptor.getAllValues().get(0).getModule()).isEqualTo("REIMBURSE");
        assertThat(logCaptor.getAllValues().get(1).getModule()).isEqualTo("FINANCE_QUERY");
        assertThat(logCaptor.getAllValues().get(2).getModule()).isEqualTo("FINANCE_QUERY");
    }

    @Test
    void writeReimburseSuccess_logsExactlyOnceWithAccurateModuleAndBizRef() {
        when(ss.hasPermission(anyString())).thenReturn(true);
        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-audit"));
        when(mediaIngestService.ingestBatch(any(), anyString())).thenReturn(Collections.emptyList());
        when(reimburseService.createReimburse(any(ReimburseSaveReqVO.class))).thenReturn(501L);

        McpToolResult result = erpGatewayTool.erpWrite(
                "REIMBURSE",
                "CREATE",
                1024L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张三\",\"amount\":328.5,\"summary\":\"加班餐\"}"),
                "idem-audit-reimburse-success");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getTraceId()).startsWith("mcp-");
        assertThat(result.getServerDate()).isNotBlank();
        assertThat(result.getBizRef().getBizType()).isEqualTo("REIMBURSE");
        assertThat(result.getBizRef().getBizId()).isEqualTo(501L);

        // 无双重 AOP 切面嵌套，只记录 1 条审计日志
        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService, times(1)).recordLogInNewTx(logCaptor.capture());
        ErpAiMcpLogDO recorded = logCaptor.getValue();
        assertThat(recorded.getToolName()).isEqualTo("erp_write");
        assertThat(recorded.getModule()).isEqualTo("REIMBURSE");
        assertThat(recorded.getActionType()).isEqualTo("WRITE");
        assertThat(recorded.getBizType()).isEqualTo("REIMBURSE");
        assertThat(recorded.getBizId()).isEqualTo(501L);
        assertThat(recorded.getProjectId()).isEqualTo(1024L);
        assertThat(recorded.getStatus()).isEqualTo(McpAuditStatusEnum.SUCCESS.getCode());

        // 字段校验失败响应也必须包含独立 traceId / serverDate / bizRef（且 bizNo 为 null 而非 ""）
        McpToolResult badResult = erpGatewayTool.erpWrite(
                "WORKER", "CREATE", null, McpIsoJsonSupport.toJsonNode("{\"name\":\"张三\",\"status\":0}"),
                "idem-audit-worker-invalid");
        assertThat(badResult.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(badResult.getErrorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(badResult.getTraceId()).startsWith("mcp-");
        assertThat(badResult.getTraceId()).isNotEqualTo(result.getTraceId());
        assertThat(badResult.getServerDate()).isNotBlank();
        assertThat(badResult.getBizRef()).isNotNull();
        assertThat(badResult.getBizRef().getBizType()).isEqualTo("WORKER");
        assertThat(badResult.getBizRef().getBizNo()).isNull();
    }

    @Test
    void writeJsonStringRequest_masksSensitiveFieldsBeforeAuditPersistence() {
        when(ss.hasPermission(anyString())).thenReturn(true);

        McpToolResult result = erpGatewayTool.erpWrite(
                "WORKER", "CREATE", null,
                McpIsoJsonSupport.toJsonNode(
                        "[{\"name\":\"张三\",\"idCard\":\"321102199001011234\","
                                + "\"mobile\":\"13800138000\",\"bankAccount\":\"6222020200112233445\"}]"),
                "idem-audit-sensitive-string");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService).recordLogInNewTx(logCaptor.capture());
        String requestArgs = McpIsoJsonSupport.toJson(logCaptor.getValue().getRequestArgs());
        assertThat(requestArgs)
                .contains("\"idCard\":\"***\"")
                .contains("\"mobile\":\"***\"")
                .contains("\"bankAccount\":\"***\"")
                .doesNotContain("321102199001011234")
                .doesNotContain("13800138000")
                .doesNotContain("6222020200112233445");
    }

}
