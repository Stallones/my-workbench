package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 发票台账状态枚举
 */
@RequiredArgsConstructor
@Getter
public enum FinInvoiceStatusEnum implements ArrayValuable<Integer> {

    ACTIVE(20, "已生效"),
    VOID(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values())
            .map(FinInvoiceStatusEnum::getStatus).toArray(Integer[]::new);

    private final Integer status;
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean isValid(Integer status) {
        return status != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(status));
    }

}
