package cn.iocoder.yudao.module.erp.service.stock.bo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 库存消耗更正命令：把某条已过账消耗行的绝对数量从 oldQuantity 调整为 newQuantity，
 * 只生成 104 更正流水（补扣或退回原批次），不改计量金额/应收。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpStockConsumptionCorrectCmd {

    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private Long projectId;
    private Long contractId;
    private Long warehouseId;
    private String ownerType;

    private Long boqItemId;
    private String itemSource;
    private Long itemId;
    /**
     * 消耗行 id，作为更正流水的 source_item_id
     */
    private Long consumptionId;
    private String unit;
    private String itemCode;
    private String itemName;

    /**
     * 更正前已过账数量
     */
    private BigDecimal oldQuantity;
    /**
     * 更正后绝对数量；0 表示取消该行消耗
     */
    private BigDecimal newQuantity;
    /**
     * 更正数量需退回原批次时使用；补扣时作为指定批次
     */
    private Long batchItemId;
    /**
     * 本次更正流水的过账版本
     */
    private Integer postingVersion;
    private LocalDateTime bizTime;

}
