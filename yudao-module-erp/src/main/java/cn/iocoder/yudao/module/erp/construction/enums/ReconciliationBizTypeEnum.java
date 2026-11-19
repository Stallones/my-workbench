package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 对账明细业务类型枚举
 *
 * CONTRACT 合同（仅备注，不参与期末） / MEASUREMENT 计量 / RECEIVABLE 应收 /
 * INVOICE 发票（P2 预留） / RECEIPT 收款 / ADJUSTMENT 调整
 */
@RequiredArgsConstructor
@Getter
public enum ReconciliationBizTypeEnum implements ArrayValuable<String> {

    CONTRACT("CONTRACT", "合同"),
    MEASUREMENT("MEASUREMENT", "计量"),
    RECEIVABLE("RECEIVABLE", "应收"),
    INVOICE("INVOICE", "发票"),
    RECEIPT("RECEIPT", "收款"),
    ADJUSTMENT("ADJUSTMENT", "调整");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ReconciliationBizTypeEnum::getBizType).toArray(String[]::new);

    /**
     * 业务类型
     */
    private final String bizType;
    /**
     * 业务类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String bizType) {
        return bizType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(bizType));
    }

}
