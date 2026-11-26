package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkLogService;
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
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerReturnService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerSuppliedInService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.mcp.dal.dataobject.log.ErpAiMcpLogDO;
import cn.iocoder.yudao.module.mcp.enums.McpAuditStatusEnum;
import cn.iocoder.yudao.module.mcp.framework.config.McpToolRegistrationConfiguration;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditAspect;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpConfirmTokenService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.service.log.ErpAiMcpLogService;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 验收测试 1：Spring Security @PreAuthorize + McpAuditAspect 切面优先级与 FORBIDDEN 100% 审计留痕
 */
@SpringJUnitConfig(classes = McpToolSecurityAndAuditTest.TestConfig.class)
class McpToolSecurityAndAuditTest {

    @Configuration
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @EnableMethodSecurity(securedEnabled = true)
    @Import({
            McpAuditAspect.class,
            MemoryAndMasterTool.class,
            LaborCheckInTool.class,
            ReimburseTool.class,
            PurchaseAndStockTool.class,
            OwnerSuppliedTool.class,
            MachineAndEngineeringTool.class,
            FinanceQueryTool.class,
            BatchEngineTool.class,
            McpToolRegistrationConfiguration.class
    })
    static class TestConfig {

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
        McpConfirmTokenService mcpConfirmTokenService() {
            return mock(McpConfirmTokenService.class);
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
        ErpContractMapper erpContractMapper() {
            return mock(ErpContractMapper.class);
        }
    }

    @Autowired
    private SecurityFrameworkService ss;
    @Autowired
    private ErpAiMcpLogService mcpLogService;
    @Autowired
    private MemoryAndMasterTool memoryAndMasterTool;
    @Autowired
    private PurchaseAndStockTool purchaseAndStockTool;
    @Autowired
    private FinanceQueryTool financeQueryTool;
    @Autowired
    private ReimburseTool reimburseTool;
    @Autowired
    private BatchEngineTool batchEngineTool;
    @Autowired
    private ToolCallbackProvider toolCallbackProvider;

    @BeforeEach
    void setUp() {
        reset(ss, mcpLogService);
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
    void toolCallbackProvider_registersAllPhase1AndPhase2Tools() {
        ToolCallback[] callbacks = toolCallbackProvider.getToolCallbacks();
        List<String> names = Arrays.stream(callbacks)
                .map(cb -> cb.getToolDefinition().name())
                .toList();
        assertThat(names).containsExactlyInAnyOrder(
                "erp_memory_read",
                "erp_memory_upsert",
                "erp_search_entities",
                "erp_upsert_master_data",
                "erp_get_checkin_candidates",
                "erp_submit_daily_checkin",
                "erp_query_work_logs",
                "erp_create_reimburse_draft",
                "erp_query_reimburses",
                "erp_prepare_purchase_and_in",
                "erp_commit_purchase_in",
                "erp_query_stock_and_purchases",
                "erp_create_owner_supplied_in",
                "erp_create_owner_return",
                "erp_batch_record_machine_shifts",
                "erp_create_daily_measure_draft",
                "erp_create_change_order_draft",
                "erp_query_project_finance_overview",
                "erp_query_payables_and_receivables",
                "erp_batch_preview",
                "erp_batch_commit"
        );
    }

    @Test
    void preAuthorizeDeniedOnCommitPurchaseIn_throwsAccessDeniedAndLogsForbidden() {
        // 模拟受限角色未持有 erp:purchase-in:update-status
        Set<String> restrictedPerms = Set.of("erp:ai-memory:query", "erp:purchase-in:query");
        when(ss.hasPermission(anyString())).thenAnswer(inv -> restrictedPerms.contains(inv.getArgument(0)));

        assertThatThrownBy(() -> purchaseAndStockTool.erpCommitPurchaseIn("tk_dummy123", null))
                .isInstanceOf(AccessDeniedException.class);

        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService, times(1)).recordLogInNewTx(logCaptor.capture());
        ErpAiMcpLogDO recorded = logCaptor.getValue();
        assertThat(recorded.getToolName()).isEqualTo("erp_commit_purchase_in");
        assertThat(recorded.getModule()).isEqualTo("PURCHASE");
        assertThat(recorded.getStatus()).isEqualTo(McpAuditStatusEnum.FORBIDDEN.getCode());
        assertThat(recorded.getErrorCode()).isEqualTo(403);
    }

    @Test
    void preAuthorizeDeniedOnFinanceOverviewAndReimburse_logsForbidden() {
        // 仅授予 erp:project-cost:query，缺少 erp:report:profit:query 与 erp:reimburse:create
        Set<String> perms = Set.of("erp:project-cost:query");
        when(ss.hasPermission(anyString())).thenAnswer(inv -> perms.contains(inv.getArgument(0)));

        assertThatThrownBy(() -> financeQueryTool.erpQueryProjectFinanceOverview(1024L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> reimburseTool.erpCreateReimburseDraft(
                1024L, "2026-11-27", "张三", null, null, "FUEL",
                new java.math.BigDecimal("100"), null, "加油", "WECHAT",
                null, false, null, null))
                .isInstanceOf(AccessDeniedException.class);

        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService, times(2)).recordLogInNewTx(logCaptor.capture());
        assertThat(logCaptor.getAllValues())
                .extracting(ErpAiMcpLogDO::getToolName)
                .containsExactly("erp_query_project_finance_overview", "erp_create_reimburse_draft");
        assertThat(logCaptor.getAllValues())
                .extracting(ErpAiMcpLogDO::getStatus)
                .containsOnly(McpAuditStatusEnum.FORBIDDEN.getCode());
    }

    @Test
    void searchEntitiesWithoutTargetPermission_throwsAccessDeniedAndLogsForbidden() {
        // 持有 worker 查询权限，但不持有 supplier 查询权限
        Set<String> perms = Set.of("erp:worker:query");
        when(ss.hasPermission(anyString())).thenAnswer(inv -> perms.contains(inv.getArgument(0)));

        assertThatThrownBy(() -> memoryAndMasterTool.erpSearchEntities("SUPPLIER", "顺达五金", 1024L))
                .isInstanceOf(AccessDeniedException.class);

        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService, times(1)).recordLogInNewTx(logCaptor.capture());
        ErpAiMcpLogDO recorded = logCaptor.getValue();
        assertThat(recorded.getToolName()).isEqualTo("erp_search_entities");
        assertThat(recorded.getStatus()).isEqualTo(McpAuditStatusEnum.FORBIDDEN.getCode());
        assertThat(recorded.getErrorCode()).isEqualTo(403);
    }

    @Test
    void upsertMasterDataRejectsFinancialEntityTypeAndMissingPermission() {
        when(ss.hasPermission(anyString())).thenReturn(false);

        // 财务实体不在白名单内，返回 VALIDATION_ERROR
        var result = memoryAndMasterTool.erpUpsertMasterData("PAYMENT", "测试付款", null, null, null);
        assertThat(result.getStatus()).isEqualTo("VALIDATION_ERROR");

        // 无 erp:worker:create 权限调用 WORKER 新增 -> FORBIDDEN
        assertThatThrownBy(() -> memoryAndMasterTool.erpUpsertMasterData(
                "WORKER", "王五", null, "{\"idCard\":\"110101199001011234\"}", null))
                .isInstanceOf(AccessDeniedException.class);

        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService, times(2)).recordLogInNewTx(logCaptor.capture());
        assertThat(logCaptor.getAllValues().get(0).getStatus()).isEqualTo(McpAuditStatusEnum.VALIDATION_ERROR.getCode());
        assertThat(logCaptor.getAllValues().get(1).getStatus()).isEqualTo(McpAuditStatusEnum.FORBIDDEN.getCode());
    }

    @Test
    void batchEngineRejectsFinancialOperationAndLogsForbidden() {
        when(ss.hasPermission(anyString())).thenReturn(true);

        assertThatThrownBy(() -> batchEngineTool.erpBatchPreview(
                "FIN_PAYMENT_CREATE", 1024L, "[{\"amount\":100}]", "试图批量付款"))
                .isInstanceOf(AccessDeniedException.class);

        ArgumentCaptor<ErpAiMcpLogDO> logCaptor = ArgumentCaptor.forClass(ErpAiMcpLogDO.class);
        verify(mcpLogService, times(1)).recordLogInNewTx(logCaptor.capture());
        ErpAiMcpLogDO recorded = logCaptor.getValue();
        assertThat(recorded.getToolName()).isEqualTo("erp_batch_preview");
        assertThat(recorded.getModule()).isEqualTo("GENERAL");
        assertThat(recorded.getStatus()).isEqualTo(McpAuditStatusEnum.FORBIDDEN.getCode());
        assertThat(recorded.getErrorCode()).isEqualTo(403);
    }

}
