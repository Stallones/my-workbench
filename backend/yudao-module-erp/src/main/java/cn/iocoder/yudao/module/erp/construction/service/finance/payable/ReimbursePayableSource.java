package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.PayeeTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpReimburseAllocator;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.ProjectWeights;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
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
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_REIMBURSE_PAY_WITH_SALARY;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.UNASSIGNED_PROJECT_NAME;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.addAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.buildPayableRow;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.distributeAmount;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.proportionalShare;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.resolveSingleProject;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.sumWeights;

/**
 * 报销单应付源单生命周期实现
 */
@Component
@Order(40)
public class ReimbursePayableSource implements PayableSource {

    private final ErpFinReimburseService reimburseService;
    private final ErpFinReimburseMapper reimburseMapper;
    private final ErpFinReimburseItemMapper reimburseItemMapper;
    private final PaymentAllocationWriter allocationWriter;

    public ReimbursePayableSource(
            ErpFinReimburseService reimburseService,
            ErpFinReimburseMapper reimburseMapper,
            ErpFinReimburseItemMapper reimburseItemMapper,
            PaymentAllocationWriter allocationWriter) {
        this.reimburseService = reimburseService;
        this.reimburseMapper = reimburseMapper;
        this.reimburseItemMapper = reimburseItemMapper;
        this.allocationWriter = allocationWriter;
    }

    @Override
    public String bizType() {
        return PaymentItemBizTypeEnum.REIMBURSE.getBizType();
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
        ErpFinReimburseDO reimburse = reimburseService.validateReimburseExists(bizId);
        if (Boolean.TRUE.equals(reimburse.getPayWithSalary())) {
            throw exception(PAYMENT_REIMBURSE_PAY_WITH_SALARY, bizId);
        }
        if (!Objects.equals(reimburse.getStatus(), ReimburseStatusEnum.APPROVED.getStatus())) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
        if (payableAmount.signum() <= 0) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, bizType(), bizId);
        }
        return new PayableSourceSnapshot(
                payableAmount,
                scale(reimburse.getPaidAmount()),
                reimburse.getProjectId(),
                reimburse.getNo(),
                null,
                resolveReimburseProjectIds(reimburse));
    }

    @Override
    public void post(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        // 随工资发放的报销禁止单独付款；可付金额需扣除已冲借支
        ErpFinReimburseDO reimburse = reimburseService.validateReimburseExists(item.getBizId());
        if (Boolean.TRUE.equals(reimburse.getPayWithSalary())) {
            throw exception(PAYMENT_REIMBURSE_PAY_WITH_SALARY, item.getBizId());
        }
        BigDecimal payableAmount = ErpReimburseAllocator.calculatePayableAmount(
                reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
        if (payableAmount.signum() <= 0) {
            throw exception(PAYMENT_SOURCE_NOT_PAYABLE, item.getBizType(), item.getBizId());
        }
        item.setPayableAmount(payableAmount);
        item.setPaidAmount(scale(reimburse.getPaidAmount()));
        reimburseService.applyPayment(item.getBizId(), item.getAmount(), payment.getId());
        writeReimburseAllocation(payment, item, reimburse);
    }

    @Override
    public void reverse(ErpFinPaymentDO payment, ErpFinPaymentItemDO item) {
        reimburseService.reversePayment(item.getBizId(), item.getAmount(), payment.getId());
    }

    @Override
    public List<PayableRespVO> loadPayableRows(Long projectId) {
        List<ErpFinReimburseDO> reimburses = reimburseMapper.selectList(
                new LambdaQueryWrapper<ErpFinReimburseDO>()
                        .in(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus(),
                                ReimburseStatusEnum.PAID.getStatus())
                        .eq(ErpFinReimburseDO::getPayWithSalary, false)
                        .orderByDesc(ErpFinReimburseDO::getId));
        if (CollUtil.isEmpty(reimburses)) {
            return Collections.emptyList();
        }
        Map<Long, List<ErpFinReimburseItemDO>> reimburseItemMap = loadReimburseItems(reimburses);
        List<PayableRespVO> rows = new ArrayList<>();
        for (ErpFinReimburseDO reimburse : reimburses) {
            BigDecimal totalAmount = ErpReimburseAllocator.calculatePayableAmount(
                    reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount());
            BigDecimal paidAmount = scale(reimburse.getPaidAmount());
            String payeeType = StrUtil.blankToDefault(
                    reimburse.getClaimantType(), reimburse.getApplicantType());
            Long rawPayeeId = reimburse.getClaimantId() != null
                    ? reimburse.getClaimantId() : reimburse.getApplicantId();
            Long payeeId = (PayeeTypeEnum.OTHER.getType().equals(payeeType)
                    || rawPayeeId == null || rawPayeeId <= 0) ? null : rawPayeeId;
            String claimantName = StrUtil.trimToNull(reimburse.getClaimantName());
            ProjectWeights weights = buildReimburseWeights(
                    reimburseItemMap.getOrDefault(reimburse.getId(), Collections.emptyList()),
                    reimburse.getProjectId());
            Long singleProjectId = resolveSingleProject(reimburse.getProjectId(), weights);
            if (projectId != null) {
                if (Objects.equals(singleProjectId, projectId)) {
                    PayableRespVO row = buildPayableRow(bizType(), "报销单", reimburse.getId(),
                            reimburse.getNo(), reimburse.getReimburseDate(), projectId,
                            UNASSIGNED_PROJECT_NAME, payeeType, payeeId, totalAmount, paidAmount, false);
                    row.setPayeeName(claimantName);
                    rows.add(row);
                    continue;
                }
                BigDecimal weight = weights.weights().get(projectId);
                if (weight != null && weights.totalWeight().signum() > 0) {
                    PayableRespVO row = buildPayableRow(bizType(), "报销单", reimburse.getId(),
                            reimburse.getNo(), reimburse.getReimburseDate(), projectId,
                            UNASSIGNED_PROJECT_NAME, payeeType, payeeId,
                            proportionalShare(totalAmount, weight, weights.totalWeight()),
                            proportionalShare(paidAmount, weight, weights.totalWeight()), true);
                    row.setPayeeName(claimantName);
                    rows.add(row);
                }
                continue;
            }
            PayableRespVO row = buildPayableRow(bizType(), "报销单", reimburse.getId(),
                    reimburse.getNo(), reimburse.getReimburseDate(), singleProjectId,
                    UNASSIGNED_PROJECT_NAME, payeeType, payeeId,
                    totalAmount, paidAmount, singleProjectId == null);
            row.setPayeeName(claimantName);
            rows.add(row);
        }
        return rows;
    }

    @Override
    public void accumulateUnpaidByProject(Collection<Long> projectIds,
                                            Map<Long, BigDecimal> amountsByProject,
                                            Set<Long> estimatedProjectIds) {
        List<ErpFinReimburseDO> reimburses = reimburseMapper.selectList(
                new LambdaQueryWrapper<ErpFinReimburseDO>()
                        .in(ErpFinReimburseDO::getStatus, ReimburseStatusEnum.APPROVED.getStatus(),
                                ReimburseStatusEnum.PAID.getStatus())
                        .eq(ErpFinReimburseDO::getPayWithSalary, false));
        if (CollUtil.isEmpty(reimburses)) {
            return;
        }
        Map<Long, List<ErpFinReimburseItemDO>> reimburseItemMap = loadReimburseItems(reimburses);
        for (ErpFinReimburseDO reimburse : reimburses) {
            BigDecimal unpaidAmount = ErpReimburseAllocator.calculatePayableAmount(
                            reimburse.getApprovedAmount(), reimburse.getLoanOffsetAmount())
                    .subtract(scale(reimburse.getPaidAmount()));
            if (unpaidAmount.signum() == 0) {
                continue;
            }
            ProjectWeights weights = buildReimburseWeights(
                    reimburseItemMap.getOrDefault(reimburse.getId(), Collections.emptyList()),
                    reimburse.getProjectId());
            if (weights.totalWeight().signum() > 0) {
                distributeAmount(amountsByProject, unpaidAmount, weights, estimatedProjectIds);
            } else {
                addAmount(amountsByProject, reimburse.getProjectId(), unpaidAmount);
            }
        }
    }

    private void writeReimburseAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item,
                                          ErpFinReimburseDO reimburse) {
        List<ErpFinReimburseItemDO> sourceItems = reimburseService.getReimburseItemList(
                Collections.singletonList(item.getBizId()));
        ProjectWeights weights = buildReimburseWeights(
                sourceItems != null ? sourceItems : Collections.emptyList(),
                reimburse.getProjectId());
        Long fallbackProjectId = reimburse.getProjectId() != null
                ? reimburse.getProjectId() : payment.getProjectId();
        allocationWriter.writeWeightedAllocation(payment, item, weights.weights(), fallbackProjectId, false);
    }

    private Set<Long> resolveReimburseProjectIds(ErpFinReimburseDO reimburse) {
        Set<Long> projectIds = new LinkedHashSet<>();
        List<ErpFinReimburseItemDO> sourceItems = reimburseService.getReimburseItemList(
                Collections.singletonList(reimburse.getId()));
        if (CollUtil.isNotEmpty(sourceItems)) {
            for (ErpFinReimburseItemDO sourceItem : sourceItems) {
                Long projectId = sourceItem.getProjectId() != null
                        ? sourceItem.getProjectId() : reimburse.getProjectId();
                if (projectId != null) {
                    projectIds.add(projectId);
                }
            }
        }
        if (projectIds.isEmpty() && reimburse.getProjectId() != null) {
            projectIds.add(reimburse.getProjectId());
        }
        return projectIds;
    }

    private Map<Long, List<ErpFinReimburseItemDO>> loadReimburseItems(List<ErpFinReimburseDO> reimburses) {
        Set<Long> reimburseIds = new LinkedHashSet<>();
        reimburses.forEach(reimburse -> reimburseIds.add(reimburse.getId()));
        List<ErpFinReimburseItemDO> items = reimburseItemMapper.selectList(
                new LambdaQueryWrapper<ErpFinReimburseItemDO>()
                        .in(ErpFinReimburseItemDO::getReimburseId, reimburseIds));
        Map<Long, List<ErpFinReimburseItemDO>> itemMap = new LinkedHashMap<>();
        items.forEach(item -> itemMap.computeIfAbsent(item.getReimburseId(), key -> new ArrayList<>()).add(item));
        return itemMap;
    }

    private static ProjectWeights buildReimburseWeights(List<ErpFinReimburseItemDO> items,
                                                        Long fallbackProjectId) {
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        for (ErpFinReimburseItemDO item : items) {
            Long projectId = item.getProjectId() != null ? item.getProjectId() : fallbackProjectId;
            BigDecimal weight = scale(item.getAmount());
            if (projectId != null && weight.signum() > 0) {
                weights.merge(projectId, weight, BigDecimal::add);
            }
        }
        return new ProjectWeights(weights, sumWeights(weights));
    }

}
