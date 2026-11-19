package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 应收状态枚举
 *
 * 0 待收款 / 10 部分收款 / 20 已收清 / 40 已作废
 */
@RequiredArgsConstructor
@Getter
public enum ReceivableStatusEnum implements ArrayValuable<Integer> {

    PENDING(0, "待收款"),
    PARTIAL(10, "部分收款"),
    RECEIVED(20, "已收清"),
    VOID(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ReceivableStatusEnum::getStatus).toArray(Integer[]::new);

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
