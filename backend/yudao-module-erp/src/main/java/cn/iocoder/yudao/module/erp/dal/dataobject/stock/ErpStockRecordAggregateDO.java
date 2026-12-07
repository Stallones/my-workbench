package cn.iocoder.yudao.module.erp.dal.dataobject.stock;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 库存流水分组聚合（只读投影）
 */
@Data
public class ErpStockRecordAggregateDO {

    private BigDecimal totalInCount;
    private BigDecimal totalReturnCount;
    private BigDecimal totalConsumeCount;

}
