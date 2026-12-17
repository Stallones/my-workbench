package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * 应付台账与付款分摊共享的纯数值、状态与行构造工具。
 */
public final class PayableAmountSupport {

    public static final int AMOUNT_SCALE = 6;
    public static final Integer PAYABLE_STATUS_UNPAID = 0;
    public static final Integer PAYABLE_STATUS_PARTIAL = 10;
    public static final Integer PAYABLE_STATUS_PAID = 20;
    public static final String MULTI_PROJECT_NAME = "多项目/全公司";
    public static final String UNASSIGNED_PROJECT_NAME = "未归属项目";

    public static final String SOURCE_GROUP_PURCHASE = "PURCHASE";
    public static final String SOURCE_GROUP_MACHINE = "MACHINE";
    public static final String SOURCE_GROUP_MEAL = "MEAL";

    private PayableAmountSupport() {
    }

    public record ProjectWeights(Map<Long, BigDecimal> weights, BigDecimal totalWeight) {
    }

    public static BigDecimal scale(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    public static Set<Long> projectIdSet(Long projectId) {
        return projectId != null ? Collections.singleton(projectId) : Collections.emptySet();
    }

    /**
     * 按权重分摊金额：先乘后除，避免 ratio 先四舍五入放大尾差。
     */
    public static BigDecimal proportionalShare(BigDecimal amount, BigDecimal weight, BigDecimal totalWeight) {
        if (totalWeight.signum() == 0) {
            return zero();
        }
        return scale(amount.multiply(weight)
                .divide(totalWeight, AMOUNT_SCALE, RoundingMode.HALF_UP));
    }

    public static BigDecimal sumWeights(Map<Long, BigDecimal> weights) {
        return weights.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 项目归属唯一时返回该项目；明细包含多个项目或无法归属返回 null。
     * 有明细项目权重时以明细为准，权重为空时才回退到单头项目。
     */
    public static Long resolveSingleProject(Long fallbackProjectId, ProjectWeights weights) {
        if (!weights.weights().isEmpty()) {
            return weights.weights().size() == 1
                    ? weights.weights().keySet().iterator().next() : null;
        }
        return fallbackProjectId;
    }

    /**
     * 按明细项目占比把未付余额估算分摊到指定项目；无法归属的部分不落任何项目。
     * 多项目权重分摊时标记为估算项目；分摊额为 0 的项目不标记，避免误报。
     */
    public static void distributeAmount(Map<Long, BigDecimal> result, BigDecimal amount,
                                        ProjectWeights weights, Set<Long> estimatedProjectIds) {
        if (weights.totalWeight().signum() <= 0) {
            return;
        }
        boolean proportional = weights.weights().size() > 1;
        weights.weights().forEach((projectId, weight) -> {
            if (!result.containsKey(projectId)) {
                return;
            }
            BigDecimal share = amount.multiply(weight)
                    .divide(weights.totalWeight(), AMOUNT_SCALE, RoundingMode.HALF_UP);
            addAmount(result, projectId, share);
            if (proportional && share.signum() != 0) {
                estimatedProjectIds.add(projectId);
            }
        });
    }

    public static void addAmount(Map<Long, BigDecimal> amounts, Long projectId, BigDecimal amount) {
        if (projectId == null || !amounts.containsKey(projectId)) {
            return;
        }
        amounts.put(projectId, scale(amounts.get(projectId).add(scale(amount))));
    }

    public static Long resolveAllocationProject(Long sourceProjectId, ErpFinPaymentDO payment) {
        return sourceProjectId != null ? sourceProjectId : payment.getProjectId();
    }

    /**
     * 应付状态：按绝对值比较，兼容采购退货的负应付/负已退。
     */
    public static Integer resolveStatus(BigDecimal totalAmount, BigDecimal paidAmount) {
        BigDecimal absTotal = totalAmount.abs();
        BigDecimal absPaid = paidAmount.abs();
        if (absTotal.signum() == 0 || absPaid.compareTo(absTotal) >= 0) {
            return PAYABLE_STATUS_PAID;
        }
        return absPaid.signum() > 0 ? PAYABLE_STATUS_PARTIAL : PAYABLE_STATUS_UNPAID;
    }

    public static String statusName(Integer status) {
        if (PAYABLE_STATUS_UNPAID.equals(status)) {
            return "未付";
        }
        if (PAYABLE_STATUS_PARTIAL.equals(status)) {
            return "部分付款";
        }
        return "已付清";
    }

    public static PayableRespVO buildPayableRow(
            String sourceType, String sourceTypeName, Long sourceId, String sourceNo,
            LocalDate sourceDate, Long projectId, String emptyProjectName,
            String payeeType, Long payeeId, BigDecimal totalAmount, BigDecimal paidAmount,
            boolean projectAllocationEstimated) {
        BigDecimal total = scale(totalAmount);
        BigDecimal paid = scale(paidAmount);
        // 正向应付不得出现已付超过应付（跨项目比例分摊/并发付款尾差），否则应付池会出现负未付行
        if (total.signum() > 0 && paid.compareTo(total) > 0) {
            paid = total;
        }
        BigDecimal unpaid = total.subtract(paid).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        Integer status = resolveStatus(total, paid);
        PayableRespVO row = new PayableRespVO();
        row.setSourceType(sourceType);
        row.setSourceTypeName(sourceTypeName);
        row.setSourceId(sourceId);
        row.setSourceNo(sourceNo);
        row.setSourceDate(sourceDate);
        row.setProjectId(projectId);
        row.setProjectName(projectId != null ? null : emptyProjectName);
        row.setPayeeType(payeeType);
        row.setPayeeId(payeeId);
        row.setTotalAmount(total);
        row.setPaidAmount(paid);
        row.setUnpaidAmount(unpaid);
        row.setStatus(status);
        row.setStatusName(statusName(status));
        row.setProjectAllocationEstimated(projectAllocationEstimated);
        return row;
    }

}
