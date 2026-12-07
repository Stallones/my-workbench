package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * BOQ 清单项类型
 *
 * WORK：工作项，用于计量；MATERIAL：材料项，用于采购/甲供/库存/消耗。
 */
@RequiredArgsConstructor
@Getter
public enum BoqItemTypeEnum implements ArrayValuable<String> {

    WORK("WORK", "工作项"),
    MATERIAL("MATERIAL", "材料项");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(BoqItemTypeEnum::getType).toArray(String[]::new);

    private final String type;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return Arrays.stream(values()).anyMatch(item -> item.type.equals(type));
    }

    public static boolean isMaterial(String type) {
        return MATERIAL.type.equals(type);
    }

    public static boolean isWork(String type) {
        return WORK.type.equals(type);
    }

}
