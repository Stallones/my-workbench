package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 变更签证类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum EngChangeTypeEnum implements ArrayValuable<String> {

    OWNER_CHANGE("OWNER_CHANGE", "业主变更"),
    SITE_VISA("SITE_VISA", "现场签证"),
    DESIGN_CHANGE("DESIGN_CHANGE", "设计变更");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(EngChangeTypeEnum::getType).toArray(String[]::new);

    /**
     * 类型
     */
    private final String type;
    /**
     * 类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

}
