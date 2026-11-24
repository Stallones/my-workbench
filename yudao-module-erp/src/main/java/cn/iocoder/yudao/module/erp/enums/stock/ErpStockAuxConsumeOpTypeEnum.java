package cn.iocoder.yudao.module.erp.enums.stock;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 乙供辅材核销方式
 */
@RequiredArgsConstructor
@Getter
public enum ErpStockAuxConsumeOpTypeEnum {

    DIRECT_USE("DIRECT_USE", "直接领用消耗"),
    MARK_EMPTY("MARK_EMPTY", "批量标记用完"),
    PHYSICAL_ADJUST("PHYSICAL_ADJUST", "实盘余量核销"),
    RESTOCK_CLEAR("RESTOCK_CLEAR", "采购补货顺手核销");

    private final String type;
    private final String name;

    public static boolean isValid(String type) {
        for (ErpStockAuxConsumeOpTypeEnum value : values()) {
            if (value.type.equals(type)) {
                return true;
            }
        }
        return false;
    }

}
