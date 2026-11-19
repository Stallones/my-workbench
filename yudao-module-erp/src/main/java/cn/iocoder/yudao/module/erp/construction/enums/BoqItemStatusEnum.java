package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp BOQ 清单项状态枚举
 *
 * 0 启用 / 20 停用；停用只阻止新计量，不影响历史。
 */
@RequiredArgsConstructor
@Getter
public enum BoqItemStatusEnum implements ArrayValuable<Integer> {

    ENABLED(0, "启用"),
    DISABLED(20, "停用");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(BoqItemStatusEnum::getStatus).toArray(Integer[]::new);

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
