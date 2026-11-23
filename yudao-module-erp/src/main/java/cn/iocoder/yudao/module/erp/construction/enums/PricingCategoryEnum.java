package cn.iocoder.yudao.module.erp.construction.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 计价清单精细分类枚举（11 类）
 */
@Getter
@AllArgsConstructor
public enum PricingCategoryEnum {

    LOW_PRESSURE_PIPE("LOW_PRESSURE_PIPE", "低压管道", PricingSpecModeEnum.STANDARD),
    LOW_PRESSURE_FLANGE("LOW_PRESSURE_FLANGE", "低压法兰", PricingSpecModeEnum.STANDARD),
    LOW_PRESSURE_VALVE("LOW_PRESSURE_VALVE", "低压阀门", PricingSpecModeEnum.STANDARD),
    LOW_PRESSURE_FITTING("LOW_PRESSURE_FITTING", "低压管件", PricingSpecModeEnum.STANDARD),
    MID_PRESSURE_PIPE("MID_PRESSURE_PIPE", "中压管道", PricingSpecModeEnum.STANDARD),
    MID_PRESSURE_FLANGE("MID_PRESSURE_FLANGE", "中压法兰", PricingSpecModeEnum.STANDARD),
    MID_PRESSURE_VALVE("MID_PRESSURE_VALVE", "中压阀门", PricingSpecModeEnum.STANDARD),
    MID_PRESSURE_FITTING("MID_PRESSURE_FITTING", "中压管件", PricingSpecModeEnum.STANDARD),
    ELECTRIC_INSTRUMENT("ELECTRIC_INSTRUMENT", "电气仪表", PricingSpecModeEnum.CUSTOM),
    EQUIPMENT("EQUIPMENT", "设备", PricingSpecModeEnum.CUSTOM),
    OTHER("OTHER", "其他", PricingSpecModeEnum.CUSTOM);

    private final String category;
    private final String name;
    private final PricingSpecModeEnum defaultSpecMode;

    public static PricingCategoryEnum of(String category) {
        if (category == null) {
            return null;
        }
        for (PricingCategoryEnum value : values()) {
            if (value.category.equals(category)) {
                return value;
            }
        }
        return null;
    }

    public static boolean isValid(String category) {
        return of(category) != null;
    }

    public static String resolveName(String category) {
        PricingCategoryEnum value = of(category);
        return value != null ? value.getName() : "";
    }

}
