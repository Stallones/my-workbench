package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseItemDO;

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

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}
