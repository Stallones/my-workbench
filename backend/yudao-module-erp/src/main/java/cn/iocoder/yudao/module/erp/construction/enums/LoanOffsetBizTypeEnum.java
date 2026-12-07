package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 借支冲销业务类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum LoanOffsetBizTypeEnum implements ArrayValuable<String> {

    PAYROLL("PAYROLL", "工资冲销"),
    REIMBURSE("REIMBURSE", "报销冲销"),
    CASH_REPAY("CASH_REPAY", "现金还款"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(LoanOffsetBizTypeEnum::getBizType).toArray(String[]::new);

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
