package cn.iocoder.yudao.module.erp.service.stock.bo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 库存过账明细
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockPostItem {

    private Long boqItemId;
    private String itemSource;
    private Long itemId;
    /**
     * 来源明细 id：采购入库行 / 甲供入库行 / 消耗行
     */
    private Long sourceItemId;
    /**
     * 正数数量；OUT 时由 ledger 转为负数流水
     */
    private BigDecimal quantity;
    private String unit;
    private BigDecimal unitCostTaxIncl;
    private BigDecimal amountTaxIncl;
    /**
     * 指定批次明细 id；为空时按 FIFO。用于采购退货/甲供退回按原批次扣减。
     */
    private Long batchItemId;

    private String itemCode;
    private String itemName;
    private String spec;

}
