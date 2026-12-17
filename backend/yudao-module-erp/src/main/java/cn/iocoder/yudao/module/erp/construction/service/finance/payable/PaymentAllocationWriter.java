package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ALLOCATION_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ALLOCATION_SUM_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.AMOUNT_SCALE;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.scale;
import static cn.iocoder.yudao.module.erp.construction.service.finance.payable.PayableAmountSupport.zero;

/**
 * 付款明细项目分摊写入器：封装 EXACT 单项目直落与 PROPORTIONAL 多项目净额占比拆分（尾差落最大占比项目）。
 */
@Component
public class PaymentAllocationWriter {

    private final ErpFinPaymentItemProjectMapper paymentItemProjectMapper;

    public PaymentAllocationWriter(ErpFinPaymentItemProjectMapper paymentItemProjectMapper) {
        this.paymentItemProjectMapper = paymentItemProjectMapper;
    }

    /**
     * 写 1 条 EXACT 分摊；projectId 为空表示无法归属，清理旧分摊但不写新分摊。
     */
    public void writeExactAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item, Long projectId) {
        if (projectId == null) {
            clearAllocations(item.getId());
            return;
        }
        Map<Long, BigDecimal> allocations = new LinkedHashMap<>();
        allocations.put(projectId, scale(item.getAmount()));
        replaceAllocations(payment, item, allocations, ErpFinPaymentItemProjectDO.BASIS_EXACT);
    }

    /**
     * 根据项目权重写 EXACT（单项目/兜底）或 PROPORTIONAL（多项目）分摊。
     *
     * @param requireProject 为 true 时若权重与兜底项目均为空则抛出 {@code PAYMENT_ALLOCATION_AMOUNT_INVALID}
     */
    public void writeWeightedAllocation(
            ErpFinPaymentDO payment,
            ErpFinPaymentItemDO item,
            Map<Long, BigDecimal> weights,
            Long fallbackProjectId,
            boolean requireProject) {
        if (CollUtil.isEmpty(weights)) {
            if (fallbackProjectId != null) {
                writeExactAllocation(payment, item, fallbackProjectId);
                return;
            }
            if (requireProject) {
                throw exception(PAYMENT_ALLOCATION_AMOUNT_INVALID);
            }
            clearAllocations(item.getId());
            return;
        }
        if (weights.size() == 1) {
            writeExactAllocation(payment, item, weights.keySet().iterator().next());
            return;
        }
        writeProportionalAllocation(payment, item, weights);
    }

    public void clearAllocations(Long paymentItemId) {
        paymentItemProjectMapper.deleteByPaymentItemId(paymentItemId);
    }

    private void writeProportionalAllocation(ErpFinPaymentDO payment, ErpFinPaymentItemDO item,
                                             Map<Long, BigDecimal> weights) {
        BigDecimal totalWeight = weights.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalWeight.signum() <= 0) {
            throw exception(PAYMENT_ALLOCATION_AMOUNT_INVALID);
        }
        // 最大占比项目兜底尾差；占比相同按项目编号升序保证结果稳定
        List<Map.Entry<Long, BigDecimal>> entries = new ArrayList<>(weights.entrySet());
        entries.sort(Map.Entry.<Long, BigDecimal>comparingByValue().reversed()
                .thenComparing(Map.Entry.<Long, BigDecimal>comparingByKey()));
        Long largestProjectId = entries.get(0).getKey();
        BigDecimal amount = scale(item.getAmount());
        Map<Long, BigDecimal> allocations = new LinkedHashMap<>();
        BigDecimal allocatedSum = zero();
        for (int i = 1; i < entries.size(); i++) {
            Map.Entry<Long, BigDecimal> entry = entries.get(i);
            BigDecimal share = amount.multiply(entry.getValue())
                    .divide(totalWeight, AMOUNT_SCALE, RoundingMode.HALF_UP);
            if (share.signum() != 0) {
                allocations.put(entry.getKey(), share);
                allocatedSum = allocatedSum.add(share);
            }
        }
        BigDecimal largestShare = amount.subtract(allocatedSum).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        if (largestShare.signum() != 0 || allocations.isEmpty()) {
            allocations.put(largestProjectId, largestShare);
        }
        replaceAllocations(payment, item, allocations, ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL);
    }

    private void replaceAllocations(ErpFinPaymentDO payment, ErpFinPaymentItemDO item,
                                    Map<Long, BigDecimal> allocations, String allocationBasis) {
        paymentItemProjectMapper.deleteByPaymentItemId(item.getId());
        if (CollUtil.isEmpty(allocations)) {
            return;
        }
        BigDecimal allocatedSum = allocations.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal itemAmount = scale(item.getAmount());
        if (allocatedSum.compareTo(itemAmount) != 0) {
            throw exception(PAYMENT_ALLOCATION_SUM_MISMATCH, item.getId(), allocatedSum, itemAmount);
        }
        allocations.forEach((projectId, amount) -> paymentItemProjectMapper.insert(
                ErpFinPaymentItemProjectDO.builder()
                        .paymentId(payment.getId())
                        .paymentItemId(item.getId())
                        .projectId(projectId)
                        .amount(scale(amount))
                        .allocationBasis(allocationBasis)
                        .build()));
    }

}
