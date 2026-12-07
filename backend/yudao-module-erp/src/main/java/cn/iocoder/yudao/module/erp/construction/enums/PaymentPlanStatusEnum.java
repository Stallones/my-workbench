package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 付款计划状态枚举
 *
 * 0 未执行 -> 10 已生成应收；40 已作废（仅 0 可作废）
 */
@RequiredArgsConstructor
@Getter
public enum PaymentPlanStatusEnum implements ArrayValuable<Integer> {

    PENDING(0, "未执行"),
    GENERATED(10, "已生成应收"),
    VOID(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(PaymentPlanStatusEnum::getStatus).toArray(Integer[]::new);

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
