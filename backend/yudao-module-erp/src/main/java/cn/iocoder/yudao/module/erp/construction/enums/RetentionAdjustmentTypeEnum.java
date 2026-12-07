package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 质保金调整类型枚举
 *
 * SETTLEMENT 结算调整（结算时自动生成） / MANUAL 手工调整
 */
@RequiredArgsConstructor
@Getter
public enum RetentionAdjustmentTypeEnum implements ArrayValuable<String> {

    SETTLEMENT("SETTLEMENT", "结算调整"),
    MANUAL("MANUAL", "手工调整");

    public static final String[] ARRAYS = Arrays.stream(values()).map(RetentionAdjustmentTypeEnum::getAdjustmentType).toArray(String[]::new);

    /**
     * 调整类型
     */
    private final String adjustmentType;
    /**
     * 调整类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String adjustmentType) {
        return adjustmentType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(adjustmentType));
    }

}
