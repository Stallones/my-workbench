package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 项目状态枚举
 */
@RequiredArgsConstructor
@Getter
public enum ProjectStatusEnum implements ArrayValuable<Integer> {

    NOT_STARTED(0, "未开工"),
    IN_PROGRESS(10, "在建"),
    COMPLETED(20, "已完工"),
    SETTLED(30, "已结算"),
    CLOSED(40, "已关闭");

    public static final Integer[] ARRAYS = Arrays.stream(values()).map(ProjectStatusEnum::getStatus).toArray(Integer[]::new);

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
