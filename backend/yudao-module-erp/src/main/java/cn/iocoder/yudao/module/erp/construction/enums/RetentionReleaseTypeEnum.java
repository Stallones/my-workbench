package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 质保金释放类型枚举
 *
 * PARTIAL 部分释放 / FULL 全部释放
 */
@RequiredArgsConstructor
@Getter
public enum RetentionReleaseTypeEnum implements ArrayValuable<String> {

    PARTIAL("PARTIAL", "部分释放"),
    FULL("FULL", "全部释放");

    public static final String[] ARRAYS = Arrays.stream(values()).map(RetentionReleaseTypeEnum::getReleaseType).toArray(String[]::new);

    /**
     * 释放类型
     */
    private final String releaseType;
    /**
     * 释放类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String releaseType) {
        return releaseType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(releaseType));
    }

}
