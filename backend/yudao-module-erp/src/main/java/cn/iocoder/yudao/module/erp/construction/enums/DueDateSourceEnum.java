package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 应收到期日来源枚举
 *
 * PLAN 付款计划 / TERMS 合同账期 / MANUAL 手工指定
 */
@RequiredArgsConstructor
@Getter
public enum DueDateSourceEnum implements ArrayValuable<String> {

    PLAN("PLAN", "付款计划"),
    TERMS("TERMS", "合同账期"),
    MANUAL("MANUAL", "手工指定");

    public static final String[] ARRAYS = Arrays.stream(values()).map(DueDateSourceEnum::getDueDateSource).toArray(String[]::new);

    /**
     * 到期日来源
     */
    private final String dueDateSource;
    /**
     * 来源名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String dueDateSource) {
        return dueDateSource != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(dueDateSource));
    }

}
