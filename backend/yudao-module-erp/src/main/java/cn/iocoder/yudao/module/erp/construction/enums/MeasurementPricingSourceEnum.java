package cn.iocoder.yudao.module.erp.construction.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 月度计量计价方式
 */
@Getter
@AllArgsConstructor
public enum MeasurementPricingSourceEnum {

    BOQ("BOQ", "合同清单价"),
    QUOTA("QUOTA", "定额价"),
    NEGOTIATED("NEGOTIATED", "协商定价");

    private final String source;
    private final String name;

    public static boolean isValid(String source) {
        for (MeasurementPricingSourceEnum value : values()) {
            if (value.source.equals(source)) {
                return true;
            }
        }
        return false;
    }

}
