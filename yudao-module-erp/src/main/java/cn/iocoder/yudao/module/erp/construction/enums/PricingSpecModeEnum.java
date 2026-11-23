package cn.iocoder.yudao.module.erp.construction.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 计价清单口径模式枚举
 */
@Getter
@AllArgsConstructor
public enum PricingSpecModeEnum {

    STANDARD("STANDARD", "统一口径"),
    CUSTOM("CUSTOM", "非标");

    private final String specMode;
    private final String name;

    public static PricingSpecModeEnum of(String specMode) {
        if (specMode == null) {
            return null;
        }
        for (PricingSpecModeEnum value : values()) {
            if (value.specMode.equals(specMode)) {
                return value;
            }
        }
        return null;
    }

    public static boolean isValid(String specMode) {
        return of(specMode) != null;
    }

    public static String resolveName(String specMode) {
        PricingSpecModeEnum value = of(specMode);
        return value != null ? value.getName() : "";
    }

}
