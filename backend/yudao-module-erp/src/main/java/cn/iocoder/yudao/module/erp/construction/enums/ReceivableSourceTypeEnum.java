package cn.iocoder.yudao.module.erp.construction.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * erp 应收来源类型枚举
 *
 * MEASUREMENT/RETAINAGE 为自动来源，只能由源单生成/作废；
 * SETTLEMENT/ADVANCE/OPENING/OTHER 为手工来源。
 */
@RequiredArgsConstructor
@Getter
public enum ReceivableSourceTypeEnum implements ArrayValuable<String> {

    MEASUREMENT("MEASUREMENT", "计量"),
    SETTLEMENT("SETTLEMENT", "结算"),
    RETAINAGE("RETAINAGE", "质保金"),
    ADVANCE("ADVANCE", "预付款"),
    OPENING("OPENING", "期初"),
    OTHER("OTHER", "其他");

    public static final String[] ARRAYS = Arrays.stream(values()).map(ReceivableSourceTypeEnum::getSourceType).toArray(String[]::new);

    /**
     * 来源类型
     */
    private final String sourceType;
    /**
     * 来源类型名
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static boolean isValid(String sourceType) {
        return sourceType != null && Arrays.stream(ARRAYS).anyMatch(item -> item.equals(sourceType));
    }

    /**
     * 是否为手工来源（P2a 手工建单允许的来源）
     *
     * @param sourceType 来源类型
     * @return 是否手工来源
     */
    public static boolean isManual(String sourceType) {
        return SETTLEMENT.getSourceType().equals(sourceType)
                || ADVANCE.getSourceType().equals(sourceType)
                || OPENING.getSourceType().equals(sourceType)
                || OTHER.getSourceType().equals(sourceType);
    }

    /**
     * 是否为自动来源（只能通过源单处理）
     *
     * @param sourceType 来源类型
     * @return 是否自动来源
     */
    public static boolean isAuto(String sourceType) {
        return MEASUREMENT.getSourceType().equals(sourceType)
                || RETAINAGE.getSourceType().equals(sourceType);
    }

}
