package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 机械月结明细类型枚举
 */
@RequiredArgsConstructor
@Getter
public enum MachineSettlementItemTypeEnum implements ArrayValuable<String> {

    SHIFT("SHIFT", "台班明细"),
    ADJUST("ADJUST", "调整扣减");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(MachineSettlementItemTypeEnum::getType).toArray(String[]::new);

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
