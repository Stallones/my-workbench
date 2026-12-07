package cn.iocoder.yudao.module.erp.enums.stock;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * erp_stock_in / erp_stock_out 场景
 *
 * P1 只保留：甲供入库 OWNER_SUPPLIED、甲供退回 OWNER_RETURN；
 * OTHER 为旧其它出入库归档，写接口下线。
 */
@RequiredArgsConstructor
@Getter
public enum ErpStockSceneEnum {

    OTHER("OTHER", "其它出入库（归档）"),
    OWNER_SUPPLIED("OWNER_SUPPLIED", "甲供入库"),
    OWNER_RETURN("OWNER_RETURN", "甲供退回");

    private final String scene;
    private final String name;

}
