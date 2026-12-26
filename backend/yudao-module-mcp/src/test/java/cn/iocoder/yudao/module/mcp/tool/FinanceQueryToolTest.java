package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement.MeasurementRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpMeasurementService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.report.ErpProjectProfitReportService;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.overview.ErpOverviewRespVO;
import cn.iocoder.yudao.module.erp.service.statistics.ErpOverviewService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 验收测试 5：财务只读查询工具（仅读查询，零写操作）
 */
@ExtendWith(MockitoExtension.class)
class FinanceQueryToolTest {

    @Mock
    private ErpProjectProfitReportService projectProfitReportService;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpPayableQueryService payableQueryService;
    @Mock
    private ErpFinReceivableService receivableService;
    @Mock
    private ErpMeasurementService measurementService;
    @Mock
    private ErpOverviewService overviewService;

    private FinanceQueryTool financeQueryTool;

    @BeforeEach
    void setUp() {
        financeQueryTool = new FinanceQueryTool(
                projectProfitReportService, projectCostService, payableQueryService,
                receivableService, measurementService, overviewService);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryProjectFinanceOverview_returnsReadOnlyMetricsWithZeroWrites() {
        ProjectProfitRespVO profit = new ProjectProfitRespVO();
        profit.setProjectId(1024L);
        profit.setProjectNo("PRJ1024");
        profit.setProjectName("东区市政改造");
        profit.setApprovedOutputAmount(new BigDecimal("500000.00"));
        profit.setLaborCost(new BigDecimal("100000.00"));
        profit.setMaterialCost(new BigDecimal("200000.00"));
        profit.setMachineCost(new BigDecimal("50000.00"));
        profit.setExpenseCost(new BigDecimal("10000.00"));
        profit.setTaxCost(new BigDecimal("5000.00"));
        profit.setOtherCost(new BigDecimal("5000.00"));
        profit.setTotalCost(new BigDecimal("370000.00"));
        profit.setInvestedGrossProfit(new BigDecimal("130000.00"));
        profit.setEndingStockValuation(new BigDecimal("40000.00"));
        profit.setReferenceGrossProfitWithStock(new BigDecimal("170000.00"));
        profit.setPayableBalance(new BigDecimal("25000.00"));
        profit.setReceivableBalance(new BigDecimal("60000.00"));
        when(projectProfitReportService.getProjectProfit(1024L)).thenReturn(profit);

        ProjectCostRespVO costItem = new ProjectCostRespVO();
        costItem.setId(1L);
        costItem.setCostType("MATERIAL");
        costItem.setAmount(new BigDecimal("1850.00"));
        when(projectCostService.getProjectCostPage(any())).thenReturn(new PageResult<>(List.of(costItem), 1L));

        McpToolResult result = financeQueryTool.erpQueryProjectFinanceOverview(1024L);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getSummary()).contains("东区市政改造").contains("500000.00").contains("170000.00");
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("totalCost")).isEqualTo(new BigDecimal("370000.00"));
        assertThat(data.get("endingStockValuation")).isEqualTo(new BigDecimal("40000.00"));

        verify(projectProfitReportService, times(1)).getProjectProfit(1024L);
        verify(projectCostService, times(1)).getProjectCostPage(any());
        verifyNoMoreInteractions(projectProfitReportService, projectCostService);
        verifyNoInteractions(payableQueryService, receivableService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryPayablesAndReceivables_returnsReadOnlyLedgersWithZeroWrites() {
        PayableRespVO payable = new PayableRespVO();
        payable.setSourceType("PURCHASE_IN");
        payable.setSourceNo("CGRK001");
        payable.setUnpaidAmount(new BigDecimal("1850.00"));
        PayableSummaryRespVO sumRow = new PayableSummaryRespVO();
        sumRow.setUnpaidAmount(new BigDecimal("12740.00"));
        when(payableQueryService.getPayablePage(any())).thenReturn(new PageResult<>(List.of(payable), 5L));
        when(payableQueryService.getSummary(any())).thenReturn(List.of(sumRow));

        ReceivableRespVO receivable = new ReceivableRespVO();
        receivable.setNo("YS001");
        receivable.setUnreceivedAmount(new BigDecimal("60000.00"));
        when(receivableService.getReceivablePage(any())).thenReturn(new PageResult<>(List.of(receivable), 1L));

        McpToolResult result = financeQueryTool.erpQueryPayablesAndReceivables(1024L, 15L, "BOTH");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat((BigDecimal) data.get("totalUnpaidAmount")).isEqualByComparingTo("12740.00");
        assertThat((BigDecimal) data.get("pageUnpaidPayableAmount")).isEqualByComparingTo("1850.00");
        assertThat((BigDecimal) data.get("totalUnreceivedAmount")).isEqualByComparingTo("60000.00");
        assertThat((BigDecimal) data.get("pageUnreceivedReceivableAmount")).isEqualByComparingTo("60000.00");

        verify(payableQueryService, times(1)).getPayablePage(any());
        verify(payableQueryService, times(1)).getSummary(any());
        verify(receivableService, times(1)).getReceivablePage(any());
        verifyNoMoreInteractions(payableQueryService, receivableService);
        verifyNoInteractions(projectProfitReportService, projectCostService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryMeasurements_mapsFiltersAndReturnsPageEnvelope() {
        MeasurementRespVO m = new MeasurementRespVO();
        m.setId(3001L);
        m.setPeriodYm("2026-11");
        m.setStatus(20);
        when(measurementService.getMeasurementPage(any()))
                .thenReturn(new PageResult<>(List.of(m), 1L));

        McpToolResult result = financeQueryTool.erpQueryMeasurements(
                1024L, 12L, "2026-11", 20, "APPROVED",
                "2026-11-01", "2026-11-30", 1, 200);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("total")).isEqualTo(1L);
        assertThat(data.get("pageNo")).isEqualTo(1);
        assertThat(data.get("pageSize")).isEqualTo(100);
        assertThat((List<MeasurementRespVO>) data.get("items")).containsExactly(m);

        ArgumentCaptor<MeasurementPageReqVO> captor = ArgumentCaptor.forClass(MeasurementPageReqVO.class);
        verify(measurementService).getMeasurementPage(captor.capture());
        MeasurementPageReqVO req = captor.getValue();
        assertThat(req.getProjectId()).isEqualTo(1024L);
        assertThat(req.getContractId()).isEqualTo(12L);
        assertThat(req.getPeriodYm()).isEqualTo("2026-11");
        assertThat(req.getStatus()).isEqualTo(20);
        assertThat(req.getStage()).isEqualTo("APPROVED");
        assertThat(req.getMeasureDate()).containsExactly(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        verifyNoMoreInteractions(measurementService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryOverviewTodos_returnsTodayKpiTodosAndActiveProjects() {
        ErpOverviewRespVO overview = new ErpOverviewRespVO();
        overview.setToday("2026-11-30");
        overview.setProjectId(1024L);
        ErpOverviewRespVO.Kpi kpi = new ErpOverviewRespVO.Kpi();
        kpi.setProjectTotal(5L);
        kpi.setProjectActive(3L);
        kpi.setProjectNotStarted(1L);
        kpi.setWorkerActive(40L);
        kpi.setTodayAttendance(28);
        kpi.setMonthPurchaseInCount(6L);
        kpi.setMonthPurchaseInAmount(new BigDecimal("18500.00"));
        kpi.setMonthShiftDays(new BigDecimal("12.5"));
        kpi.setMonthDailyMeasureAmount(new BigDecimal("96000.00"));
        overview.setKpi(kpi);

        ErpOverviewRespVO.StockSummary stock = new ErpOverviewRespVO.StockSummary();
        stock.setOwnerAItemCount(10L);
        stock.setOwnerBItemCount(22L);
        overview.setStock(stock);

        ErpOverviewRespVO.TodoItem todo1 = new ErpOverviewRespVO.TodoItem();
        todo1.setKey("WORK_LOG_PENDING");
        todo1.setCount(2L);
        ErpOverviewRespVO.TodoItem todo2 = new ErpOverviewRespVO.TodoItem();
        todo2.setKey("PAYROLL_DRAFT");
        todo2.setCount(1L);
        todo2.setExtraGlobalCount(3L);
        overview.setTodos(List.of(todo1, todo2));

        ErpOverviewRespVO.ProjectItem project = new ErpOverviewRespVO.ProjectItem();
        project.setId(1024L);
        project.setName("东区市政改造");
        project.setStatus(10);
        overview.setProjects(List.of(project));

        when(overviewService.getOverview(1024L)).thenReturn(overview);

        McpToolResult result = financeQueryTool.erpQueryOverviewTodos(1024L);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("today")).isEqualTo("2026-11-30");
        assertThat(data.get("pendingTodoTotal")).isEqualTo(3L);
        assertThat((List<ErpOverviewRespVO.TodoItem>) data.get("todos")).hasSize(2);
        assertThat((List<ErpOverviewRespVO.ProjectItem>) data.get("activeProjects")).containsExactly(project);
        Map<String, Object> kpiMap = (Map<String, Object>) data.get("kpi");
        assertThat(kpiMap.get("projectActive")).isEqualTo(3L);
        assertThat(kpiMap.get("todayAttendance")).isEqualTo(28);
        assertThat(kpiMap.get("monthPurchaseInAmount")).isEqualTo(new BigDecimal("18500.00"));
        assertThat(kpiMap.get("monthShiftDays")).isEqualTo(new BigDecimal("12.5"));
        assertThat(kpiMap.get("monthDailyMeasureAmount")).isEqualTo(new BigDecimal("96000.00"));
        verify(overviewService, times(1)).getOverview(1024L);
        verifyNoMoreInteractions(overviewService);
    }

    @Test
    void legacyFourArgConstructor_guardsNullServicesGracefully() {
        FinanceQueryTool legacyTool = new FinanceQueryTool(
                projectProfitReportService, projectCostService, payableQueryService, receivableService);

        assertThat(legacyTool.erpQueryMeasurements(1024L, null, null, null, null, null, null, 1, 20).getStatus())
                .isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(legacyTool.erpQueryOverviewTodos(1024L).getStatus())
                .isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
    }

}
