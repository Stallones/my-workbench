package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpConstructionLogService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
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
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix.AttendanceMealMatrixRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealRecordSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord.MealSettlementSummaryRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.overview.ErpOverviewRespVO;
import cn.iocoder.yudao.module.erp.service.statistics.ErpOverviewService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerReturnService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerSuppliedInService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.service.stock.ErpWarehouseService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.AiMemoryContentRespVO;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIsoJsonSupport;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.service.memory.ErpAiMemoryService;
import cn.iocoder.yudao.module.mcp.tool.FinanceQueryTool;
import cn.iocoder.yudao.module.mcp.tool.LaborCheckInTool;
import cn.iocoder.yudao.module.mcp.tool.LaborMealTool;
import cn.iocoder.yudao.module.mcp.tool.MachineAndEngineeringTool;
import cn.iocoder.yudao.module.mcp.tool.MemoryAndMasterTool;
import cn.iocoder.yudao.module.mcp.tool.OwnerSuppliedTool;
import cn.iocoder.yudao.module.mcp.tool.PurchaseAndStockTool;
import cn.iocoder.yudao.module.mcp.tool.ReimburseTool;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验收测试：3 工具收敛网关（erp_schema / erp_query / erp_write）核心契约与安全白名单
 */
@ExtendWith(MockitoExtension.class)
class ErpGatewayToolTest {

    @Mock
    private SecurityFrameworkService ss;
    @Mock
    private McpIdempotencyService idempotencyService;
    @Mock
    private McpMediaIngestService mediaIngestService;
    @Mock
    private ErpAiMemoryService memoryService;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private ErpWorkTypeService workTypeService;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpPricingItemService pricingItemService;
    @Mock
    private ErpWarehouseService warehouseService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpMachineService machineService;
    @Mock
    private ErpWorkLogService workLogService;
    @Mock
    private ErpFinReimburseService reimburseService;
    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpPurchaseInService purchaseInService;
    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpFinAttachmentMapper finAttachmentMapper;
    @Mock
    private ErpOwnerSuppliedInService ownerSuppliedInService;
    @Mock
    private ErpOwnerReturnService ownerReturnService;
    @Mock
    private ErpMachineShiftService machineShiftService;
    @Mock
    private ErpMachineShiftMapper machineShiftMapper;
    @Mock
    private ErpEngDailyMeasureService dailyMeasureService;
    @Mock
    private ErpEngChangeOrderService changeOrderService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpProjectProfitReportService projectProfitReportService;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpPayableQueryService payableQueryService;
    @Mock
    private ErpFinReceivableService receivableService;
    @Mock
    private ErpConstructionLogService constructionLogService;
    @Mock
    private ErpMealRecordService mealRecordService;
    @Mock
    private ErpAttendanceMealMatrixService attendanceMealMatrixService;
    @Mock
    private ErpMeasurementService measurementService;
    @Mock
    private ErpOverviewService overviewService;

    private ErpResourceCatalog catalog;
    private ErpGatewayTool gatewayTool;

    @BeforeEach
    void setUp() {
        catalog = new ErpResourceCatalog();
        MemoryAndMasterTool memoryAndMasterTool = new MemoryAndMasterTool(
                memoryService, ss, idempotencyService, projectService, workerService,
                teamService, workTypeService, supplierService, purchaseCatalogService, pricingItemService,
                warehouseService, projectWarehouseMapper, machineService);
        LaborCheckInTool laborCheckInTool = new LaborCheckInTool(
                workLogService, memoryService, mediaIngestService, idempotencyService);
        LaborMealTool laborMealTool = new LaborMealTool(
                mealRecordService, attendanceMealMatrixService, memoryService, idempotencyService);
        ReimburseTool reimburseTool = new ReimburseTool(
                reimburseService, workerService, mediaIngestService, idempotencyService);
        PurchaseAndStockTool purchaseAndStockTool = new PurchaseAndStockTool(
                purchaseOrderService, purchaseInService, purchaseCatalogService,
                supplierService, stockLedgerService, projectWarehouseMapper,
                mediaIngestService, idempotencyService, ss);
        OwnerSuppliedTool ownerSuppliedTool = new OwnerSuppliedTool(
                ownerSuppliedInService, ownerReturnService, pricingItemService, projectWarehouseMapper,
                finAttachmentMapper, memoryService, mediaIngestService, idempotencyService);
        MachineAndEngineeringTool machineAndEngineeringTool = new MachineAndEngineeringTool(
                machineShiftService, machineShiftMapper, machineService, dailyMeasureService,
                changeOrderService, pricingItemService, contractMapper, projectWarehouseMapper,
                memoryService, mediaIngestService, idempotencyService, constructionLogService);
        FinanceQueryTool financeQueryTool = new FinanceQueryTool(
                projectProfitReportService, projectCostService, payableQueryService, receivableService,
                measurementService, overviewService);

        ObjectMapper objectMapper = new ObjectMapper();
        McpResourceHandlerRegistry handlerRegistry = McpResourceHandlerRegistry.defaultRegistry(
                objectMapper,
                memoryAndMasterTool, laborCheckInTool, laborMealTool, reimburseTool, purchaseAndStockTool,
                ownerSuppliedTool, machineAndEngineeringTool, financeQueryTool);
        McpWritePipeline writePipeline = new McpWritePipeline(
                catalog, ss, idempotencyService, objectMapper, handlerRegistry);
        gatewayTool = new ErpGatewayTool(
                catalog, ss, objectMapper, handlerRegistry, writePipeline);

        lenient().when(ss.hasPermission(anyString())).thenReturn(true);
        lenient().when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        lenient().when(mediaIngestService.ingestBatch(any(), anyString())).thenReturn(Collections.emptyList());
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void schema_returnsIndexAndDetailedManualWithoutExposingDangerousStatusField() {
        McpToolResult indexResult = gatewayTool.erpSchema(null);
        assertThat(indexResult.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> indexData = (Map<String, Object>) indexResult.getData();
        String indexMd = (String) indexData.get("markdown");
        assertThat(indexMd)
                .contains("WORKER")
                .contains("REIMBURSE")
                .contains("PURCHASE_IN")
                .contains("FINANCE_OVERVIEW");

        McpToolResult workerDetail = gatewayTool.erpSchema(List.of("WORKER"));
        assertThat(workerDetail.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> workerData = (Map<String, Object>) workerDetail.getData();
        String workerMd = (String) workerData.get("markdown");
        assertThat(workerMd)
                .contains("idCard")
                .contains("`no`")
                .doesNotContain("defaultDailyWage")
                .doesNotContain("bankAccount")
                .doesNotContain("taxType");
        String workerWriteSection = workerMd.substring(workerMd.indexOf("### `erp_write` 可写字段白名单"));
        assertThat(workerWriteSection).doesNotContain("| `status` | ");

        McpToolResult machineDetail = gatewayTool.erpSchema(List.of("MACHINE"));
        @SuppressWarnings("unchecked")
        String machineMd = (String) ((Map<String, Object>) machineDetail.getData()).get("markdown");
        assertThat(machineMd)
                .contains("仅CREATE")
                .doesNotContain("defaultDailyRate")
                .doesNotContain("fuelIncluded")
                .doesNotContain("repairIncluded");

        McpToolResult detailResult = gatewayTool.erpSchema(List.of("WORKER", "REIMBURSE"));
        assertThat(detailResult.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> detailData = (Map<String, Object>) detailResult.getData();
        String detailMd = (String) detailData.get("markdown");
        assertThat(detailMd)
                .contains("idCard")
                .contains("ocrAmount");

        // WORKER 与 REIMBURSE 的可写字段中严禁包含 status
        ErpResourceSpec workerSpec = catalog.get("WORKER");
        assertThat(workerSpec.getWriteFields())
                .extracting(ErpResourceSpec.FieldSpec::getName)
                .doesNotContain("status");
        ErpResourceSpec reimburseSpec = catalog.get("REIMBURSE");
        assertThat(reimburseSpec.getWriteFields())
                .extracting(ErpResourceSpec.FieldSpec::getName)
                .contains("machineId", "allowIncludedOverride")
                .doesNotContain("status");
    }

    @Test
    void query_routesMemoryAndPayableAndRejectsUnknownFilterKey() {
        when(memoryService.getContent(anyString())).thenReturn(new AiMemoryContentRespVO());
        McpToolResult memRes = gatewayTool.erpQuery("MEMORY", 2L, null, null, null);
        assertThat(memRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        verify(memoryService).getContent("project-2");

        McpToolResult payRes = gatewayTool.erpQuery("PAYABLE", 2L, McpIsoJsonSupport.toJsonNode("{\"supplierId\":15}"), null, null);
        assertThat(payRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        verify(payableQueryService).getPayablePage(any());
        verifyNoInteractions(receivableService);

        // 非白名单过滤参数必须被拦截
        McpToolResult badFilter = gatewayTool.erpQuery("WORKER", 2L, McpIsoJsonSupport.toJsonNode("{\"hackSql\":\"1=1\"}"), null, null);
        assertThat(badFilter.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(badFilter.getSummary()).contains("hackSql");

        // 已开放只读查询的原只写资源 MACHINE_SHIFT 现在可正常查询
        when(machineShiftService.getShiftPage(any())).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        McpToolResult shiftQuery = gatewayTool.erpQuery("MACHINE_SHIFT", 2L, null, null, null);
        assertThat(shiftQuery.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        // 未注册的未知资源不允许查询
        McpToolResult unknownQuery = gatewayTool.erpQuery("UNKNOWN_RESOURCE", null, null, null, null);
        assertThat(unknownQuery.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
    }

    @Test
    void write_blocksDisallowedFieldsAndFinancialRedlines() {
        // 1. 尝试篡改工人 status 或报销 paidAmount -> 字段白名单拦截 VALIDATION_ERROR
        McpToolResult workerStatusTamper = gatewayTool.erpWrite(
                "WORKER", "CREATE", null,
                McpIsoJsonSupport.toJsonNode("[{\"name\":\"张三\",\"idCard\":\"321102199001011234\",\"status\":0}]"),
                "idem-status-tamper");
        assertThat(workerStatusTamper.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(workerStatusTamper.getSummary()).contains("status").contains("白名单");

        McpToolResult paidTamper = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张三\",\"amount\":100,\"summary\":\"加班\",\"paidAmount\":100}"),
                "idem-paid-tamper");
        assertThat(paidTamper.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(paidTamper.getSummary()).contains("paidAmount");

        McpToolResult workerBankTamper = gatewayTool.erpWrite(
                "WORKER", "UPDATE", null,
                McpIsoJsonSupport.toJsonNode("{\"id\":1,\"name\":\"张三\",\"bankAccount\":\"6222020200112233445\"}"),
                "idem-bank-tamper");
        assertThat(workerBankTamper.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(workerBankTamper.getSummary()).contains("bankAccount").contains("白名单");

        McpToolResult machineOwnershipTamper = gatewayTool.erpWrite(
                "MACHINE", "UPDATE", null,
                McpIsoJsonSupport.toJsonNode("{\"id\":14,\"name\":\"挖掘机\",\"ownershipType\":\"OWNED\"}"),
                "idem-ownership-tamper");
        assertThat(machineOwnershipTamper.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(machineOwnershipTamper.getSummary()).contains("ownershipType").contains("CREATE");

        // 2. 财务红线物理硬拦截 -> AccessDeniedException
        for (String forbiddenRes : List.of("FIN_PAYMENT", "OWNER_RECEIPT", "FIN_INVOICE", "PAYABLE", "FINANCE_OVERVIEW", "APPROVE_WORK_LOG")) {
            assertThatThrownBy(() -> gatewayTool.erpWrite(forbiddenRes, "CREATE", 2L, McpIsoJsonSupport.toJsonNode("[{}]"), null))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void write_singleReimburseMismatchPreservesNeedConfirmAndPurchaseStopsAtStatus10() {
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-single"));

        // 1. 单条报销金额不符 -> 透传 NEED_CONFIRM
        McpToolResult mismatch = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张伟\",\"amount\":500,\"ocrAmount\":328.5,\"summary\":\"加班餐\"}"),
                "idem-reimburse-mismatch");
        assertThat(mismatch.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);
        verify(reimburseService, never()).createReimburse(any());

        // 2. 单条采购 -> 仅生成待审核采购订单 status=10（不自动审批、不生成入库单）
        when(projectWarehouseMapper.selectDefaultByProjectId(2L))
                .thenReturn(ErpProjectWarehouseDO.builder().projectId(2L).warehouseId(20L).build());
        when(purchaseOrderService.createPurchaseOrder(any(), eq(true))).thenReturn(301L);
        ErpPurchaseOrderDO orderDO = new ErpPurchaseOrderDO();
        orderDO.setId(301L);
        orderDO.setNo("CGDD20261128001");
        orderDO.setProjectId(2L);
        orderDO.setContractId(0L);
        orderDO.setWarehouseId(20L);
        orderDO.setInvoiceType("NONE");
        orderDO.setStatus(ErpAuditStatus.PROCESS.getStatus());
        orderDO.setTotalPrice(new BigDecimal("1850.00"));
        when(purchaseOrderService.getPurchaseOrder(301L)).thenReturn(orderDO);

        McpToolResult purchaseRes = gatewayTool.erpWrite(
                "PURCHASE_IN", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("[{\"supplierId\":2,\"declaredTotal\":1850,\"items\":[{\"itemName\":\"镀锌铁丝\",\"unit\":\"kg\",\"count\":100,\"purchasePrice\":12.5},{\"itemName\":\"膨胀螺栓\",\"unit\":\"盒\",\"count\":20,\"purchasePrice\":30}]}]"),
                "idem-purchase-create");
        assertThat(purchaseRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(purchaseRes.getConfirmToken()).isNull();
        assertThat(purchaseRes.getBizRef().getBizType()).isEqualTo("PURCHASE_ORDER");
        assertThat(purchaseRes.getBizRef().getBizId()).isEqualTo(301L);
        assertThat(purchaseRes.getBizRef().getBizNo()).isEqualTo("CGDD20261128001");
        @SuppressWarnings("unchecked")
        Map<String, Object> legacyData = (Map<String, Object>) purchaseRes.getData();
        assertThat(legacyData.get("actualResource")).isEqualTo("PURCHASE_ORDER");
        assertThat(legacyData).containsKeys("items", "totalProductPrice", "totalTaxPrice", "mediaUrls");
        assertThat((List<?>) legacyData.get("items")).hasSize(2);
        verify(purchaseOrderService, never()).updatePurchaseOrderStatus(anyLong(), anyInt());
        verifyNoInteractions(purchaseInService);

        McpToolResult compactRes = gatewayTool.erpWrite(
                "PURCHASE_ORDER", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"supplierId\":2,\"declaredTotal\":1850,\"items\":[{\"itemName\":\"镀锌铁丝\",\"unit\":\"kg\",\"count\":100,\"purchasePrice\":12.5},{\"itemName\":\"膨胀螺栓\",\"unit\":\"盒\",\"count\":20,\"purchasePrice\":30}]}"),
                "idem-purchase-order-compact", true);
        assertThat(compactRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> compactData = (Map<String, Object>) compactRes.getData();
        assertThat(compactData).containsOnlyKeys(
                "orderId", "orderNo", "actualResource", "status", "lineCount",
                "totalCount", "totalPrice", "fileUrl", "mediaUrls");
        assertThat(compactData.get("actualResource")).isEqualTo("PURCHASE_ORDER");

        McpToolResult batchAliasRes = gatewayTool.erpWrite(
                "PURCHASE_IN", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("[{\"supplierId\":2,\"declaredTotal\":1500,\"items\":[{\"itemName\":\"镀锌铁丝\",\"unit\":\"kg\",\"count\":100,\"purchasePrice\":15}]},{\"supplierId\":2,\"declaredTotal\":350,\"items\":[{\"itemName\":\"焊条\",\"unit\":\"箱\",\"count\":2,\"purchasePrice\":175}]}]"),
                "idem-purchase-alias-batch");
        assertThat(batchAliasRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> batchData = (Map<String, Object>) batchAliasRes.getData();
        assertThat(batchData.get("actualResource")).isEqualTo("PURCHASE_ORDER");
        assertThat(batchData.get("successCount")).isEqualTo(2);
    }

    @Test
    void write_idempotencyKey_claimsReservationWithFingerprintAndCompletesAfterSuccess() {
        when(idempotencyService.claimReservation(eq("erp_write"), eq("idem-write-1"), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-1"));
        when(workerService.getWorkerPage(any())).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        when(reimburseService.createReimburse(any())).thenReturn(601L);
        ReimburseRespVO created = new ReimburseRespVO();
        created.setId(601L);
        created.setNo("BX601");
        created.setStatus(0);
        when(reimburseService.getReimburse(601L)).thenReturn(created);

        McpToolResult result = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张三\",\"amount\":100,\"summary\":\"测试\"}"),
                "idem-write-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        ArgumentCaptor<String> fingerprintCaptor = ArgumentCaptor.forClass(String.class);
        verify(idempotencyService).claimReservation(eq("erp_write"), eq("idem-write-1"), fingerprintCaptor.capture());
        assertThat(fingerprintCaptor.getValue()).hasSize(64);
        verify(idempotencyService).completeReservation(eq("erp_write"), eq("idem-write-1"),
                eq(fingerprintCaptor.getValue()), eq("tok-1"), eq(result));
        verify(idempotencyService, never()).releaseReservation(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void write_idempotencyHit_returnsCachedResultWithoutBusinessWrite() {
        McpToolResult cached = McpToolResult.ok(
                "幂等命中",
                new McpToolResult.BizRef("REIMBURSE", 777L, "BX777"),
                Map.of("id", 777L));
        cached.setStatus(McpToolResult.STATUS_IDEMPOTENT_HIT);
        when(idempotencyService.claimReservation(eq("erp_write"), eq("idem-hit-1"), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.completed(cached));

        McpToolResult result = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张三\",\"amount\":100,\"summary\":\"测试\"}"),
                "idem-hit-1");

        assertThat(result).isSameAs(cached);
        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_IDEMPOTENT_HIT);
        verifyNoInteractions(reimburseService, workerService);
        verify(idempotencyService, never()).completeReservation(
                anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void write_idempotencyFingerprint_bindsResourceActionProjectAndPayload() {
        when(idempotencyService.claimReservation(eq("erp_write"), eq("idem-fp-1"), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-a"),
                        McpIdempotencyService.ReservationClaim.acquired("tok-b"));
        when(workerService.getWorkerPage(any())).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        when(reimburseService.createReimburse(any())).thenReturn(701L, 702L);
        when(reimburseService.getReimburse(anyLong())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            ReimburseRespVO vo = new ReimburseRespVO();
            vo.setId(id);
            vo.setNo("BX" + id);
            vo.setStatus(0);
            return vo;
        });

        gatewayTool.erpWrite("REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张三\",\"amount\":100,\"summary\":\"测试\"}"),
                "idem-fp-1");
        gatewayTool.erpWrite("REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张三\",\"amount\":101,\"summary\":\"测试\"}"),
                "idem-fp-1");

        ArgumentCaptor<String> fingerprintCaptor = ArgumentCaptor.forClass(String.class);
        verify(idempotencyService, times(2)).claimReservation(
                eq("erp_write"), eq("idem-fp-1"), fingerprintCaptor.capture());
        assertThat(fingerprintCaptor.getAllValues().get(0))
                .isNotEqualTo(fingerprintCaptor.getAllValues().get(1));
    }

    @Test
    void write_idempotencyKey_allRowsValidationFailedReleasesReservation() {
        when(idempotencyService.claimReservation(eq("erp_write"), eq("idem-fail-1"), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-f"));

        McpToolResult result = gatewayTool.erpWrite(
                "WORKER", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("[{\"name\":\"甲\"},{\"name\":\"乙\"}]"),
                "idem-fail-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        verify(idempotencyService).releaseReservation(eq("erp_write"), eq("idem-fail-1"), anyString(), eq("tok-f"));
        verify(idempotencyService, never()).completeReservation(
                anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void write_missingIdempotencyKey_rejectsRealWriteWithoutMutatingBusinessData() {
        McpToolResult result = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张三\",\"amount\":100,\"summary\":\"测试\"}"),
                null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(result.getSummary()).contains("idempotencyKey");
        verifyNoInteractions(reimburseService, workerService, idempotencyService);
    }

    @Test
    void validate_reimburseClaimantIdOnly_passesConditionalSchema() {
        McpToolResult result = gatewayTool.erpWrite(
                "REIMBURSE", "VALIDATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantId\":88,\"amount\":100,\"summary\":\"加班餐\"}"),
                null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getSummary()).contains("预校验通过");
    }

    @Test
    void validate_reimburseThirdPartyRequiresManualName() {
        McpToolResult missingName = gatewayTool.erpWrite(
                "REIMBURSE", "VALIDATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantType\":\"OTHER\",\"claimantId\":88,\"amount\":100,\"summary\":\"临时用餐\"}"),
                null);
        assertThat(missingName.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(missingName.getSummary()).contains("claimantName");

        McpToolResult valid = gatewayTool.erpWrite(
                "REIMBURSE", "VALIDATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantType\":\"OTHER\",\"claimantName\":\"张三\",\"amount\":100,\"summary\":\"临时用餐\"}"),
                null);
        assertThat(valid.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
    }

    @Test
    void write_batchWorkersAndSuppliersForceDisabledStatusAndAllowPartialSuccess() {
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-batch"));
        when(workerService.createWorker(any(WorkerSaveReqVO.class))).thenReturn(1001L);
        WorkerRespVO workerResp = new WorkerRespVO();
        workerResp.setId(1001L);
        workerResp.setNo("GR001");
        workerResp.setName("张三");
        when(workerService.getWorkerVO(1001L)).thenReturn(workerResp);

        // 批次 2 行：第 1 行成功并强制停用(20)，第 2 行缺 idCard 失败，不回滚第 1 行
        String workerBatchJson = """
                [
                  {"name":"张三","idCard":"321102199001011234","mobile":"13800138000"},
                  {"name":"缺证工人"}
                ]
                """;
        McpToolResult batchWorkerRes = gatewayTool.erpWrite(
                "WORKER", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(workerBatchJson),
                "idem-worker-batch");
        assertThat(batchWorkerRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(batchWorkerRes.getWarnings()).hasSize(1);

        ArgumentCaptor<WorkerSaveReqVO> workerCaptor = ArgumentCaptor.forClass(WorkerSaveReqVO.class);
        verify(workerService, times(1)).createWorker(workerCaptor.capture());
        assertThat(workerCaptor.getValue().getStatus()).isEqualTo(WorkerStatusEnum.DISABLED.getStatus());
        assertThat(workerCaptor.getValue().getDefaultDailyWage()).isNull();
        assertThat(workerCaptor.getValue().getBankAccount()).isNull();
        assertThat(workerCaptor.getValue().getTaxType()).isNull();

        // 供应商新建走 createSupplier 且强制停用(1)
        when(supplierService.createSupplier(any(ErpSupplierSaveReqVO.class))).thenReturn(2001L);
        when(supplierService.getSupplier(2001L)).thenReturn(new ErpSupplierDO());
        McpToolResult supRes = gatewayTool.erpWrite(
                "SUPPLIER", "CREATE", null, McpIsoJsonSupport.toJsonNode("{\"name\":\"新建材\"}"),
                "idem-supplier-create");
        assertThat(supRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        ArgumentCaptor<ErpSupplierSaveReqVO> supCaptor = ArgumentCaptor.forClass(ErpSupplierSaveReqVO.class);
        verify(supplierService).createSupplier(supCaptor.capture());
        assertThat(supCaptor.getValue().getStatus()).isEqualTo(CommonStatusEnum.DISABLE.getStatus());
        assertThat(supCaptor.getValue().getTaxNo()).isNull();
        assertThat(supCaptor.getValue().getTaxPercent()).isNull();
        assertThat(supCaptor.getValue().getBankAccount()).isNull();

        // 物料清单新建走 createPurchaseCatalog 且外部新增默认停用(1)
        when(purchaseCatalogService.createPurchaseCatalog(any())).thenReturn(3001L);
        when(purchaseCatalogService.getPurchaseCatalog(3001L)).thenReturn(new ErpPurchaseCatalogDO());
        McpToolResult catalogRes = gatewayTool.erpWrite(
                "CATALOG",
                "CREATE",
                null,
                McpIsoJsonSupport.toJsonNode("{\"name\":\"开平板\",\"supplierId\":1,\"unit\":\"t\"}"),
                "idem-catalog-create");
        assertThat(catalogRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        ArgumentCaptor<ErpPurchaseCatalogSaveReqVO> catalogCaptor =
                ArgumentCaptor.forClass(ErpPurchaseCatalogSaveReqVO.class);
        verify(purchaseCatalogService).createPurchaseCatalog(catalogCaptor.capture());
        assertThat(catalogCaptor.getValue().getStatus()).isEqualTo(CommonStatusEnum.DISABLE.getStatus());
        assertThat(catalogCaptor.getValue().getRefUnitPrice()).isNull();
        assertThat(catalogCaptor.getValue().getDefaultTaxPercent()).isNull();
        assertThat(catalogCaptor.getValue().getDefaultInvoiceType()).isNull();
    }

    @Test
    void write_batchMachineShiftAccumulatesAndRejectsExcessRowsWithoutRollback() {
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-shift"));
        MachineRespVO m = new MachineRespVO();
        m.setId(14L);
        m.setDefaultDailyRate(new BigDecimal("1200"));
        when(machineService.getMachine(14L)).thenReturn(m);

        List<ErpMachineShiftDO> liveRows = new ArrayList<>();
        when(machineShiftMapper.selectListByMachineAndDate(eq(14L), any(LocalDate.class)))
                .thenAnswer(inv -> new ArrayList<>(liveRows));
        when(machineShiftService.batchCreateShifts(anyList())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            List<MachineShiftSaveReqVO> vos = inv.getArgument(0);
            for (MachineShiftSaveReqVO vo : vos) {
                ErpMachineShiftDO d = new ErpMachineShiftDO();
                d.setMachineId(vo.getMachineId());
                d.setShiftDays(vo.getShiftDays());
                liveRows.add(d);
            }
            return List.of(500L + liveRows.size());
        });
        MachineShiftRespVO respVO = new MachineShiftRespVO();
        respVO.setId(501L);
        respVO.setNo("TB20261128001");
        respVO.setStatus(0);
        when(machineShiftService.getShift(anyLong())).thenReturn(respVO);

        // 第 1 行 0.6 天成功，第 2 行 0.6 天累计 1.2 天且未确认加班 -> 第 2 行失败、第 1 行保留
        String shiftBatch = """
                [
                  {"machineId":14,"shiftDays":0.6,"workDate":"2026-11-28"},
                  {"machineId":14,"shiftDays":0.6,"workDate":"2026-11-28"}
                ]
                """;
        McpToolResult res = gatewayTool.erpWrite(
                "MACHINE_SHIFT", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(shiftBatch),
                "idem-shift-batch");
        assertThat(res.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) res.getData();
        assertThat(data.get("successCount")).isEqualTo(1);
        assertThat(data.get("failedCount")).isEqualTo(1);

        // 超过 100 行直接拦截
        List<Map<String, Object>> overLimit = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            overLimit.add(Map.of("name", "W" + i, "idCard", "32110219900101" + String.format("%04d", i)));
        }
        McpToolResult overRes = gatewayTool.erpWrite(
                "WORKER", "CREATE", null,
                McpIsoJsonSupport.toJsonNode(overLimit),
                "idem-worker-over-limit");
        assertThat(overRes.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(overRes.getSummary()).contains("100");
    }

    @Test
    @SuppressWarnings("unchecked")
    void contractFixes_listModeWorkTypeStatusFiltersFinanceProjectionAndDryRun() {
        // 1. erp_schema INDEX 包含 serverDate、conventions、WORK_TYPE 及状态字典
        McpToolResult indexRes = gatewayTool.erpSchema(null);
        Map<String, Object> indexData = (Map<String, Object>) indexRes.getData();
        assertThat(indexData.get("serverDate")).isEqualTo(LocalDate.now().toString());
        assertThat(indexData.get("conventions")).isInstanceOf(Map.class);
        assertThat((String) indexData.get("markdown")).contains("WORK_TYPE").contains("readFilters");

        // 2. WORKER 空过滤（Map {} / JSON 字符串 / null）一律进入 LIST 模式，绝不报 AMBIGUOUS
        WorkerRespVO w1 = new WorkerRespVO();
        w1.setId(1L);
        w1.setName("王一");
        WorkerRespVO w2 = new WorkerRespVO();
        w2.setId(2L);
        w2.setName("李二");
        when(workerService.getWorkerPage(any())).thenReturn(new PageResult<>(List.of(w1, w2), 20L));

        McpToolResult listObjRes = gatewayTool.erpQuery("WORKER", null, McpIsoJsonSupport.toJsonNode(Map.of("status", 0)), 2, 2);
        assertThat(listObjRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> listData = (Map<String, Object>) listObjRes.getData();
        assertThat(listData.get("mode")).isEqualTo("LIST");
        assertThat(listData).doesNotContainKey("matchedCount");
        assertThat((List<?>) listData.get("items")).hasSize(2);
        assertThat(listData.get("total")).isEqualTo(20L);
        assertThat(listData.get("pageNo")).isEqualTo(2);
        assertThat(listData.get("pageSize")).isEqualTo(2);

        // 3. filtersJson 同时接受带空格 JSON 字符串与紧凑 JSON 字符串；SEARCH 不再双份返回 item，AMBIGUOUS 不再双份返回 data.items
        McpToolResult strExactRes = gatewayTool.erpQuery("WORKER", null, McpIsoJsonSupport.toJsonNode("{\"keyword\": \"王一\", \"status\": 0}"), 1, 5);
        assertThat(strExactRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> exactData = (Map<String, Object>) strExactRes.getData();
        assertThat(exactData).doesNotContainKey("item");
        assertThat((List<Map<String, Object>>) exactData.get("items")).hasSize(2);
        assertThat(((List<Map<String, Object>>) exactData.get("items")).get(0).get("name")).isEqualTo("王一");
        assertThat(exactData.get("matchedCount")).isEqualTo(20L);

        McpToolResult strAmbigRes = gatewayTool.erpQuery("WORKER", null, McpIsoJsonSupport.toJsonNode("{\"keyword\":\"王\",\"status\":0}"), 1, 5);
        assertThat(strAmbigRes.getStatus()).isEqualTo(McpToolResult.STATUS_AMBIGUOUS);
        assertThat(strAmbigRes.getCandidates()).hasSize(2);
        assertThat((Map<String, Object>) strAmbigRes.getData()).doesNotContainKey("items");

        // 3b. CHECKIN_CANDIDATE 仅返回 data.items，不双份返回 data.candidates
        WorkLogCheckInCandidateRespVO cand = new WorkLogCheckInCandidateRespVO();
        cand.setWorkerId(1L);
        cand.setWorkerName("王一");
        when(workLogService.getCheckInCandidates(eq(2L), any(LocalDate.class))).thenReturn(List.of(cand));
        McpToolResult candRes = gatewayTool.erpQuery("CHECKIN_CANDIDATE", 2L, null, 1, 10);
        Map<String, Object> candData = (Map<String, Object>) candRes.getData();
        assertThat((List<?>) candData.get("items")).hasSize(1);
        assertThat(candData).doesNotContainKeys("candidates", "totalCandidates");

        // 4. WORK_TYPE 工种字典查询返回 defaultDailyWage
        WorkTypeRespVO wt = new WorkTypeRespVO();
        wt.setId(5L);
        wt.setCode("MUJ");
        wt.setName("木工");
        wt.setStatus(0);
        wt.setDefaultDailyWage(new BigDecimal("350"));
        when(workTypeService.getWorkTypePage(any())).thenReturn(new PageResult<>(List.of(wt), 1L));

        McpToolResult wtRes = gatewayTool.erpQuery("WORK_TYPE", null, McpIsoJsonSupport.toJsonNode(Map.of("status", 0)), 1, 10);
        assertThat(wtRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> wtData = (Map<String, Object>) wtRes.getData();
        List<Map<String, Object>> wtItems = (List<Map<String, Object>>) wtData.get("items");
        assertThat(wtItems).hasSize(1);
        assertThat(wtItems.get(0).get("defaultDailyWage")).isEqualTo(new BigDecimal("350"));

        // 5. FINANCE_OVERVIEW schema 枚举 + fields 裁剪 + 非法键 warnings
        ErpResourceSpec financeSpec = catalog.get("FINANCE_OVERVIEW");
        assertThat(financeSpec.getReadFilters().get(0).getEnumValues())
                .contains("summary", "referenceGrossProfitWithStock", "payableBalance");

        ProjectProfitRespVO profit = new ProjectProfitRespVO();
        profit.setProjectId(2L);
        profit.setProjectNo("PRJ002");
        profit.setProjectName("测试项目");
        profit.setTotalCost(new BigDecimal("1000"));
        profit.setReferenceGrossProfitWithStock(new BigDecimal("500"));
        when(projectProfitReportService.getProjectProfit(2L)).thenReturn(profit);

        McpToolResult finRes = gatewayTool.erpQuery(
                "FINANCE_OVERVIEW", 2L, McpIsoJsonSupport.toJsonNode(Map.of("fields", List.of("summary", "不存在的字段XYZ"), "recentCostLimit", 0)), null, null);
        assertThat(finRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(finRes.getWarnings()).hasSize(1);
        assertThat(finRes.getWarnings().get(0)).contains("不存在的字段XYZ").contains("referenceGrossProfitWithStock");
        Map<String, Object> finData = (Map<String, Object>) finRes.getData();
        assertThat(finData).containsKeys("projectId", "projectName", "totalCost", "referenceGrossProfitWithStock");
        assertThat(finData).doesNotContainKey("sixCategoryCosts");
        verify(projectCostService, never()).getProjectCostPage(any());

        // 6. PAYABLE 传 Map 过滤 status + sourceType，返回 totalUnpaidAmount 与 items/total 外壳
        PayableRespVO pay = new PayableRespVO();
        pay.setSourceNo("CGRK001");
        pay.setUnpaidAmount(new BigDecimal("500"));
        PayableSummaryRespVO paySum = new PayableSummaryRespVO();
        paySum.setUnpaidAmount(new BigDecimal("12740"));
        when(payableQueryService.getPayablePage(any())).thenReturn(new PageResult<>(List.of(pay), 5L));
        when(payableQueryService.getSummary(any())).thenReturn(List.of(paySum));

        McpToolResult payRes = gatewayTool.erpQuery(
                "PAYABLE", 2L, McpIsoJsonSupport.toJsonNode(Map.of("status", 0, "sourceType", "PURCHASE_IN")), 1, 3);
        Map<String, Object> payData = (Map<String, Object>) payRes.getData();
        assertThat((List<?>) payData.get("items")).hasSize(1);
        assertThat(payData.get("total")).isEqualTo(5L);
        assertThat(payData.get("pageSize")).isEqualTo(3);
        assertThat((BigDecimal) payData.get("totalUnpaidAmount")).isEqualByComparingTo("12740");
        assertThat((BigDecimal) payData.get("pageUnpaidPayableAmount")).isEqualByComparingTo("500");

        // 6b. STOCK 过滤 ownerType=A 时标注 summaryScope=filtered 与 appliedFilters
        ErpStockSummaryRespVO stockSummary = new ErpStockSummaryRespVO();
        stockSummary.setAMaterialCount(2L);
        stockSummary.setBMaterialCount(0L);
        stockSummary.setBValuationAmount(BigDecimal.ZERO);
        when(stockLedgerService.getProjectStockPage(any())).thenReturn(new PageResult<>(List.of(new ErpStockDO()), 1L));
        when(stockLedgerService.getStockSummary(any())).thenReturn(stockSummary);

        McpToolResult stockRes = gatewayTool.erpQuery("STOCK", 2L, McpIsoJsonSupport.toJsonNode(Map.of("ownerType", "A")), 1, 10);
        Map<String, Object> stockData = (Map<String, Object>) stockRes.getData();
        Map<String, Object> stockSumMap = (Map<String, Object>) stockData.get("stockSummary");
        assertThat(stockSumMap.get("summaryScope")).isEqualTo("filtered");
        assertThat((Map<String, Object>) stockSumMap.get("appliedFilters")).containsEntry("ownerType", "A");

        // 7. erp_write action=VALIDATE 执行 dry-run 预校验（发现缺少 idCard，不落库；补全后通过）
        McpToolResult badDryRun = gatewayTool.erpWrite(
                "WORKER", "VALIDATE", null, McpIsoJsonSupport.toJsonNode(Map.of("name", "无证测试")), null);
        assertThat(badDryRun.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(badDryRun.getSummary()).contains("idCard");
        verify(workerService, never()).createWorker(any());

        McpToolResult okDryRun = gatewayTool.erpWrite(
                "WORKER", "VALIDATE", null, McpIsoJsonSupport.toJsonNode(Map.of("name", "合格工人", "idCard", "321102199001011234", "entryDate", "2026-11-28")), null);
        assertThat(okDryRun.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(((Map<String, Object>) okDryRun.getData()).get("valid")).isEqualTo(true);
        verify(workerService, never()).createWorker(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void write_enforcesSyncedWhitelistForReimburseWorkLogMachineAndSupportsBatchReimburse() {
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-whitelist"));

        // 1. REIMBURSE 传入已下线字段 originalPayChannel -> 被白名单拦截
        McpToolResult retiredPayChannel = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"expenseDate\":\"2026-12-05\",\"claimantName\":\"张三\",\"expenseCategory\":\"MEAL\",\"amount\":328.5,\"summary\":\"加班工作餐\",\"originalPayChannel\":\"WECHAT\"}"),
                "idem-retired-pay-channel");
        assertThat(retiredPayChannel.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(retiredPayChannel.getSummary()).contains("originalPayChannel");

        McpToolResult invalidClaimantType = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"expenseDate\":\"2026-12-05\",\"claimantName\":\"张三\",\"claimantType\":\"THIRD_PARTY\",\"expenseCategory\":\"MEAL\",\"amount\":100,\"summary\":\"加班餐\"}"),
                "idem-invalid-claimant-type");
        assertThat(invalidClaimantType.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(invalidClaimantType.getSummary()).contains("claimantType").contains("OTHER");

        // 2. WORK_LOG 传入已移除的 attendanceType=OVERTIME -> 被白名单拦截
        McpToolResult badAttendance = gatewayTool.erpWrite(
                "WORK_LOG", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"overrides\":[{\"workerName\":\"张三\",\"attendanceType\":\"OVERTIME\",\"overtimeHours\":3}]}"),
                "idem-retired-attendance");
        assertThat(badAttendance.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(badAttendance.getSummary()).contains("OVERTIME");

        // 3. MACHINE 外租缺 supplierId 在 VALIDATE 预校验被拦截
        McpToolResult badMachineDryRun = gatewayTool.erpWrite(
                "MACHINE", "VALIDATE", null,
                McpIsoJsonSupport.toJsonNode("{\"name\":\"200型挖掘机\",\"ownershipType\":\"LEASED\"}"),
                null);
        assertThat(badMachineDryRun.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(badMachineDryRun.getSummary()).contains("supplierId");

        // 3.1 MACHINE UPDATE 预校验不再误报缺 supplierId（归属与供应商仅 CREATE 可传）
        McpToolResult machineUpdateDryRun = gatewayTool.erpWrite(
                "MACHINE", "VALIDATE", null,
                McpIsoJsonSupport.toJsonNode("{\"id\":14,\"name\":\"200型挖掘机改名\"}"),
                null);
        assertThat(machineUpdateDryRun.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        // 4. 无支付渠道的批量报销清单直接写入成功；显式 OTHER 保留手写第三方身份
        WorkerRespVO sameNameWorker = new WorkerRespVO();
        sameNameWorker.setId(99L);
        sameNameWorker.setName("张三");
        when(workerService.getWorkerPage(any())).thenReturn(new PageResult<>(List.of(sameNameWorker), 1L));
        when(reimburseService.createReimburse(any())).thenReturn(501L, 502L, 503L);
        when(reimburseService.getReimburse(anyLong())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO vo =
                    new cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseRespVO();
            vo.setId(id);
            vo.setNo("BX" + id);
            vo.setStatus(0);
            return vo;
        });

        String batchReimburseJson = """
                [
                  {"expenseDate":"2026-12-05","claimantName":"张三","expenseCategory":"MEAL","amount":328.5,"summary":"加班工作餐"},
                  {"expenseDate":"2026-12-04","claimantType":"OTHER","claimantName":"张三","expenseCategory":"FUEL","amount":800,"summary":"工地皮卡加油","machineId":88,"allowIncludedOverride":true,"remark":"租赁合同约定不含油"},
                  {"expenseDate":"2026-12-03","claimantName":"王五","expenseCategory":"PURCHASE_ADVANCE","amount":1250,"summary":"垫付水泥款"}
                ]
                """;
        McpToolResult batchRes = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(batchReimburseJson),
                "idem-reimburse-batch");
        assertThat(batchRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> batchData = (Map<String, Object>) batchRes.getData();
        assertThat(batchData.get("successCount")).isEqualTo(3);
        assertThat(batchData.get("failedCount")).isEqualTo(0);
        assertThat((List<Long>) batchData.get("createdIds")).containsExactly(501L, 502L, 503L);
        ArgumentCaptor<ReimburseSaveReqVO> reimburseCaptor =
                ArgumentCaptor.forClass(ReimburseSaveReqVO.class);
        verify(reimburseService, times(3)).createReimburse(reimburseCaptor.capture());
        List<ReimburseSaveReqVO> savedReimburseReqs = reimburseCaptor.getAllValues();
        assertThat(savedReimburseReqs.get(1).getClaimantType()).isEqualTo("OTHER");
        assertThat(savedReimburseReqs.get(1).getClaimantId()).isNull();
        assertThat(savedReimburseReqs.get(1).getMachineId()).isEqualTo(88L);
        assertThat(savedReimburseReqs.get(1).getAllowIncludedOverride()).isTrue();
        assertThat(savedReimburseReqs.get(1).getRemark()).isEqualTo("租赁合同约定不含油");
    }

    @Test
    @SuppressWarnings("unchecked")
    void write_batchRuntimeFailure_marksAmbiguousAndKeepsIdempotencyReservation() {
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-ambiguous"));
        when(workerService.getWorkerPage(any())).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        when(reimburseService.createReimburse(any())).thenReturn(701L, 702L);
        when(reimburseService.getReimburse(anyLong())).thenAnswer(inv -> {
            Long id = inv.getArgument(0);
            if (id == 702L) {
                throw new IllegalStateException("创建后回查失败");
            }
            ReimburseRespVO vo = new ReimburseRespVO();
            vo.setId(id);
            vo.setNo("BX" + id);
            vo.setStatus(0);
            return vo;
        });

        String batchReimburseJson = """
                [
                  {"expenseDate":"2026-12-05","claimantName":"张三","expenseCategory":"MEAL","amount":100,"summary":"第一笔"},
                  {"expenseDate":"2026-12-04","claimantName":"李四","expenseCategory":"OTHER","amount":200,"summary":"结果不确定"}
                ]
                """;
        McpToolResult result = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(batchReimburseJson),
                "idem-reimburse-ambiguous");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_AMBIGUOUS);
        assertThat(result.getSummary()).contains("严禁换新幂等键重试");
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("successCount")).isEqualTo(1);
        assertThat(data.get("failedCount")).isEqualTo(1);
        assertThat(data.get("ambiguousCount")).isEqualTo(1);
        List<Map<String, Object>> rowResults = (List<Map<String, Object>>) data.get("rowResults");
        assertThat(rowResults).extracting(item -> item.get("status"))
                .containsExactly("OK", McpToolResult.STATUS_AMBIGUOUS);
        assertThat(result.getWarnings()).singleElement().asString().contains("严禁换新幂等键重试");
        verify(idempotencyService, never()).completeReservation(
                anyString(), anyString(), anyString(), anyString(), any());
        verify(idempotencyService, never()).releaseReservation(
                anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void write_machineUpdate_preservesOwnershipBillingAndStatus() {
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-machine-update"));
        MachineRespVO existing = new MachineRespVO();
        existing.setId(14L);
        existing.setNo("JX001");
        existing.setName("200型挖掘机");
        existing.setModel("PC200-8");
        existing.setPlateOrSerial("苏A12345");
        existing.setOwnershipType("LEASED");
        existing.setSupplierId(2L);
        existing.setBillingUnit("DAY");
        existing.setDefaultDailyRate(new BigDecimal("1200"));
        existing.setFuelIncluded(true);
        existing.setRepairIncluded(true);
        existing.setStatus(1);
        existing.setRemark("原备注");
        when(machineService.getMachine(14L)).thenReturn(existing);

        McpToolResult res = gatewayTool.erpWrite(
                "MACHINE", "UPDATE", null,
                McpIsoJsonSupport.toJsonNode("{\"id\":14,\"name\":\"200型挖掘机改名\",\"remark\":\"新备注\"}"),
                "idem-machine-update");
        assertThat(res.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        ArgumentCaptor<MachineSaveReqVO> captor = ArgumentCaptor.forClass(MachineSaveReqVO.class);
        verify(machineService).updateMachine(captor.capture());
        MachineSaveReqVO vo = captor.getValue();
        assertThat(vo.getId()).isEqualTo(14L);
        assertThat(vo.getName()).isEqualTo("200型挖掘机改名");
        assertThat(vo.getModel()).isEqualTo("PC200-8");
        assertThat(vo.getPlateOrSerial()).isEqualTo("苏A12345");
        assertThat(vo.getOwnershipType()).isEqualTo("LEASED");
        assertThat(vo.getSupplierId()).isEqualTo(2L);
        assertThat(vo.getBillingUnit()).isEqualTo("DAY");
        assertThat(vo.getStatus()).isNull();
        assertThat(vo.getDefaultDailyRate()).isNull();
        assertThat(vo.getFuelIncluded()).isNull();
        assertThat(vo.getRepairIncluded()).isNull();
        assertThat(vo.getRemark()).isEqualTo("新备注");
    }

    @Test
    @SuppressWarnings("unchecked")
    void constructionLog_supportsAiWriteAndQueryViaGateway() {
        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-construction-log"));
        when(constructionLogService.createConstructionLog(any())).thenReturn(777L);
        ConstructionLogRespVO saved = new ConstructionLogRespVO();
        saved.setId(777L);
        saved.setProjectId(2L);
        saved.setLogNo("HFL-WX-2026-001");
        saved.setLogDate(LocalDate.of(2026, 12, 9));
        saved.setEngineeringName("亨峰隆 车间钢架平台");
        saved.setConstructionUnit("湖北万兴建安有限公司");
        saved.setDailyArrivalText("1. 阀门 3 台");
        saved.setMaterialCount(1);
        saved.setSourceType("AI");
        when(constructionLogService.getConstructionLog(777L)).thenReturn(saved);

        String writeJson = "{\"projectId\":2,\"logDate\":\"2026-12-09\",\"workerCount\":12,\"managerCount\":3,\"weatherTypes\":[\"SUNNY\",\"CLOUDY\"],\"tempMin\":\"18\",\"tempMax\":\"24\",\"todayWorkSummary\":\"主立柱切割完成\"}";
        McpToolResult writeRes = gatewayTool.erpWrite(
                "CONSTRUCTION_LOG", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(writeJson),
                "idem-construction-log");
        assertThat(writeRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> writeData = (Map<String, Object>) writeRes.getData();
        assertThat(writeData.get("constructionLogId")).isEqualTo(777L);
        assertThat(writeData.get("pdfUrl")).isEqualTo("/admin-api/erp/construction-log/export-pdf?id=777");

        ArgumentCaptor<ConstructionLogSaveReqVO> captor = ArgumentCaptor.forClass(ConstructionLogSaveReqVO.class);
        verify(constructionLogService).createConstructionLog(captor.capture());
        assertThat(captor.getValue().getSourceType()).isEqualTo("AI");
        assertThat(captor.getValue().getWeatherTypes()).containsExactly("SUNNY", "CLOUDY");

        when(constructionLogService.getConstructionLogPage(any()))
                .thenReturn(new PageResult<>(List.of(saved), 1L));
        McpToolResult queryRes = gatewayTool.erpQuery("CONSTRUCTION_LOG", 2L, McpIsoJsonSupport.toJsonNode("{\"logNo\":\"HFL\"}"), 1, 10);
        assertThat(queryRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> queryData = (Map<String, Object>) queryRes.getData();
        assertThat(queryData.get("total")).isEqualTo(1L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void newlyAddedAndOpenedResources_workEndToEndThroughGateway() {
        // 1. MEAL_RECORD VALIDATE + CREATE + QUERY
        McpToolResult validateOk = gatewayTool.erpWrite(
                "MEAL_RECORD", "VALIDATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"mealDate\":\"2026-12-23\",\"mealType\":\"LUNCH\",\"unitPrice\":25,\"workerNames\":[\"张三\"]}"),
                null);
        assertThat(validateOk.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        when(idempotencyService.claimReservation(anyString(), anyString(), anyString()))
                .thenReturn(McpIdempotencyService.ReservationClaim.acquired("tok-meal"));
        MealRecordCandidateRespVO candidate = new MealRecordCandidateRespVO();
        candidate.setWorkerId(11L);
        candidate.setWorkerName("张三");
        when(mealRecordService.getCandidates(eq(2L), any())).thenReturn(List.of(candidate));
        when(mealRecordService.saveMealRecord(any())).thenReturn(301L);
        MealRecordRespVO mealResp = new MealRecordRespVO();
        mealResp.setId(301L);
        mealResp.setNo("CF20261223001");
        mealResp.setStatus(0);
        when(mealRecordService.getMealRecord(301L)).thenReturn(mealResp);
        McpToolResult mealWrite = gatewayTool.erpWrite(
                "MEAL_RECORD", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"mealDate\":\"2026-12-23\",\"mealType\":\"LUNCH\",\"unitPrice\":25,\"workerNames\":[\"张三\"]}"),
                "idem-meal-1");
        assertThat(mealWrite.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        verify(mealRecordService, never()).confirmMealRecord(any());
        verify(mealRecordService, never()).saveAndConfirmMealRecord(any());

        when(mealRecordService.getMealRecordPage(any())).thenReturn(new PageResult<>(List.of(mealResp), 1L));
        when(mealRecordService.getMealRecordSummary(any())).thenReturn(new MealRecordSummaryRespVO());
        assertThat(gatewayTool.erpQuery("MEAL_RECORD", 2L, null, 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);

        // 2. MEAL_SETTLEMENT & ATTENDANCE_MEAL_MATRIX
        when(mealRecordService.getMealSettlementPage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        when(mealRecordService.getMealSettlementSummary(any())).thenReturn(new MealSettlementSummaryRespVO());
        assertThat(gatewayTool.erpQuery("MEAL_SETTLEMENT", 2L, null, 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);

        AttendanceMealMatrixRespVO matrix = new AttendanceMealMatrixRespVO();
        matrix.setProjectId(2L);
        matrix.setSelectedMonth("2026-12");
        matrix.setHasRecords(false);
        when(attendanceMealMatrixService.getMonthlyMatrix(2L, "2026-12")).thenReturn(matrix);
        assertThat(gatewayTool.erpQuery("ATTENDANCE_MEAL_MATRIX", 2L, McpIsoJsonSupport.toJsonNode("{\"month\":\"2026-12\"}"), 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);

        // 3. 5 newly opened read resources
        when(ownerSuppliedInService.getOwnerSuppliedInPage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        when(ownerReturnService.getOwnerReturnPage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        when(machineShiftService.getShiftPage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        when(dailyMeasureService.getDailyMeasurePage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        when(changeOrderService.getChangeOrderPage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        assertThat(gatewayTool.erpQuery("OWNER_SUPPLIED_IN", 2L, McpIsoJsonSupport.toJsonNode("{\"status\":10}"), 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);
        assertThat(gatewayTool.erpQuery("OWNER_RETURN", 2L, McpIsoJsonSupport.toJsonNode("{\"status\":10}"), 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);
        assertThat(gatewayTool.erpQuery("MACHINE_SHIFT", 2L, McpIsoJsonSupport.toJsonNode("{\"status\":0}"), 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);
        assertThat(gatewayTool.erpQuery("DAILY_MEASURE", 2L, McpIsoJsonSupport.toJsonNode("{\"status\":0}"), 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);
        assertThat(gatewayTool.erpQuery("CHANGE_ORDER", 2L, McpIsoJsonSupport.toJsonNode("{\"title\":\"抽水\"}"), 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);

        // 4. MEASUREMENT, OVERVIEW_TODO & PAYABLE(sourceType=MEAL_SETTLEMENT)
        when(measurementService.getMeasurementPage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        assertThat(gatewayTool.erpQuery("MEASUREMENT", 2L, McpIsoJsonSupport.toJsonNode("{\"periodYm\":\"2026-12\"}"), 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);

        ErpOverviewRespVO overview = new ErpOverviewRespVO();
        overview.setTodos(List.of());
        overview.setProjects(List.of());
        when(overviewService.getOverview(2L)).thenReturn(overview);
        assertThat(gatewayTool.erpQuery("OVERVIEW_TODO", 2L, null, 1, 10).getStatus())
                .isEqualTo(McpToolResult.STATUS_OK);

        when(payableQueryService.getPayablePage(any())).thenReturn(new PageResult<>(List.of(), 0L));
        when(payableQueryService.getSummary(any())).thenReturn(List.of());
        McpToolResult payableMeal = gatewayTool.erpQuery(
                "PAYABLE", 2L, McpIsoJsonSupport.toJsonNode("{\"sourceType\":\"MEAL_SETTLEMENT\"}"), 1, 10);
        assertThat(payableMeal.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
    }

}
