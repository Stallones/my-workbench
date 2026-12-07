package cn.iocoder.yudao.module.erp.enums.stock;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 库存来源类型
 */
@RequiredArgsConstructor
@Getter
public enum ErpStockSourceTypeEnum {

    PURCHASE_IN("PURCHASE_IN", "采购入库"),
    OWNER_SUPPLIED("OWNER_SUPPLIED", "甲供入库"),
    MEASUREMENT("MEASUREMENT", "计量消耗"),
    PROGRESS("PROGRESS", "进度消耗"),
    PURCHASE_RETURN("PURCHASE_RETURN", "采购退货"),
    OWNER_RETURN("OWNER_RETURN", "甲供退回"),
    OPENING("OPENING", "期初"),
    AUX_CONSUME("AUX_CONSUME", "乙供辅材核销"),
    DAILY_MEASURE("DAILY_MEASURE", "每日计量消耗");

    private final String type;
    private final String name;

}
