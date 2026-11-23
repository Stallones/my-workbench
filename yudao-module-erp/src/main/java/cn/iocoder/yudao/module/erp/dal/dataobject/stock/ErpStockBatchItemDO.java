package cn.iocoder.yudao.module.erp.dal.dataobject.stock;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;

/**
 * ERP 库存批次明细 DO
 *
 * remainCount 是库存数量权威；erp_stock.count 是同事务投影。
 */
@TableName("erp_stock_batch_item")
@KeySequence("erp_stock_batch_item_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockBatchItemDO extends BaseDO {

    @TableId
    private Long id;
    private Long batchId;
    private Long boqItemId;
    private String itemSource;
    private Long itemId;
    private String itemCode;
    private String itemName;
    private String spec;
    private String unit;
    /**
     * 采购入库行 / 甲供入库行 id
     */
    private Long sourceItemId;
    private BigDecimal inCount;
    private BigDecimal remainCount;
    private BigDecimal unitPrice;
    private BigDecimal taxPercent;
    private BigDecimal unitCostTaxIncl;
    private BigDecimal amountTaxIncl;

}
