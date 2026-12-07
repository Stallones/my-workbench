package cn.iocoder.yudao.module.erp.enums.stock;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Objects;

/**
 * 库存台账物料来源枚举
 */
@Getter
@AllArgsConstructor
public enum ErpStockItemSourceEnum {

    /**
     * 计价清单（主要承载甲供 A 料）
     */
    PRICING("PRICING", "计价清单"),
    /**
     * 物料清单 / 采购清单（主要承载采购 B 料）
     */
    CATALOG("CATALOG", "物料清单"),
    /**
     * V49 之前未映射到计价/物料清单的历史 BOQ 库存
     */
    BOQ_LEGACY("BOQ_LEGACY", "历史清单");

    private final String source;
    private final String name;

    public static String resolveByOwnerType(String ownerType) {
        return "A".equals(ownerType) ? PRICING.getSource() : CATALOG.getSource();
    }

    public static boolean isValid(String source) {
        for (ErpStockItemSourceEnum value : values()) {
            if (Objects.equals(value.getSource(), source)) {
                return true;
            }
        }
        return false;
    }

}
