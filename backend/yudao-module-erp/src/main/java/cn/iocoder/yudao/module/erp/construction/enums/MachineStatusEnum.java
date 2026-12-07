package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 机械档案状态枚举
 */
@RequiredArgsConstructor
@Getter
public enum MachineStatusEnum implements ArrayValuable<Integer> {

    ENABLE(0, "启用"),
    DISABLE(1, "停用");

    public static final Integer[] ARRAYS = Arrays.stream(values())
            .map(MachineStatusEnum::getStatus).toArray(Integer[]::new);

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
