package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemAllocDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemAllocMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollScopeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpReimburseAllocator;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.ProjectWeights;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpPayrollService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.MULTI_PROJECT_NAME;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.addAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.buildPayableRow;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.distributeAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.proportionalShare;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.resolveSingleProject;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.sumWeights;

/**
 * 工资单应付源单生命周期实现
 *
 * 实付分摊权重基于 erp_payroll_item_alloc（包含 OVERHEAD 公共费用项目）及随工资报销分摊，
 * 确保每人实发精确按自身项目权重分摊，尾差落最大权重项目，防止公共工资错摊到真实项目。
 */
@Component
@Order(30)
public class PayrollPayableSource implements PayableSource {

    private static final int AMOUNT_SCALE = 6;

    private final ErpPayrollService payrollService;
    private final ErpPayrollMapper payrollMapper;
    private final ErpPayrollItemMapper payrollItemMapper;
    private final ErpPayrollItemAllocMapper payrollItemAllocMapper;
    private final ErpFinReimburseMapper reimburseMapper;
    private final ErpFinReimburseItemMapper reimburseItemMapper;
    private final PaymentAllocationWriter allocationWriter;

    public PayrollPayableSource(
            ErpPayrollService payrollService,
            ErpPayrollMapper payrollMapper,
            ErpPayrollItemMapper payrollItemMapper,
            ErpPayrollItemAllocMapper payrollItemAllocMapper,
            ErpFinReimburseMapper reimburseMapper,
            ErpFinReimburseItemMapper reimburseItemMapper,
            PaymentAllocationWriter allocationWriter) {
        this.payrollService = payrollService;
        this.payrollMapper = payrollMapper;
        this.payrollItemMapper = payrollItemMapper;
        this.payrollItemAllocMapper = payrollItemAllocMapper;
        this.reimburseMapper = reimburseMapper;
        this.reimburseItemMapper = reimburseItemMapper;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.PAYROLL.getBizType();
    }

    @Override
    public boolean requiresSourceBizId() {
        return true;
    }

    @Override
    public boolean isPayableLedgerSource() {
        return true;
    }

    @Override
    public PayableSourceSnapshot resolveSnapshot(Long bizId, BigDecimal amount) {
        ErpPayrollDO payroll = payrollService.validatePayrollExists(bizId);
        if (!Objects.equals(payroll.getStatus(), PayrollStatusEnum.CONFIRMED.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        Long projectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                ? payroll.getScopeId() : null;
        return new PayableSourceSnapshot(
                scale(payroll.getTotalNetAmount()),
                scale(payroll.getPaidAmount()),
                projectId,
                payroll.getNo(),
                null,
                resolvePayrollProjectIds(payroll, projectId));
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        ErpPayrollDO payroll = payrollService.validatePayrollExists(item.getBizId());
        item.setPayableAmount(scale(payroll.getTotalNetAmount()));
        item.setPaidAmount(scale(payroll.getPaidAmount()));
        payrollService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
        writePayrollAllocation(payment, item, payroll);
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        payrollService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        List<ErpPayrollDO> payrolls = payrollMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollDO>()
                        .in(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus(),
                                PayrollStatusEnum.PAID.getStatus())
                        .orderByDesc(ErpPayrollDO::getId));
        if (CollUtil.isEmpty(payrolls)) {
            return Collections.emptyList();
        }
        PayrollBatchContext ctx = loadBatchContext(payrolls);
        List<PayableRespVO> rows = new ArrayList<>();
        for (ErpPayrollDO payroll : payrolls) {
            ProjectWeights weights = buildPayrollWeights(payroll, ctx);
            Long fallbackProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                    ? payroll.getScopeId() : null;
            BigDecimal totalAmount = scale(payroll.getTotalNetAmount());
            BigDecimal paidAmount = scale(payroll.getPaidAmount());
            String payeeType;
            Long payeeHeaderId;
            String payeeName;
            if (PayrollScopeTypeEnum.TEAM.getType().equals(payroll.getScopeType())
                    && payroll.getScopeId() != null) {
                payeeType = PayeeTypeEnum.TEAM.getType();
                payeeHeaderId = payroll.getScopeId();
                payeeName = null;
            } else {
                payeeType = PayeeTypeEnum.OTHER.getType();
                payeeHeaderId = null;
                payeeName = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                        ? "项目工资单" : "全公司工资单";
            }
            Long singleProjectId = resolveSingleProject(fallbackProjectId, weights);
            LocalDate sourceDate = payrollPeriodEnd(payroll.getPeriodYm());
            if (projectId != null) {
                if (Objects.equals(singleProjectId, projectId)) {
                    PayableRespVO row = buildPayableRow(bizType(), "工资单", payroll.getId(),
                            payroll.getNo(), sourceDate, projectId, MULTI_PROJECT_NAME,
                            payeeType, payeeHeaderId, totalAmount, paidAmount, false);
                    row.setPayeeName(payeeName);
                    rows.add(row);
                    continue;
                }
                BigDecimal weight = weights.weights().get(projectId);
                if (weight != null && weights.totalWeight().signum() > 0) {
                    BigDecimal projectTotal = proportionalShare(totalAmount, weight, weights.totalWeight());
                    BigDecimal projectPaid = proportionalShare(paidAmount, weight, weights.totalWeight());
                    PayableRespVO row = buildPayableRow(bizType(), "工资单", payroll.getId(),
                            payroll.getNo(), sourceDate, projectId, MULTI_PROJECT_NAME,
                            payeeType, payeeHeaderId, projectTotal, projectPaid, true);
                    row.setPayeeName(payeeName);
                    rows.add(row);
                }
                continue;
            }
            PayableRespVO row = buildPayableRow(bizType(), "工资单", payroll.getId(),
                    payroll.getNo(), sourceDate, singleProjectId, MULTI_PROJECT_NAME, payeeType,
                    payeeHeaderId, totalAmount, paidAmount, singleProjectId == null);
            row.setPayeeName(payeeName);
            rows.add(row);
        }
        return rows;
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        List<ErpPayrollDO> payrolls = payrollMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollDO>()
                        .in(ErpPayrollDO::getStatus, PayrollStatusEnum.CONFIRMED.getStatus(),
                                PayrollStatusEnum.PAID.getStatus()));
        if (CollUtil.isEmpty(payrolls)) {
            return;
        }
        PayrollBatchContext ctx = loadBatchContext(payrolls);
        for (ErpPayrollDO payroll : payrolls) {
            BigDecimal unpaidAmount = scale(payroll.getTotalNetAmount())
                    .subtract(scale(payroll.getPaidAmount()));
            if (unpaidAmount.signum() == 0) {
                continue;
            }
            ProjectWeights weights = buildPayrollWeights(payroll, ctx);
            if (weights.totalWeight().signum() > 0) {
                distributeAmount(amountsByProject, unpaidAmount, weights, estimatedProjectIds);
            } else if (PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())) {
                addAmount(amountsByProject, payroll.getScopeId(), unpaidAmount);
            }
        }
    }

    private void writePayrollAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item, ErpPayrollDO payroll) {
        Long scopeProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                ? payroll.getScopeId() : null;
        PayrollBatchContext ctx = loadBatchContext(Collections.singletonList(payroll));
        ProjectWeights weights = buildPayrollWeights(payroll, ctx);
        Long fallbackProjectId = scopeProjectId != null ? scopeProjectId : payment.getProjectId();
        allocationWriter.writeWeightedAllocation(payment, item, weights.weights(), fallbackProjectId, false);
    }

    private Set<Long> resolvePayrollProjectIds(ErpPayrollDO payroll, Long scopeProjectId) {
        Set<Long> projectIds = new LinkedHashSet<>();
        List<ErpPayrollItemAllocDO> allocs = safeList(payrollItemAllocMapper.selectListByPayrollId(payroll.getId()));
        for (ErpPayrollItemAllocDO alloc : allocs) {
            if (alloc.getProjectId() != null) {
                projectIds.add(alloc.getProjectId());
            }
        }
        List<ErpPayrollItemDO> sourceItems = safeList(payrollItemMapper.selectListByPayrollId(payroll.getId()));
        for (ErpPayrollItemDO sourceItem : sourceItems) {
            Long projectId = sourceItem.getProjectId() != null
                    ? sourceItem.getProjectId() : scopeProjectId;
            if (projectId != null) {
                projectIds.add(projectId);
            }
        }
        List<ErpFinReimburseDO> reimburses = safeList(reimburseMapper.selectListByPayrollId(payroll.getId()));
        if (CollUtil.isNotEmpty(reimburses)) {
            Set<Long> reimburseIds = new LinkedHashSet<>();
            Map<Long, Long> headerProjectByReimburseId = new LinkedHashMap<>();
            for (ErpFinReimburseDO reimburse : reimburses) {
                reimburseIds.add(reimburse.getId());
                headerProjectByReimburseId.put(reimburse.getId(), reimburse.getProjectId());
                if (reimburse.getProjectId() != null) {
                    projectIds.add(reimburse.getProjectId());
                }
            }
            for (ErpFinReimburseItemDO rItem : safeList(reimburseItemMapper.selectListByReimburseIds(reimburseIds))) {
                Long pid = rItem.getProjectId() != null
                        ? rItem.getProjectId() : headerProjectByReimburseId.get(rItem.getReimburseId());
                if (pid != null) {
                    projectIds.add(pid);
                }
            }
        }
        if (projectIds.isEmpty() && scopeProjectId != null) {
            projectIds.add(scopeProjectId);
        }
        return projectIds;
    }

    private PayrollBatchContext loadBatchContext(List<ErpPayrollDO> payrolls) {
        Set<Long> payrollIds = new LinkedHashSet<>();
        payrolls.forEach(payroll -> payrollIds.add(payroll.getId()));
        Map<Long, List<ErpPayrollItemDO>> itemsByPayroll = new LinkedHashMap<>();
        for (ErpPayrollItemDO item : safeList(payrollItemMapper.selectList(
                new LambdaQueryWrapper<ErpPayrollItemDO>().in(ErpPayrollItemDO::getPayrollId, payrollIds)))) {
            itemsByPayroll.computeIfAbsent(item.getPayrollId(), k -> new ArrayList<>()).add(item);
        }
        Map<Long, List<ErpPayrollItemAllocDO>> allocsByPayroll = new LinkedHashMap<>();
        for (ErpPayrollItemAllocDO alloc : safeList(payrollItemAllocMapper.selectListByPayrollIds(payrollIds))) {
            allocsByPayroll.computeIfAbsent(alloc.getPayrollId(), k -> new ArrayList<>()).add(alloc);
        }
        Map<Long, List<ErpFinReimburseDO>> reimbursesByPayroll = new LinkedHashMap<>();
        Set<Long> reimburseIds = new LinkedHashSet<>();
        for (ErpFinReimburseDO reimburse : safeList(reimburseMapper.selectListByPayrollIds(payrollIds))) {
            reimbursesByPayroll.computeIfAbsent(reimburse.getPayrollId(), k -> new ArrayList<>()).add(reimburse);
            reimburseIds.add(reimburse.getId());
        }
        Map<Long, List<ErpFinReimburseItemDO>> reimburseItemsByReimburse = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(reimburseIds)) {
            for (ErpFinReimburseItemDO rItem : safeList(reimburseItemMapper.selectListByReimburseIds(reimburseIds))) {
                reimburseItemsByReimburse.computeIfAbsent(rItem.getReimburseId(), k -> new ArrayList<>()).add(rItem);
            }
        }
        return new PayrollBatchContext(itemsByPayroll, allocsByPayroll, reimbursesByPayroll, reimburseItemsByReimburse);
    }

    private static ProjectWeights buildPayrollWeights(ErpPayrollDO payroll, PayrollBatchContext ctx) {
        Long fallbackProjectId = PayrollScopeTypeEnum.PROJECT.getType().equals(payroll.getScopeType())
                ? payroll.getScopeId() : null;
        List<ErpPayrollItemDO> items = ctx.itemsByPayroll.getOrDefault(payroll.getId(), Collections.emptyList());
        List<ErpPayrollItemAllocDO> allocs = ctx.allocsByPayroll.getOrDefault(payroll.getId(), Collections.emptyList());
        List<ErpFinReimburseDO> reimburses = ctx.reimbursesByPayroll.getOrDefault(payroll.getId(),
                Collections.emptyList());
        if (CollUtil.isEmpty(allocs) && CollUtil.isEmpty(reimburses)) {
            Map<Long, BigDecimal> legacyWeights = new LinkedHashMap<>();
            for (ErpPayrollItemDO item : items) {
                Long projectId = item.getProjectId() != null ? item.getProjectId() : fallbackProjectId;
                BigDecimal weight = scale(item.getNetAmount());
                if (projectId != null && weight.signum() > 0) {
                    legacyWeights.merge(projectId, weight, BigDecimal::add);
                }
            }
            return new ProjectWeights(legacyWeights, sumWeights(legacyWeights));
        }
        Map<Long, List<ErpPayrollItemAllocDO>> allocsByItemId = new LinkedHashMap<>();
        for (ErpPayrollItemAllocDO alloc : allocs) {
            allocsByItemId.computeIfAbsent(alloc.getPayrollItemId(), k -> new ArrayList<>()).add(alloc);
        }
        // workerId -> (projectId -> allocatedReimburseAmount)
        Map<Long, Map<Long, BigDecimal>> reimburseWeightsByWorker = new LinkedHashMap<>();
        for (ErpFinReimburseDO reimburse : reimburses) {
            List<ErpFinReimburseItemDO> rItems = ctx.reimburseItemsByReimburse.getOrDefault(
                    reimburse.getId(), Collections.emptyList());
            if (CollUtil.isEmpty(rItems)) {
                continue;
            }
            BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                    reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
            if (payableAmount.signum() <= 0) {
                continue;
            }
            Map<Long, BigDecimal> allocated = ErpReimburseAllocator.allocate(rItems, payableAmount);
            for (ErpFinReimburseItemDO rItem : rItems) {
                Long workerId = rItem.getWorkerId();
                Long pid = rItem.getProjectId() != null ? rItem.getProjectId() : reimburse.getProjectId();
                BigDecimal amt = scale(allocated.get(rItem.getId()));
                if (workerId != null && pid != null && amt.signum() > 0) {
                    reimburseWeightsByWorker.computeIfAbsent(workerId, k -> new LinkedHashMap<>())
                            .merge(pid, amt, BigDecimal::add);
                }
            }
        }
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        for (ErpPayrollItemDO item : items) {
            BigDecimal netAmount = scale(item.getNetAmount());
            if (netAmount.signum() <= 0) {
                continue;
            }
            Map<Long, BigDecimal> workerWeights = new LinkedHashMap<>();
            for (ErpPayrollItemAllocDO alloc : allocsByItemId.getOrDefault(item.getId(), Collections.emptyList())) {
                BigDecimal amt = scale(alloc.getWorkAmount());
                if (alloc.getProjectId() != null && amt.signum() > 0) {
                    workerWeights.merge(alloc.getProjectId(), amt, BigDecimal::add);
                }
            }
            Map<Long, BigDecimal> workerReimburses = reimburseWeightsByWorker.getOrDefault(
                    item.getWorkerId(), Collections.emptyMap());
            if (item.getProjectId() == null) {
                workerReimburses.forEach((pid, amt) -> workerWeights.merge(pid, amt, BigDecimal::add));
            } else {
                BigDecimal sameProjectReimburse = workerReimburses.get(item.getProjectId());
                if (sameProjectReimburse != null && sameProjectReimburse.signum() > 0) {
                    workerWeights.merge(item.getProjectId(), sameProjectReimburse, BigDecimal::add);
                }
            }
            if (workerWeights.isEmpty()) {
                Long pid = item.getProjectId() != null ? item.getProjectId() : fallbackProjectId;
                if (pid != null) {
                    weights.merge(pid, netAmount, BigDecimal::add);
                }
                continue;
            }
            allocateNetWithLargestProjectResidual(weights, netAmount, workerWeights);
        }
        return new ProjectWeights(weights, sumWeights(weights));
    }

    /**
     * 将单人实发金额按该项目权重精确分摊，尾差落最大权重项目（并列取最小 projectId），保证分摊和严格等于 netAmount。
     */
    private static void allocateNetWithLargestProjectResidual(Map<Long, BigDecimal> targetWeights,
                                                              BigDecimal netAmount,
                                                              Map<Long, BigDecimal> workerWeights) {
        BigDecimal totalWeight = sumWeights(workerWeights);
        if (totalWeight.signum() <= 0) {
            return;
        }
        if (workerWeights.size() == 1) {
            Long onlyProjectId = workerWeights.keySet().iterator().next();
            targetWeights.merge(onlyProjectId, netAmount, BigDecimal::add);
            return;
        }
        Long largestProjectId = null;
        BigDecimal largestWeight = BigDecimal.valueOf(-1);
        for (Map.Entry<Long, BigDecimal> entry : workerWeights.entrySet()) {
            int cmp = entry.getValue().compareTo(largestWeight);
            if (cmp > 0 || (cmp == 0 && (largestProjectId == null || entry.getKey() < largestProjectId))) {
                largestWeight = entry.getValue();
                largestProjectId = entry.getKey();
            }
        }
        BigDecimal allocated = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        for (Map.Entry<Long, BigDecimal> entry : workerWeights.entrySet()) {
            if (Objects.equals(entry.getKey(), largestProjectId)) {
                continue;
            }
            BigDecimal share = netAmount.multiply(entry.getValue())
                    .divide(totalWeight, AMOUNT_SCALE, RoundingMode.HALF_UP);
            targetWeights.merge(entry.getKey(), share, BigDecimal::add);
            allocated = allocated.add(share);
        }
        BigDecimal residual = netAmount.subtract(allocated).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        targetWeights.merge(largestProjectId, residual, BigDecimal::add);
    }

    private static <T> List<T> safeList(List<T> list) {
        return list != null ? list : Collections.emptyList();
    }

    private static LocalDate payrollPeriodEnd(String periodYm) {
        if (periodYm == null) {
            return null;
        }
        try {
            return YearMonth.parse(periodYm).atEndOfMonth();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private record PayrollBatchContext(
            Map<Long, List<ErpPayrollItemDO>> itemsByPayroll,
            Map<Long, List<ErpPayrollItemAllocDO>> allocsByPayroll,
            Map<Long, List<ErpFinReimburseDO>> reimbursesByPayroll,
            Map<Long, List<ErpFinReimburseItemDO>> reimburseItemsByReimburse) {
    }

}
