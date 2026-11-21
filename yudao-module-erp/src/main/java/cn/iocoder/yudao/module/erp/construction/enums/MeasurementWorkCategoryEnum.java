package cn.iocoder.yudao.module.erp.construction.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 月度计量业务分类
 */
@Getter
@AllArgsConstructor
public enum MeasurementWorkCategoryEnum {

    NEW_INSTALL("NEW_INSTALL", "装新清单工件"),
    DEMOLITION("DEMOLITION", "旧件拆除"),
    CHANGE_VISA("CHANGE_VISA", "签证变更"),
    REWORK("REWORK", "返工计量");

    private final String category;
    private final String name;

    public static boolean isValid(String category) {
        for (MeasurementWorkCategoryEnum value : values()) {
            if (value.category.equals(category)) {
                return true;
            }
        }
        return false;
    }

}
