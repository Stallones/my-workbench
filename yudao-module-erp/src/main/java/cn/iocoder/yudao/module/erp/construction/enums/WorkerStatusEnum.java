package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 工人状态枚举
 */
@RequiredArgsConstructor
@Getter
public enum WorkerStatusEnum implements ArrayValuable<Integer> {

    ACTIVE(0, "在职"),
    LEFT(10, "退场"),
    DISABLED(20, "停用");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(WorkerStatusEnum::getStatus).toArray(Integer[]::new);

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
