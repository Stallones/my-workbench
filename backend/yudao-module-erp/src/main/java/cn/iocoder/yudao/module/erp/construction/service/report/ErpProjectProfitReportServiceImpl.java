package cn.iocoder.yudao.module.erp.construction.service.report;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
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
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PROJECT_PROFIT_REPORT_NOT_EXISTS;

/**
 * erp 项目毛利报表 Service 实现类
 *
 * <p>精确口径（Facts Source）：
 * <ul>
 *   <li>业主合同额：erp_contract（OWNER/SUPPLEMENT，status=10）SUM(contract_amount)；</li>
 *   <li>累计审定产值：erp_fin_measurement（status=20）SUM(approved_amount)；</li>
 *   <li>累计扣款与质保金余额：计量 deduction_amount + 质保金台账 balance_amount；</li>
 *   <li>6 类有效成本：erp_project_cost 按 cost_type SUM(amount)，amount 已带符号，
 *       不再乘 direction；SUBCONTRACT/REWORK 不计入；</li>
 *   <li>期末在库 B 料估值：erp_stock_batch(owner_type='B', status=20) JOIN item，
 *       SUM(remain_count × unit_cost_tax_incl)，A 料不估值；</li>
 *   <li>项目实收：有效收款核销分配优先，项目无分配数据时回退已过账收款头；</li>
 *   <li>项目实付：erp_fin_payment_item_project 优先，缺失时回退 item.project_id，
 *       再加历史 erp_finance_payment 采购付款的项目归属回填。</li>
 * </ul>
 *
 * <p>含期末库存参考毛利不是会计净利润：假定一项目一现场仓，且未扣减呆滞、施工损耗或完工余料折价。
 */
@Service
@Validated
public class ErpProjectProfitReportServiceImpl implements ErpProjectProfitReportService {

    private static final int AMOUNT_SCALE = 6;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);

    private static final String COST_LABOR = "LABOR";
    private static final String COST_MATERIAL = "MATERIAL";
    private static final String COST_MACHINE = "MACHINE";
    private static final String COST_EXPENSE = "EXPENSE";
    private static final String COST_TAX = "TAX";
    private static final String COST_OTHER = "OTHER";

    private static final String REFERENCE_GROSS_PROFIT_NOTE =
            "含期末库存参考毛利 = 投入口径毛利 + 期末在库 B 料估值；非会计净利润："
                    + "假定一项目一现场仓，未扣减呆滞、施工损耗或完工余料折价。";

    @Resource
    private ErpProjectMapper projectMapper;
    @Resource
    private ErpProjectProfitReportMapper reportMapper;
    @Resource
    private ErpPayableQueryService payableQueryService;

    @Override
    public PageResult<ProjectProfitRespVO> getProjectProfitPage(ProjectProfitPageReqVO pageReqVO) {
        PageResult<ErpProjectDO> pageResult = projectMapper.selectPage(pageReqVO, buildProjectQuery(pageReqVO));
        if (CollUtil.isEmpty(pageResult.getList())) {
            return new PageResult<>(Collections.emptyList(), pageResult.getTotal());
        }
        ProjectProfitContext context = loadContext(pageResult.getList());
        List<ProjectProfitRespVO> list = new ArrayList<>(pageResult.getList().size());
        for (ErpProjectDO project : pageResult.getList()) {
            list.add(buildRespVO(project, context));
        }
        return new PageResult<>(list, pageResult.getTotal());
    }

    @Override
    public ProjectProfitRespVO getProjectProfit(Long projectId) {
        ErpProjectDO project = projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_PROFIT_REPORT_NOT_EXISTS, projectId);
        }
        ProjectProfitContext context = loadContext(Collections.singletonList(project));
        return buildRespVO(project, context);
    }

    @Override
    public ProjectProfitSummaryRespVO getProjectProfitSummary(ProjectProfitPageReqVO reqVO) {
        List<ErpProjectDO> projects = projectMapper.selectList(buildProjectQuery(reqVO));
        if (projects == null) {
            projects = Collections.emptyList();
        }
        ProjectProfitContext context = loadContext(projects);
        List<ProjectProfitRespVO> rows = new ArrayList<>(projects.size());
        for (ErpProjectDO project : projects) {
            rows.add(buildRespVO(project, context));
        }
        List<ProjectProfitRespVO> projectRows = new ArrayList<>();
        List<ProjectProfitRespVO> overheadRows = new ArrayList<>();
        for (ProjectProfitRespVO row : rows) {
            if (ProjectTypeEnum.OVERHEAD.getType().equals(row.getProjectType())) {
                overheadRows.add(row);
            } else {
                projectRows.add(row);
            }
        }
        ProjectProfitSummaryRespVO summary = new ProjectProfitSummaryRespVO();
        summary.setProjectCount(projectRows.size());
        summary.setProjectInvestedGrossProfitSubtotal(
                sum(projectRows, ProjectProfitRespVO::getInvestedGrossProfit));
        summary.setProjectReferenceGrossProfitSubtotal(
                sum(projectRows, ProjectProfitRespVO::getReferenceGrossProfitWithStock));
        summary.setOverheadCostTotal(sum(overheadRows, ProjectProfitRespVO::getTotalCost));
        summary.setUnattributedHistoricalPaymentAmount(normalize(context.unattributedHistoricalPaymentAmount));
        summary.setTotalEndingStockValuation(sum(rows, ProjectProfitRespVO::getEndingStockValuation));
        summary.setTotalOwnerContractAmount(sum(rows, ProjectProfitRespVO::getOwnerContractAmount));
        summary.setTotalApprovedOutputAmount(sum(rows, ProjectProfitRespVO::getApprovedOutputAmount));
        summary.setTotalDeductionAmount(sum(rows, ProjectProfitRespVO::getDeductionAmount));
        summary.setTotalRetentionBalanceAmount(sum(rows, ProjectProfitRespVO::getRetentionBalanceAmount));
        summary.setTotalDeductionAndRetentionAmount(sum(rows, ProjectProfitRespVO::getDeductionAndRetentionAmount));
        summary.setTotalCost(sum(rows, ProjectProfitRespVO::getTotalCost));
        summary.setTotalReworkMemoAmount(sum(rows, ProjectProfitRespVO::getReworkMemoAmount));
        summary.setTotalReworkClaimAmount(sum(rows, ProjectProfitRespVO::getReworkClaimAmount));
        summary.setTotalInvestedGrossProfit(sum(rows, ProjectProfitRespVO::getInvestedGrossProfit));
        summary.setTotalReferenceGrossProfitWithStock(
                sum(rows, ProjectProfitRespVO::getReferenceGrossProfitWithStock));
        summary.setTotalReceivableBalance(sum(rows, ProjectProfitRespVO::getReceivableBalance));
        summary.setTotalPayableBalance(sum(rows, ProjectProfitRespVO::getPayableBalance));
        summary.setTotalReceivedAmount(sum(rows, ProjectProfitRespVO::getReceivedAmount));
        summary.setTotalPaidAmount(sum(rows, ProjectProfitRespVO::getPaidAmount));
        summary.setTotalNetCashFlow(sum(rows, ProjectProfitRespVO::getNetCashFlow));
        summary.setReferenceGrossProfitNote(REFERENCE_GROSS_PROFIT_NOTE);
        return summary;
    }

    // ========== 查询与拼装 ==========

    private static LambdaQueryWrapper<ErpProjectDO> buildProjectQuery(ProjectProfitPageReqVO reqVO) {
        LambdaQueryWrapperX<ErpProjectDO> query = new LambdaQueryWrapperX<ErpProjectDO>()
                .eqIfPresent(ErpProjectDO::getId, reqVO.getProjectId())
                .likeIfPresent(ErpProjectDO::getName, reqVO.getProjectName())
                .eqIfPresent(ErpProjectDO::getStatus, reqVO.getProjectStatus());
        query.last("ORDER BY CASE WHEN project_type = 'OVERHEAD' THEN 1 ELSE 0 END ASC, id DESC");
        return query;
    }

    /**
     * 对当页/当前筛选范围一次性批量聚合，避免逐项目 N+1 查询。
     */
    private ProjectProfitContext loadContext(List<ErpProjectDO> projects) {
        ProjectProfitContext context = new ProjectProfitContext();
        Set<Long> projectIds = projects.stream()
                .map(ErpProjectDO::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (!projectIds.isEmpty()) {
            // 收入侧
            Map<Long, BigDecimal> measurementDeductions = toAmountMap(
                    reportMapper.selectMeasurementDeductionAmounts(projectIds));
            Map<Long, BigDecimal> retentionBalances = toAmountMap(
                    reportMapper.selectRetentionBalanceAmounts(projectIds));
            context.ownerContractAmounts.putAll(toAmountMap(
                    reportMapper.selectOwnerContractAmounts(projectIds)));
            context.approvedOutputAmounts.putAll(toAmountMap(
                    reportMapper.selectApprovedOutputAmounts(projectIds)));
            for (Long projectId : projectIds) {
                BigDecimal deduction = measurementDeductions.getOrDefault(projectId, ZERO);
                BigDecimal retention = retentionBalances.getOrDefault(projectId, ZERO);
                context.deductionAmounts.put(projectId, deduction);
                context.retentionBalanceAmounts.put(projectId, retention);
                context.deductionAndRetentionAmounts.put(projectId, deduction.add(retention));
            }
            // 成本侧（6 类）
            context.costAmounts.putAll(toCostMap(reportMapper.selectCostAmounts(projectIds)));
            // 返工损失备忘额（非甲方原因、已确认；不计入总成本）与已登记追偿/扣款额（附列）
            context.reworkMemoAmounts.putAll(toAmountMap(
                    reportMapper.selectReworkMemoAmounts(projectIds)));
            context.reworkClaimAmounts.putAll(toAmountMap(
                    reportMapper.selectReworkClaimAmounts(projectIds)));
            // 期末在库 B 料估值
            context.endingStockValuations.putAll(toAmountMap(
                    reportMapper.selectEndingStockValuations(projectIds)));
            // 往来余额
            context.receivableBalances.putAll(toAmountMap(
                    reportMapper.selectReceivableBalances(projectIds)));
            ErpPayableQueryService.UnpaidByProjectResult payableSummary =
                    payableQueryService.sumUnpaidDetailByProject(projectIds);
            if (payableSummary != null) {
                Map<Long, BigDecimal> payableBalances = payableSummary.amountsByProject();
                if (payableBalances != null) {
                    for (Long projectId : projectIds) {
                        context.payableBalances.put(projectId,
                                nullToZero(payableBalances.get(projectId)));
                    }
                }
                if (payableSummary.estimatedProjectIds() != null) {
                    context.payableEstimatedProjectIds.addAll(payableSummary.estimatedProjectIds());
                }
            }
            // 实收：CASH 收款的银行实收净额 + 其他收入（IN），与资金总账现金口径一致
            Map<Long, BigDecimal> netCashReceipts = toAmountMap(
                    reportMapper.selectNetCashReceivedAmounts(projectIds));
            Map<Long, BigDecimal> otherEntryReceipts = toAmountMap(
                    reportMapper.selectOtherEntryReceivedAmounts(projectIds));
            // 实付：分摊表优先 + 无分摊时 item.project_id 兜底 + 旧付款按单头项目兜底 + 其他支出（OUT）
            Map<Long, BigDecimal> allocatedPayments = toAmountMap(
                    reportMapper.selectAllocatedPaidAmounts(projectIds));
            Map<Long, BigDecimal> fallbackPayments = toAmountMap(
                    reportMapper.selectFallbackItemPaidAmounts(projectIds));
            Map<Long, BigDecimal> headerFallbackPayments = toAmountMap(
                    reportMapper.selectHeaderProjectPaidAmounts(projectIds));
            Map<Long, BigDecimal> otherEntryPayments = toAmountMap(
                    reportMapper.selectOtherEntryPaidAmounts(projectIds));
            for (Long projectId : projectIds) {
                context.receivedAmounts.put(projectId,
                        netCashReceipts.getOrDefault(projectId, ZERO)
                                .add(otherEntryReceipts.getOrDefault(projectId, ZERO)));
                context.paidAmounts.put(projectId,
                        allocatedPayments.getOrDefault(projectId, ZERO)
                                .add(fallbackPayments.getOrDefault(projectId, ZERO))
                                .add(headerFallbackPayments.getOrDefault(projectId, ZERO))
                                .add(otherEntryPayments.getOrDefault(projectId, ZERO)));
            }
            // 跨项目估算标记：实付 PROPORTIONAL 分摊 + 应付侧工资/报销/机械月结比例估算
            List<Long> proportionalProjectIds = reportMapper.selectProportionalPaidProjectIds(projectIds);
            if (proportionalProjectIds != null) {
                context.estimatedProjectIds.addAll(proportionalProjectIds);
            }
        }

        // 历史 erp_finance_payment 项目归属回填（与筛选无关，汇总栏兜底也需要）
        HistoricalAttribution historical = loadHistoricalAttribution();
        for (Long projectId : projectIds) {
            context.paidAmounts.merge(projectId,
                    historical.amountsByProject().getOrDefault(projectId, ZERO), BigDecimal::add);
        }
        context.estimatedProjectIds.addAll(historical.estimatedProjectIds());
        context.unattributedHistoricalPaymentAmount = historical.unattributedAmount();
        return context;
    }

    private ProjectProfitRespVO buildRespVO(ErpProjectDO project, ProjectProfitContext context) {
        Long projectId = project.getId();
        ProjectProfitRespVO vo = new ProjectProfitRespVO();
        vo.setProjectId(projectId);
        vo.setProjectNo(project.getNo());
        vo.setProjectName(project.getName());
        vo.setProjectType(project.getProjectType());
        vo.setProjectStatus(project.getStatus());

        // 收入侧
        vo.setOwnerContractAmount(amount(context.ownerContractAmounts, projectId));
        vo.setApprovedOutputAmount(amount(context.approvedOutputAmounts, projectId));
        vo.setDeductionAmount(amount(context.deductionAmounts, projectId));
        vo.setRetentionBalanceAmount(amount(context.retentionBalanceAmounts, projectId));
        vo.setDeductionAndRetentionAmount(amount(context.deductionAndRetentionAmounts, projectId));

        // 成本侧：6 类有效成本
        Map<String, BigDecimal> costAmounts = context.costAmounts.getOrDefault(projectId,
                Collections.emptyMap());
        BigDecimal laborCost = amount(costAmounts, COST_LABOR);
        BigDecimal materialCost = amount(costAmounts, COST_MATERIAL);
        BigDecimal machineCost = amount(costAmounts, COST_MACHINE);
        BigDecimal expenseCost = amount(costAmounts, COST_EXPENSE);
        BigDecimal taxCost = amount(costAmounts, COST_TAX);
        BigDecimal otherCost = amount(costAmounts, COST_OTHER);
        BigDecimal totalCost = normalize(laborCost.add(materialCost).add(machineCost)
                .add(expenseCost).add(taxCost).add(otherCost));
        vo.setLaborCost(laborCost);
        vo.setMaterialCost(materialCost);
        vo.setMachineCost(machineCost);
        vo.setExpenseCost(expenseCost);
        vo.setTaxCost(taxCost);
        vo.setOtherCost(otherCost);
        vo.setTotalCost(totalCost);

        // 毛利侧
        BigDecimal approvedOutput = vo.getApprovedOutputAmount();
        BigDecimal investedGrossProfit = normalize(approvedOutput.subtract(totalCost));
        vo.setInvestedGrossProfit(investedGrossProfit);
        vo.setInvestedGrossProfitRate(approvedOutput.signum() == 0 ? null
                : investedGrossProfit.divide(approvedOutput, AMOUNT_SCALE, RoundingMode.HALF_UP));
        BigDecimal endingStockValuation = amount(context.endingStockValuations, projectId);
        vo.setEndingStockValuation(endingStockValuation);
        vo.setReferenceGrossProfitWithStock(normalize(investedGrossProfit.add(endingStockValuation)));
        // 完工/结算/关闭项目仍有余料时给出预警，供前端直接展示
        vo.setLeftoverStockWarning(project.getStatus() != null && project.getStatus() >= 20
                && endingStockValuation.signum() > 0);

        // 返工备忘：非甲方原因已确认返工金额，只做质量损失备忘，不进入 totalCost；
        // 已登记追偿/扣款单独附列（款项本身如已计入项目实收/成本，按对应列口径体现，不在此重复计算）
        vo.setReworkMemoAmount(amount(context.reworkMemoAmounts, projectId));
        vo.setReworkClaimAmount(amount(context.reworkClaimAmounts, projectId));

        // 往来与资金
        vo.setReceivableBalance(amount(context.receivableBalances, projectId));
        vo.setPayableBalance(amount(context.payableBalances, projectId));
        BigDecimal receivedAmount = amount(context.receivedAmounts, projectId);
        BigDecimal paidAmount = amount(context.paidAmounts, projectId);
        vo.setReceivedAmount(receivedAmount);
        vo.setPaidAmount(paidAmount);
        vo.setNetCashFlow(normalize(receivedAmount.subtract(paidAmount)));
        vo.setCrossProjectEstimated(context.estimatedProjectIds.contains(projectId));
        vo.setPayableAllocationEstimated(context.payableEstimatedProjectIds.contains(projectId));
        return vo;
    }

    // ========== 历史采购付款项目归属回填 ==========

    /**
     * 历史 erp_finance_payment（status=20 已审核）按以下优先级归属项目：
     * <ol>
     *   <li>明细 biz_type=PURCHASE_IN/PURCHASE_RETURN 反查原单 project_id，按明细 payment_price 拆算；</li>
     *   <li>明细无法解析项目时，回退 erp_project_doc 手工归属；</li>
     *   <li>仍无法归属的金额进入汇总栏 unattributedHistoricalPaymentAmount，绝不静默丢失。</li>
     * </ol>
     * 单张付款跨多个项目归属时，标记 crossProjectEstimated。
     */
    private HistoricalAttribution loadHistoricalAttribution() {
        List<HistoricalPaymentHeaderRow> headers = reportMapper.selectApprovedHistoricalPaymentHeaders();
        if (CollUtil.isEmpty(headers)) {
            return new HistoricalAttribution(Collections.emptyMap(), Collections.emptySet(), ZERO);
        }
        List<HistoricalPaymentItemRow> items = reportMapper.selectApprovedHistoricalPaymentItems();
        Map<Long, List<HistoricalPaymentItemRow>> itemsByPayment = new HashMap<>();
        if (CollUtil.isNotEmpty(items)) {
            for (HistoricalPaymentItemRow item : items) {
                if (item.getPaymentId() == null) {
                    continue;
                }
                itemsByPayment.computeIfAbsent(item.getPaymentId(), key -> new ArrayList<>()).add(item);
            }
        }
        Set<Long> paymentIds = headers.stream()
                .map(HistoricalPaymentHeaderRow::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, Long> docProjectByPayment = new HashMap<>();
        if (!paymentIds.isEmpty()) {
            List<ProjectDocRow> docs = reportMapper.selectHistoricalPaymentDocProjects(paymentIds);
            if (CollUtil.isNotEmpty(docs)) {
                for (ProjectDocRow doc : docs) {
                    if (doc.getBizId() != null && doc.getProjectId() != null) {
                        docProjectByPayment.putIfAbsent(doc.getBizId(), doc.getProjectId());
                    }
                }
            }
        }

        Map<Long, BigDecimal> amountsByProject = new HashMap<>();
        Set<Long> estimatedProjectIds = new HashSet<>();
        BigDecimal unattributedAmount = ZERO;
        for (HistoricalPaymentHeaderRow header : headers) {
            if (header.getId() == null) {
                continue;
            }
            BigDecimal headerAmount = normalize(header.getPaymentPrice());
            BigDecimal itemAttributed = ZERO;
            BigDecimal itemUnattributed = ZERO;
            Set<Long> itemProjectIds = new HashSet<>();
            for (HistoricalPaymentItemRow item : itemsByPayment.getOrDefault(
                    header.getId(), Collections.emptyList())) {
                BigDecimal itemAmount = normalize(item.getPaymentPrice());
                if (item.getProjectId() == null) {
                    itemUnattributed = itemUnattributed.add(itemAmount);
                    continue;
                }
                amountsByProject.merge(item.getProjectId(), itemAmount, BigDecimal::add);
                itemAttributed = itemAttributed.add(itemAmount);
                itemProjectIds.add(item.getProjectId());
            }
            // 单头实付与明细合计的差额（如无明细、折扣尾差）进入归属兜底；负数差额不虚增未归属
            BigDecimal residual = headerAmount.subtract(itemAttributed).subtract(itemUnattributed);
            if (residual.signum() < 0) {
                residual = ZERO;
            }
            Long docProjectId = docProjectByPayment.get(header.getId());
            if (docProjectId != null) {
                BigDecimal fallbackAmount = itemUnattributed.add(residual);
                if (fallbackAmount.signum() != 0) {
                    amountsByProject.merge(docProjectId, fallbackAmount, BigDecimal::add);
                }
            } else {
                unattributedAmount = unattributedAmount.add(itemUnattributed).add(residual);
            }
            // 同一张历史付款归属到多个项目，视为跨项目估算
            Set<Long> paymentProjectIds = new HashSet<>(itemProjectIds);
            if (docProjectId != null) {
                paymentProjectIds.add(docProjectId);
            }
            if (paymentProjectIds.size() > 1) {
                estimatedProjectIds.addAll(paymentProjectIds);
            }
        }
        return new HistoricalAttribution(amountsByProject, estimatedProjectIds, unattributedAmount);
    }

    // ========== 小工具 ==========

    private static Map<Long, BigDecimal> toAmountMap(List<ProjectAmountRow> rows) {
        Map<Long, BigDecimal> result = new HashMap<>();
        if (CollUtil.isEmpty(rows)) {
            return result;
        }
        for (ProjectAmountRow row : rows) {
            if (row.getProjectId() == null) {
                continue;
            }
            result.merge(row.getProjectId(), nullToZero(row.getAmount()), BigDecimal::add);
        }
        return result;
    }

    private static Map<Long, Map<String, BigDecimal>> toCostMap(List<ProjectCostRow> rows) {
        Map<Long, Map<String, BigDecimal>> result = new HashMap<>();
        if (CollUtil.isEmpty(rows)) {
            return result;
        }
        for (ProjectCostRow row : rows) {
            if (row.getProjectId() == null || row.getCostType() == null) {
                continue;
            }
            result.computeIfAbsent(row.getProjectId(), key -> new HashMap<>())
                    .merge(row.getCostType(), nullToZero(row.getAmount()), BigDecimal::add);
        }
        return result;
    }

    private static BigDecimal amount(Map<Long, BigDecimal> amounts, Long projectId) {
        return normalize(amounts.get(projectId));
    }

    private static BigDecimal amount(Map<String, BigDecimal> amounts, String key) {
        return normalize(amounts.get(key));
    }

    private static BigDecimal sum(List<ProjectProfitRespVO> rows,
                                  Function<ProjectProfitRespVO, BigDecimal> getter) {
        BigDecimal total = ZERO;
        for (ProjectProfitRespVO row : rows) {
            total = total.add(nullToZero(getter.apply(row)));
        }
        return normalize(total);
    }

    private static BigDecimal normalize(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    /**
     * 当页项目聚合结果。
     */
    private static class ProjectProfitContext {

        private final Map<Long, BigDecimal> ownerContractAmounts = new HashMap<>();
        private final Map<Long, BigDecimal> approvedOutputAmounts = new HashMap<>();
        private final Map<Long, BigDecimal> deductionAmounts = new HashMap<>();
        private final Map<Long, BigDecimal> retentionBalanceAmounts = new HashMap<>();
        private final Map<Long, BigDecimal> deductionAndRetentionAmounts = new HashMap<>();
        private final Map<Long, Map<String, BigDecimal>> costAmounts = new HashMap<>();
        private final Map<Long, BigDecimal> reworkMemoAmounts = new HashMap<>();
        private final Map<Long, BigDecimal> reworkClaimAmounts = new HashMap<>();
        private final Map<Long, BigDecimal> endingStockValuations = new HashMap<>();
        private final Map<Long, BigDecimal> receivableBalances = new HashMap<>();
        private final Map<Long, BigDecimal> payableBalances = new HashMap<>();
        private final Map<Long, BigDecimal> receivedAmounts = new HashMap<>();
        private final Map<Long, BigDecimal> paidAmounts = new HashMap<>();
        private final Set<Long> estimatedProjectIds = new HashSet<>();
        private final Set<Long> payableEstimatedProjectIds = new HashSet<>();
        private BigDecimal unattributedHistoricalPaymentAmount = ZERO;

    }

    private record HistoricalAttribution(Map<Long, BigDecimal> amountsByProject,
                                         Set<Long> estimatedProjectIds,
                                         BigDecimal unattributedAmount) {
    }

}
