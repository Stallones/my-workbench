package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 借支状态枚举
 *
 * 状态机：0 待放款 -> 10 已放款 -> 20 部分冲销 -> 30 已结清；40 作废
 */
@RequiredArgsConstructor
@Getter
public enum LoanStatusEnum implements ArrayValuable<Integer> {

    PENDING(0, "待放款"),
    PAID(10, "已放款"),
    PARTIAL_OFFSET(20, "部分冲销"),
    SETTLED(30, "已结清"),
    VOID(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(LoanStatusEnum::getStatus).toArray(Integer[]::new);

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
