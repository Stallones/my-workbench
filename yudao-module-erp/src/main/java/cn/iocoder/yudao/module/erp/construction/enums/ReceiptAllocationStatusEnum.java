package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 收款核销分配状态枚举
 *
 * 0 正常 / 40 已作废
 */
@RequiredArgsConstructor
@Getter
public enum ReceiptAllocationStatusEnum implements ArrayValuable<Integer> {

    NORMAL(0, "正常"),
    VOID(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ReceiptAllocationStatusEnum::getStatus).toArray(Integer[]::new);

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
