package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable.ReceivableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitRespVO;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReceivableService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.report.ErpProjectProfitReportService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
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

    private FinanceQueryTool financeQueryTool;

    @BeforeEach
    void setUp() {
        financeQueryTool = new FinanceQueryTool(
                projectProfitReportService, projectCostService, payableQueryService, receivableService);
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

}
