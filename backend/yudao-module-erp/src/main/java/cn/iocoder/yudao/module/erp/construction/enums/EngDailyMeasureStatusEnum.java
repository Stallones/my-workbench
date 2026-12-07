package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 每日计量单状态枚举
 */
@AllArgsConstructor
@Getter
public enum EngDailyMeasureStatusEnum implements ArrayValuable<Integer> {

    DRAFT(0, "草稿"),
    CONFIRMED(10, "已确认"),
    VOID(40, "已作废");

    public static final Integer[] ARRAYS = Arrays.stream(values())
            .map(EngDailyMeasureStatusEnum::getStatus)
            .toArray(Integer[]::new);

    private final Integer status;
    private final String name;

    @Override
    public Integer[] array() {
        return ARRAYS;
    }

}
