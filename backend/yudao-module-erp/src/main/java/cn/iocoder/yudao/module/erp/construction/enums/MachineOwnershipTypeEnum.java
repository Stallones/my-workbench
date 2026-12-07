package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 机械权属类型枚举
 *
 * 外租机械可录台班并进入月结；自有机械仅用于油料/维修报销归属。
 */
@RequiredArgsConstructor
@Getter
public enum MachineOwnershipTypeEnum implements ArrayValuable<String> {

    LEASED("LEASED", "外租机械"),
    OWNED("OWNED", "自有机械");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(MachineOwnershipTypeEnum::getType).toArray(String[]::new);

    private final String type;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String type) {
        return type != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(type));
    }

}
