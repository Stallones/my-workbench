package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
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
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpConstructionLogService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngChangeOrderService;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPricingItemService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkLogService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkTypeService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.construction.service.report.ErpProjectProfitReportService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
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
    private ErpPurchaseInMapper purchaseInMapper;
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
        ReimburseTool reimburseTool = new ReimburseTool(
                reimburseService, workerService, mediaIngestService, idempotencyService);
        PurchaseAndStockTool purchaseAndStockTool = new PurchaseAndStockTool(
                purchaseOrderService, purchaseInService, purchaseInMapper, purchaseCatalogService,
                stockLedgerService, projectWarehouseMapper, finAttachmentMapper,
                mediaIngestService, idempotencyService, ss);
        OwnerSuppliedTool ownerSuppliedTool = new OwnerSuppliedTool(
                ownerSuppliedInService, ownerReturnService, pricingItemService, projectWarehouseMapper,
                finAttachmentMapper, memoryService, mediaIngestService, idempotencyService);
        MachineAndEngineeringTool machineAndEngineeringTool = new MachineAndEngineeringTool(
                machineShiftService, machineShiftMapper, machineService, dailyMeasureService,
                changeOrderService, pricingItemService, contractMapper, projectWarehouseMapper,
                memoryService, mediaIngestService, idempotencyService, constructionLogService);
        FinanceQueryTool financeQueryTool = new FinanceQueryTool(
                projectProfitReportService, projectCostService, payableQueryService, receivableService);

        gatewayTool = new ErpGatewayTool(
                catalog, ss, idempotencyService, new ObjectMapper(),
                memoryAndMasterTool, laborCheckInTool, reimburseTool, purchaseAndStockTool,
                ownerSuppliedTool, machineAndEngineeringTool, financeQueryTool);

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
                .contains("defaultDailyWage")
                .contains("`no`");
        String workerWriteSection = workerMd.substring(workerMd.indexOf("### `erp_write` 可写字段白名单"));
        assertThat(workerWriteSection).doesNotContain("| `status` | ");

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

        // 只写资源不允许查询
        McpToolResult writeOnlyQuery = gatewayTool.erpQuery("MACHINE_SHIFT", 2L, null, null, null);
        assertThat(writeOnlyQuery.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
    }

    @Test
    void write_blocksDisallowedFieldsAndFinancialRedlines() {
        // 1. 尝试篡改工人 status 或报销 paidAmount -> 字段白名单拦截 VALIDATION_ERROR
        McpToolResult workerStatusTamper = gatewayTool.erpWrite(
                "WORKER", "CREATE", null,
                McpIsoJsonSupport.toJsonNode("[{\"name\":\"张三\",\"idCard\":\"321102199001011234\",\"status\":0}]"), null);
        assertThat(workerStatusTamper.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(workerStatusTamper.getSummary()).contains("status").contains("白名单");

        McpToolResult paidTamper = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张三\",\"amount\":100,\"summary\":\"加班\",\"paidAmount\":100}"), null);
        assertThat(paidTamper.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(paidTamper.getSummary()).contains("paidAmount");

        // 2. 财务红线物理硬拦截 -> AccessDeniedException
        for (String forbiddenRes : List.of("FIN_PAYMENT", "OWNER_RECEIPT", "FIN_INVOICE", "PAYABLE", "FINANCE_OVERVIEW", "APPROVE_WORK_LOG")) {
            assertThatThrownBy(() -> gatewayTool.erpWrite(forbiddenRes, "CREATE", 2L, McpIsoJsonSupport.toJsonNode("[{}]"), null))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    void write_singleReimburseMismatchPreservesNeedConfirmAndPurchaseStopsAtStatus10() {
        // 1. 单条报销金额不符 -> 透传 NEED_CONFIRM
        McpToolResult mismatch = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"claimantName\":\"张伟\",\"amount\":500,\"ocrAmount\":328.5,\"summary\":\"加班餐\"}"),
                null);
        assertThat(mismatch.getStatus()).isEqualTo(McpToolResult.STATUS_NEED_CONFIRM);
        verify(reimburseService, never()).createReimburse(any());

        // 2. 单条采购入库 -> 直接生成待入库单 status=10（不签发 confirmToken，不自动审核入库）
        when(projectWarehouseMapper.selectDefaultByProjectId(2L))
                .thenReturn(ErpProjectWarehouseDO.builder().projectId(2L).warehouseId(20L).build());
        when(purchaseOrderService.createPurchaseOrder(any())).thenReturn(301L);
        ErpPurchaseOrderDO orderDO = new ErpPurchaseOrderDO();
        orderDO.setId(301L);
        orderDO.setProjectId(2L);
        orderDO.setContractId(0L);
        orderDO.setWarehouseId(20L);
        orderDO.setInvoiceType("NONE");
        when(purchaseOrderService.getPurchaseOrder(301L)).thenReturn(orderDO);
        when(purchaseInService.createPurchaseIn(any())).thenReturn(901L);
        ErpPurchaseInDO draftIn = new ErpPurchaseInDO();
        draftIn.setId(901L);
        draftIn.setNo("CGRK20261128001");
        draftIn.setStatus(ErpAuditStatus.PROCESS.getStatus());
        draftIn.setTotalPrice(new BigDecimal("1850.00"));
        when(purchaseInService.getPurchaseIn(901L)).thenReturn(draftIn);

        McpToolResult purchaseRes = gatewayTool.erpWrite(
                "PURCHASE_IN", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("[{\"supplierId\":2,\"declaredTotal\":1850,\"items\":[{\"itemName\":\"镀锌铁丝\",\"unit\":\"kg\",\"count\":100,\"purchasePrice\":12.5},{\"itemName\":\"膨胀螺栓\",\"unit\":\"盒\",\"count\":20,\"purchasePrice\":30}]}]"),
                null);
        assertThat(purchaseRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(purchaseRes.getConfirmToken()).isNull();
        assertThat(purchaseRes.getBizRef().getBizNo()).isEqualTo("CGRK20261128001");
        verify(purchaseOrderService).updatePurchaseOrderStatus(301L, ErpAuditStatus.APPROVE.getStatus());
        verify(purchaseInService, never()).updatePurchaseInStatus(anyLong(), anyInt());
    }

    @Test
    void write_batchWorkersAndSuppliersForceDisabledStatusAndAllowPartialSuccess() {
        when(workerService.createWorker(any(WorkerSaveReqVO.class))).thenReturn(1001L);
        WorkerRespVO workerResp = new WorkerRespVO();
        workerResp.setId(1001L);
        workerResp.setNo("GR001");
        workerResp.setName("张三");
        when(workerService.getWorkerVO(1001L)).thenReturn(workerResp);

        // 批次 2 行：第 1 行成功并强制停用(20)，第 2 行缺 idCard 失败，不回滚第 1 行
        String workerBatchJson = """
                [
                  {"name":"张三","idCard":"321102199001011234","defaultDailyWage":320},
                  {"name":"缺证工人"}
                ]
                """;
        McpToolResult batchWorkerRes = gatewayTool.erpWrite("WORKER", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(workerBatchJson), null);
        assertThat(batchWorkerRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(batchWorkerRes.getWarnings()).hasSize(1);

        ArgumentCaptor<WorkerSaveReqVO> workerCaptor = ArgumentCaptor.forClass(WorkerSaveReqVO.class);
        verify(workerService, times(1)).createWorker(workerCaptor.capture());
        assertThat(workerCaptor.getValue().getStatus()).isEqualTo(WorkerStatusEnum.DISABLED.getStatus());

        // 供应商新建走 createSupplier 且强制停用(1)
        when(supplierService.createSupplier(any(ErpSupplierSaveReqVO.class))).thenReturn(2001L);
        when(supplierService.getSupplier(2001L)).thenReturn(new ErpSupplierDO());
        McpToolResult supRes = gatewayTool.erpWrite("SUPPLIER", "CREATE", null, McpIsoJsonSupport.toJsonNode("{\"name\":\"新建材\"}"), null);
        assertThat(supRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        ArgumentCaptor<ErpSupplierSaveReqVO> supCaptor = ArgumentCaptor.forClass(ErpSupplierSaveReqVO.class);
        verify(supplierService).createSupplier(supCaptor.capture());
        assertThat(supCaptor.getValue().getStatus()).isEqualTo(CommonStatusEnum.DISABLE.getStatus());

        // 物料清单新建走 createPurchaseCatalog 且默认启用(0)
        when(purchaseCatalogService.createPurchaseCatalog(any())).thenReturn(3001L);
        when(purchaseCatalogService.getPurchaseCatalog(3001L)).thenReturn(new ErpPurchaseCatalogDO());
        McpToolResult catalogRes = gatewayTool.erpWrite(
                "CATALOG",
                "CREATE",
                null,
                McpIsoJsonSupport.toJsonNode("{\"name\":\"开平板\",\"supplierId\":1,\"unit\":\"t\"}"),
                null);
        assertThat(catalogRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);

        ArgumentCaptor<ErpPurchaseCatalogSaveReqVO> catalogCaptor =
                ArgumentCaptor.forClass(ErpPurchaseCatalogSaveReqVO.class);
        verify(purchaseCatalogService).createPurchaseCatalog(catalogCaptor.capture());
        assertThat(catalogCaptor.getValue().getStatus()).isEqualTo(CommonStatusEnum.ENABLE.getStatus());
    }

    @Test
    void write_batchMachineShiftAccumulatesAndRejectsExcessRowsWithoutRollback() {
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
        McpToolResult res = gatewayTool.erpWrite("MACHINE_SHIFT", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(shiftBatch), null);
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
                McpIsoJsonSupport.toJsonNode(overLimit), null);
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
        // 1. REIMBURSE 传入已下线字段 originalPayChannel / claimantType -> 被白名单拦截
        McpToolResult retiredPayChannel = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"expenseDate\":\"2026-12-05\",\"claimantName\":\"张三\",\"expenseCategory\":\"MEAL\",\"amount\":328.5,\"summary\":\"加班工作餐\",\"originalPayChannel\":\"WECHAT\"}"),
                null);
        assertThat(retiredPayChannel.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(retiredPayChannel.getSummary()).contains("originalPayChannel");

        McpToolResult retiredClaimantType = gatewayTool.erpWrite(
                "REIMBURSE", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"expenseDate\":\"2026-12-05\",\"claimantName\":\"张三\",\"claimantType\":\"WORKER\",\"expenseCategory\":\"MEAL\",\"amount\":100,\"summary\":\"加班餐\"}"),
                null);
        assertThat(retiredClaimantType.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(retiredClaimantType.getSummary()).contains("claimantType");

        // 2. WORK_LOG 传入已移除的 attendanceType=OVERTIME -> 被白名单拦截
        McpToolResult badAttendance = gatewayTool.erpWrite(
                "WORK_LOG", "CREATE", 2L,
                McpIsoJsonSupport.toJsonNode("{\"overrides\":[{\"workerName\":\"张三\",\"attendanceType\":\"OVERTIME\",\"overtimeHours\":3}]}"),
                null);
        assertThat(badAttendance.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(badAttendance.getSummary()).contains("OVERTIME");

        // 3. MACHINE 外租缺 supplierId 在 VALIDATE 预校验被拦截
        McpToolResult badMachineDryRun = gatewayTool.erpWrite(
                "MACHINE", "VALIDATE", null,
                McpIsoJsonSupport.toJsonNode("{\"name\":\"200型挖掘机\",\"ownershipType\":\"LEASED\",\"defaultDailyRate\":1200}"),
                null);
        assertThat(badMachineDryRun.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(badMachineDryRun.getSummary()).contains("supplierId");

        // 4. 无支付渠道、无报销人类型的批量报销清单直接写入成功（status=0 待审批）
        when(workerService.getWorkerPage(any())).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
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
                  {"expenseDate":"2026-12-04","claimantName":"李四","expenseCategory":"FUEL","amount":800,"summary":"工地皮卡加油"},
                  {"expenseDate":"2026-12-03","claimantName":"王五","expenseCategory":"PURCHASE_ADVANCE","amount":1250,"summary":"垫付水泥款"}
                ]
                """;
        McpToolResult batchRes = gatewayTool.erpWrite("REIMBURSE", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(batchReimburseJson), null);
        assertThat(batchRes.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> batchData = (Map<String, Object>) batchRes.getData();
        assertThat(batchData.get("successCount")).isEqualTo(3);
        assertThat(batchData.get("failedCount")).isEqualTo(0);
        assertThat((List<Long>) batchData.get("createdIds")).containsExactly(501L, 502L, 503L);
        verify(reimburseService, times(3)).createReimburse(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void constructionLog_supportsAiWriteAndQueryViaGateway() {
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
        McpToolResult writeRes = gatewayTool.erpWrite("CONSTRUCTION_LOG", "CREATE", 2L, McpIsoJsonSupport.toJsonNode(writeJson), null);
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

}
