package cn.iocoder.yudao.module.erp.construction.service.report;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.report.vo.ProjectProfitSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.report.ErpProjectProfitReportMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.report.ErpProjectProfitReportMapper.HistoricalPaymentHeaderRow;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.report.ErpProjectProfitReportMapper.HistoricalPaymentItemRow;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.report.ErpProjectProfitReportMapper.ProjectAmountRow;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.report.ErpProjectProfitReportMapper.ProjectCostRow;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.report.ErpProjectProfitReportMapper.ProjectDocRow;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpPayableQueryService;
import cn.iocoder.yudao.module.erp.construction.enums.ProjectTypeEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@link ErpProjectProfitReportServiceImpl} 的单元测试
 *
 * 覆盖：6 类成本与毛利润公式、产值为 0 时毛利率为 null、
 * 含期末库存参考毛利加法、历史付款未归属金额汇总。
 */
@ExtendWith(MockitoExtension.class)
class ErpProjectProfitReportServiceImplTest {

    private static final Long PROJECT_ID = 1L;

    @Mock
    private ErpProjectMapper projectMapper;
    @Mock
    private ErpProjectProfitReportMapper reportMapper;
    @Mock
    private ErpPayableQueryService payableQueryService;

    @InjectMocks
    private ErpProjectProfitReportServiceImpl reportService;

    @Test
    void getProjectProfit_shouldAssembleSixCostsAndGrossProfit() {
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(project());
        stubAllAggregatesEmpty();

        when(reportMapper.selectOwnerContractAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "1000000")));
        when(reportMapper.selectApprovedOutputAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "500000")));
        when(reportMapper.selectMeasurementDeductionAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "20000")));
        when(reportMapper.selectRetentionBalanceAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "10000")));
        when(reportMapper.selectCostAmounts(anyCollection())).thenReturn(List.of(
                cost(PROJECT_ID, "LABOR", "100000"),
                cost(PROJECT_ID, "MATERIAL", "200000"),
                cost(PROJECT_ID, "MACHINE", "50000"),
                cost(PROJECT_ID, "EXPENSE", "10000"),
                cost(PROJECT_ID, "TAX", "5000"),
                cost(PROJECT_ID, "OTHER", "5000"),
                // 历史保留类型不计入 6 类有效成本
                cost(PROJECT_ID, "SUBCONTRACT", "999999"),
                cost(PROJECT_ID, "REWORK", "888888")));
        when(reportMapper.selectEndingStockValuations(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "40000")));
        when(reportMapper.selectReceivableBalances(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "60000")));
        when(payableQueryService.sumUnpaidDetailByProject(anyCollection()))
                .thenReturn(new ErpPayableQueryService.UnpaidByProjectResult(
                        Map.of(PROJECT_ID, new BigDecimal("25000")), Set.of()));
        // 实收 = CASH 银行实收净额 320000 + 其他收入 10000
        when(reportMapper.selectNetCashReceivedAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "320000")));
        when(reportMapper.selectOtherEntryReceivedAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "10000")));
        when(reportMapper.selectAllocatedPaidAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "150000")));
        when(reportMapper.selectFallbackItemPaidAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "30000")));
        // 旧统一付款无分摊且明细无项目时，按付款单头项目兜底
        when(reportMapper.selectHeaderProjectPaidAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "5000")));
        when(reportMapper.selectOtherEntryPaidAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "15000")));
        when(reportMapper.selectProportionalPaidProjectIds(anyCollection()))
                .thenReturn(Collections.emptyList());
        // 历史采购付款回填：20,000 全部归属本项目
        when(reportMapper.selectApprovedHistoricalPaymentHeaders())
                .thenReturn(List.of(historicalHeader(900L, "20000")));
        when(reportMapper.selectApprovedHistoricalPaymentItems())
                .thenReturn(List.of(historicalItem(900L, PROJECT_ID, "20000")));
        when(reportMapper.selectHistoricalPaymentDocProjects(anyCollection()))
                .thenReturn(Collections.emptyList());

        ProjectProfitRespVO vo = reportService.getProjectProfit(PROJECT_ID);

        assertThat(vo.getProjectNo()).isEqualTo("PRJ001");
        assertThat(vo.getProjectName()).isEqualTo("测试项目");
        assertThat(vo.getProjectStatus()).isEqualTo(10);
        assertThat(vo.getOwnerContractAmount()).isEqualTo(new BigDecimal("1000000.000000"));
        assertThat(vo.getApprovedOutputAmount()).isEqualTo(new BigDecimal("500000.000000"));
        assertThat(vo.getDeductionAmount()).isEqualTo(new BigDecimal("20000.000000"));
        assertThat(vo.getRetentionBalanceAmount()).isEqualTo(new BigDecimal("10000.000000"));
        assertThat(vo.getDeductionAndRetentionAmount()).isEqualTo(new BigDecimal("30000.000000"));
        assertThat(vo.getLaborCost()).isEqualTo(new BigDecimal("100000.000000"));
        assertThat(vo.getMaterialCost()).isEqualTo(new BigDecimal("200000.000000"));
        assertThat(vo.getMachineCost()).isEqualTo(new BigDecimal("50000.000000"));
        assertThat(vo.getExpenseCost()).isEqualTo(new BigDecimal("10000.000000"));
        assertThat(vo.getTaxCost()).isEqualTo(new BigDecimal("5000.000000"));
        assertThat(vo.getOtherCost()).isEqualTo(new BigDecimal("5000.000000"));
        assertThat(vo.getTotalCost()).isEqualTo(new BigDecimal("370000.000000"));
        // 投入口径毛利 = 500000 - 370000
        assertThat(vo.getInvestedGrossProfit()).isEqualTo(new BigDecimal("130000.000000"));
        assertThat(vo.getInvestedGrossProfitRate()).isEqualTo(new BigDecimal("0.260000"));
        assertThat(vo.getEndingStockValuation()).isEqualTo(new BigDecimal("40000.000000"));
        // 含期末库存参考毛利 = 130000 + 40000
        assertThat(vo.getReferenceGrossProfitWithStock()).isEqualTo(new BigDecimal("170000.000000"));
        assertThat(vo.getReworkMemoAmount()).isEqualTo(new BigDecimal("0.000000"));
        assertThat(vo.getReceivableBalance()).isEqualTo(new BigDecimal("60000.000000"));
        assertThat(vo.getPayableBalance()).isEqualTo(new BigDecimal("25000.000000"));
        // 实收 300000 + 20000 + 10000 = 330000；
        // 实付 150000 + 30000 + 5000 + 15000 + 历史 20000 = 220000
        assertThat(vo.getReceivedAmount()).isEqualTo(new BigDecimal("330000.000000"));
        assertThat(vo.getPaidAmount()).isEqualTo(new BigDecimal("220000.000000"));
        assertThat(vo.getNetCashFlow()).isEqualTo(new BigDecimal("110000.000000"));
        assertThat(vo.getCrossProjectEstimated()).isFalse();
    }

    @Test
    void getProjectProfit_zeroOutput_shouldReturnNullGrossProfitRate() {
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(project());
        stubAllAggregatesEmpty();
        when(reportMapper.selectCostAmounts(anyCollection()))
                .thenReturn(List.of(cost(PROJECT_ID, "MATERIAL", "1000")));

        ProjectProfitRespVO vo = reportService.getProjectProfit(PROJECT_ID);

        assertThat(vo.getApprovedOutputAmount()).isEqualTo(new BigDecimal("0.000000"));
        assertThat(vo.getTotalCost()).isEqualTo(new BigDecimal("1000.000000"));
        assertThat(vo.getInvestedGrossProfit()).isEqualTo(new BigDecimal("-1000.000000"));
        assertThat(vo.getInvestedGrossProfitRate()).isNull();
        assertThat(vo.getReferenceGrossProfitWithStock()).isEqualTo(new BigDecimal("-1000.000000"));
    }

    @Test
    void getProjectProfitSummary_shouldKeepUnattributedHistoricalPayment() {
        when(projectMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(reportMapper.selectApprovedHistoricalPaymentHeaders()).thenReturn(List.of(
                historicalHeader(900L, "1000"),
                historicalHeader(901L, "500")));
        when(reportMapper.selectApprovedHistoricalPaymentItems()).thenReturn(List.of(
                // 400 可归属项目 1，100 原单缺失
                historicalItem(900L, PROJECT_ID, "400"),
                historicalItem(900L, null, "100")));
        // 901 无明细，回退 erp_project_doc 手工归属项目 2
        when(reportMapper.selectHistoricalPaymentDocProjects(anyCollection()))
                .thenReturn(List.of(historicalDoc(901L, 2L)));

        ProjectProfitSummaryRespVO summary =
                reportService.getProjectProfitSummary(new ProjectProfitPageReqVO());

        assertThat(summary.getProjectCount()).isZero();
        // 900: 1000 - 400 - 100 = 500 未归属；100 无项目；合计 600
        assertThat(summary.getUnattributedHistoricalPaymentAmount())
                .isEqualTo(new BigDecimal("600.000000"));
        assertThat(summary.getTotalEndingStockValuation()).isEqualTo(new BigDecimal("0.000000"));
        assertThat(summary.getReferenceGrossProfitNote()).contains("非会计净利润");
    }

    @Test
    void getProjectProfit_proportionalAllocation_shouldMarkCrossProjectEstimated() {
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(project());
        stubAllAggregatesEmpty();
        when(reportMapper.selectProportionalPaidProjectIds(anyCollection()))
                .thenReturn(List.of(PROJECT_ID));

        ProjectProfitRespVO vo = reportService.getProjectProfit(PROJECT_ID);

        assertThat(vo.getCrossProjectEstimated()).isTrue();
    }

    @Test
    void getProjectProfit_shouldExposeLeftoverWarningPayableEstimateAndReworkClaim() {
        ErpProjectDO project = project();
        project.setStatus(20);
        when(projectMapper.selectById(PROJECT_ID)).thenReturn(project);
        stubAllAggregatesEmpty();
        when(reportMapper.selectEndingStockValuations(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "100")));
        when(reportMapper.selectReworkMemoAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "500")));
        when(reportMapper.selectReworkClaimAmounts(anyCollection()))
                .thenReturn(List.of(amount(PROJECT_ID, "200")));
        when(payableQueryService.sumUnpaidDetailByProject(anyCollection()))
                .thenReturn(new ErpPayableQueryService.UnpaidByProjectResult(
                        Map.of(PROJECT_ID, new BigDecimal("300")), Set.of(PROJECT_ID)));

        ProjectProfitRespVO vo = reportService.getProjectProfit(PROJECT_ID);

        assertThat(vo.getLeftoverStockWarning()).isTrue();
        assertThat(vo.getPayableAllocationEstimated()).isTrue();
        assertThat(vo.getReworkMemoAmount()).isEqualTo(new BigDecimal("500.000000"));
        assertThat(vo.getReworkClaimAmount()).isEqualTo(new BigDecimal("200.000000"));
    }

    @Test
    void getProjectProfit_projectNotExists_shouldThrow() {
        when(projectMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> reportService.getProjectProfit(99L))
                .isInstanceOf(ServiceException.class);
    }

    @Test
    void getProjectProfitSummary_shouldSeparateOverheadAndOrderOverheadLast() {
        ErpProjectDO p1 = ErpProjectDO.builder()
                .id(1L).no("PRJ001").name("工程A").status(10)
                .projectType(ProjectTypeEnum.PROJECT.getType()).build();
        ErpProjectDO overhead = ErpProjectDO.builder()
                .id(2L).no("PRJ-OVERHEAD").name("公司（公共费用）").status(10)
                .projectType(ProjectTypeEnum.OVERHEAD.getType()).build();
        ArgumentCaptor<LambdaQueryWrapper<ErpProjectDO>> queryCaptor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        when(projectMapper.selectList(queryCaptor.capture())).thenReturn(List.of(p1, overhead));
        stubAllAggregatesEmpty();
        when(reportMapper.selectApprovedOutputAmounts(anyCollection()))
                .thenReturn(List.of(amount(1L, "500000")));
        when(reportMapper.selectCostAmounts(anyCollection())).thenReturn(List.of(
                cost(1L, "LABOR", "300000"),
                cost(2L, "EXPENSE", "50000")));
        when(reportMapper.selectEndingStockValuations(anyCollection()))
                .thenReturn(List.of(amount(1L, "40000")));

        ProjectProfitSummaryRespVO summary =
                reportService.getProjectProfitSummary(new ProjectProfitPageReqVO());

        // 仅统计 PROJECT 类型真实工程项目
        assertThat(summary.getProjectCount()).isEqualTo(1);
        assertThat(summary.getProjectInvestedGrossProfitSubtotal())
                .isEqualTo(new BigDecimal("200000.000000"));
        assertThat(summary.getProjectReferenceGrossProfitSubtotal())
                .isEqualTo(new BigDecimal("240000.000000"));
        assertThat(summary.getOverheadCostTotal())
                .isEqualTo(new BigDecimal("50000.000000"));
        // 公司总口径 = 工程项目小计 - 公司公共费用
        assertThat(summary.getTotalCost()).isEqualTo(new BigDecimal("350000.000000"));
        assertThat(summary.getTotalInvestedGrossProfit())
                .isEqualTo(summary.getProjectInvestedGrossProfitSubtotal()
                        .subtract(summary.getOverheadCostTotal()));
        assertThat(summary.getTotalReferenceGrossProfitWithStock())
                .isEqualTo(new BigDecimal("190000.000000"));
        // 查询排序把 OVERHEAD 置底
        assertThat(queryCaptor.getValue().getCustomSqlSegment())
                .contains("ORDER BY CASE WHEN project_type = 'OVERHEAD' THEN 1 ELSE 0 END ASC, id DESC");
    }

    // ========== 辅助 ==========

    /**
     * 默认聚合结果为空，避免每个用例重复声明与业务无关的查询。
     */
    private void stubAllAggregatesEmpty() {
        lenient().when(reportMapper.selectOwnerContractAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectApprovedOutputAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectMeasurementDeductionAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectRetentionBalanceAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectCostAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectEndingStockValuations(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectReceivableBalances(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(payableQueryService.sumUnpaidDetailByProject(anyCollection()))
                .thenReturn(new ErpPayableQueryService.UnpaidByProjectResult(
                        Collections.emptyMap(), Collections.emptySet()));
        lenient().when(reportMapper.selectNetCashReceivedAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectOtherEntryReceivedAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectAllocatedPaidAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectFallbackItemPaidAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectHeaderProjectPaidAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectOtherEntryPaidAmounts(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectProportionalPaidProjectIds(anyCollection()))
                .thenReturn(Collections.emptyList());
        lenient().when(reportMapper.selectApprovedHistoricalPaymentHeaders())
                .thenReturn(Collections.emptyList());
    }

    private static ErpProjectDO project() {
        return ErpProjectDO.builder()
                .id(PROJECT_ID)
                .no("PRJ001")
                .name("测试项目")
                .projectType(ProjectTypeEnum.PROJECT.getType())
                .status(10)
                .build();
    }

    private static ProjectAmountRow amount(Long projectId, String value) {
        ProjectAmountRow row = new ProjectAmountRow();
        row.setProjectId(projectId);
        row.setAmount(new BigDecimal(value));
        return row;
    }

    private static ProjectCostRow cost(Long projectId, String costType, String value) {
        ProjectCostRow row = new ProjectCostRow();
        row.setProjectId(projectId);
        row.setCostType(costType);
        row.setAmount(new BigDecimal(value));
        return row;
    }

    private static HistoricalPaymentHeaderRow historicalHeader(Long id, String value) {
        HistoricalPaymentHeaderRow row = new HistoricalPaymentHeaderRow();
        row.setId(id);
        row.setPaymentPrice(new BigDecimal(value));
        return row;
    }

    private static HistoricalPaymentItemRow historicalItem(Long paymentId, Long projectId, String value) {
        HistoricalPaymentItemRow row = new HistoricalPaymentItemRow();
        row.setPaymentId(paymentId);
        row.setProjectId(projectId);
        row.setPaymentPrice(new BigDecimal(value));
        return row;
    }

    private static ProjectDocRow historicalDoc(Long bizId, Long projectId) {
        ProjectDocRow row = new ProjectDocRow();
        row.setBizId(bizId);
        row.setProjectId(projectId);
        return row;
    }

}
