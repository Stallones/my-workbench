package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 月度计量状态枚举
 *
 * 状态机：0 草稿 -> 10 已申报 -> 20 已审定；40 已作废
 */
@RequiredArgsConstructor
@Getter
public enum MeasurementStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    DECLARED(10, "已申报"),
    APPROVED(20, "已审定"),
    VOID(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(MeasurementStatusEnum::getStatus).toArray(Integer[]::new);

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
