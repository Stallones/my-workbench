package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 记工单状态枚举
 */
@RequiredArgsConstructor
@Getter
public enum WorkLogStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    SUBMITTED(5, "待确认"),
    CONFIRMED(10, "已确认"),
    VOIDED(20, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(WorkLogStatusEnum::getStatus).toArray(Integer[]::new);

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
