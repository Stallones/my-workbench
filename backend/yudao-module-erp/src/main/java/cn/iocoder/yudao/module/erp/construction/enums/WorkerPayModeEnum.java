package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 工人计薪方式枚举
 */
@RequiredArgsConstructor
@Getter
public enum WorkerPayModeEnum implements ArrayValuable<String> {

    DAILY("DAILY", "按日记工"),
    MONTHLY("MONTHLY", "固定月薪");

    public static final String[] ARRAYS = Arrays.stream(values()).map(WorkerPayModeEnum::getMode).toArray(String[]::new);

    /**
     * 计薪方式编码
     */
    private final String mode;
    /**
     * 计薪方式名称
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String mode) {
        return mode != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(mode));
    }

}
