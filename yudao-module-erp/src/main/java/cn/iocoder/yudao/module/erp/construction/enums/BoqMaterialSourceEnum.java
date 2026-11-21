package cn.iocoder.yudao.module.erp.construction.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 项目物料来源
 *
 * CONTRACT 合同清单（WORK） / PURCHASE 采购辅材 / OWNER_EXTRA 合同外甲供。
 */
@RequiredArgsConstructor
@Getter
public enum BoqMaterialSourceEnum {

    CONTRACT("CONTRACT", "合同清单"),
    PURCHASE("PURCHASE", "采购辅材"),
    OWNER_EXTRA("OWNER_EXTRA", "合同外甲供");

    private final String source;
    private final String name;

    public static boolean isValid(String source) {
        for (BoqMaterialSourceEnum value : values()) {
            if (value.source.equals(source)) {
                return true;
            }
        }
        return false;
    }

}
