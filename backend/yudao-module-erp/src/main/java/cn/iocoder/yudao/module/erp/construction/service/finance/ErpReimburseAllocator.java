package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimbursePurchaseInDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * erp 报销审批金额分摊工具
 *
 * 头 approvedAmount 按明细 amount 占比分摊，尾差落最后一条，保证分摊合计等于审批金额。
 */
public final class ErpReimburseAllocator {

    private static final int AMOUNT_SCALE = 6;

    private ErpReimburseAllocator() {
    }

    /**
     * 计算报销单实际可付/可并入工资的金额
     *
     * 审批金额中已用于冲抵借支的部分不再对外付款，因此可付金额 = approvedAmount - loanOffsetAmount，最低为 0。
     *
     * @param approvedAmount   审批金额
     * @param loanOffsetAmount 冲借支金额
     * @return 可付金额（scale=6）
     */
    public static BigDecimal calculatePayableAmount(BigDecimal approvedAmount, BigDecimal loanOffsetAmount) {
        return nullToZero(approvedAmount)
                .subtract(nullToZero(loanOffsetAmount))
                .max(BigDecimal.ZERO)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 按明细金额占比分摊审批金额
     *
     * @param items          报销明细（按 id 升序）
     * @param approvedAmount 审批金额
     * @return 明细编号 -> 分摊金额
     */
    public static Map<Long, BigDecimal> allocate(List<ErpFinReimburseItemDO> items,
                                                 BigDecimal approvedAmount) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        if (items == null || items.isEmpty()) {
            return result;
        }
        BigDecimal total = items.stream()
                .map(item -> nullToZero(item.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal target = nullToZero(approvedAmount).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal allocated = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        for (int i = 0; i < items.size(); i++) {
            ErpFinReimburseItemDO item = items.get(i);
            BigDecimal amount;
            if (i == items.size() - 1) {
                // 最后一条承接尾差，保证合计精确等于审批金额
                amount = target.subtract(allocated);
            } else if (total.signum() == 0) {
                amount = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            } else {
                amount = target.multiply(nullToZero(item.getAmount()))
                        .divide(total, AMOUNT_SCALE, RoundingMode.HALF_UP);
                allocated = allocated.add(amount);
            }
            result.put(item.getId(), amount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        }
        return result;
    }

    /**
     * 按采购入库关联金额占比分摊审批金额
     *
     * 同一采购入库单可能有多条关联行，先按入库单合并权重；尾差落最后一张入库单，
     * 保证分摊合计精确等于审批金额，且不会超过关联金额合计。
     *
     * @param links          报销-采购入库关联行
     * @param approvedAmount 审批金额
     * @return 采购入库单编号 -> 本次实际转移金额
     */
    public static Map<Long, BigDecimal> allocatePurchaseIns(
            List<ErpFinReimbursePurchaseInDO> links, BigDecimal approvedAmount) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        if (links == null || links.isEmpty()) {
            return result;
        }
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        for (ErpFinReimbursePurchaseInDO link : links) {
            if (link.getPurchaseInId() == null) {
                continue;
            }
            weights.merge(link.getPurchaseInId(), nullToZero(link.getAmount()), BigDecimal::add);
        }
        if (weights.isEmpty()) {
            return result;
        }
        BigDecimal total = weights.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal target = nullToZero(approvedAmount)
                .min(total)
                .max(BigDecimal.ZERO)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal allocated = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 固定按入库单编号分摊尾差，确保审批、结清、回滚和展示始终使用同一组金额。
        List<Long> purchaseInIds = weights.keySet().stream().sorted().toList();
        for (int i = 0; i < purchaseInIds.size(); i++) {
            Long purchaseInId = purchaseInIds.get(i);
            BigDecimal amount;
            if (i == purchaseInIds.size() - 1) {
                amount = target.subtract(allocated);
            } else if (total.signum() == 0) {
                amount = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            } else {
                amount = target.multiply(weights.get(purchaseInId))
                        .divide(total, AMOUNT_SCALE, RoundingMode.HALF_UP);
                allocated = allocated.add(amount);
            }
            result.put(purchaseInId, amount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        }
        return result;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
