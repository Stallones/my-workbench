package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 月工资单状态枚举
 */
@RequiredArgsConstructor
@Getter
public enum PayrollStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    CONFIRMED(10, "已确认"),
    PAID(20, "已发放"),
    VOIDED(30, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(PayrollStatusEnum::getStatus).toArray(Integer[]::new);

    /**
     * 状态
     */
    private final Integer status;
    /**
     * 状态名
     */
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean isValid(Integer status) {
        return status != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(status));
    }

}
