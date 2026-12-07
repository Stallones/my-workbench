package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 机械月结状态枚举
 */
@RequiredArgsConstructor
@Getter
public enum MachineSettlementStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    CONFIRMED(10, "已确认"),
    PARTIAL_PAID(15, "部分付款"),
    PAID(20, "已付清"),
    VOID(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values())
            .map(MachineSettlementStatusEnum::getStatus).toArray(Integer[]::new);

    private final Integer status;
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

    public static boolean isValid(Integer status) {
        return status != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(status));
    }

    /**
     * 是否已过账（可形成应付）
     */
    public static boolean isPosted(Integer status) {
        return CONFIRMED.getStatus().equals(status)
                || PARTIAL_PAID.getStatus().equals(status)
                || PAID.getStatus().equals(status);
    }

    /**
     * 是否可继续付款
     */
    public static boolean isPayable(Integer status) {
        return CONFIRMED.getStatus().equals(status) || PARTIAL_PAID.getStatus().equals(status);
    }

}
