package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 库存流水 Response VO")
@Data
public class ErpStockLedgerRecordRespVO {

    private Long id;
    private Long boqItemId;
    private String itemSource;
    private Long itemId;
    private String itemCode;
    private String itemName;
    private Long projectId;
    private String ownerType;
    private Long warehouseId;
    private Long batchId;
    private Long batchItemId;
    private String batchNo;
    private String sourceType;
    private Integer bizType;
    private Long bizId;
    private Long bizItemId;
    private String bizNo;
    private LocalDateTime bizTime;
    private Integer postingVersion;
    private BigDecimal count;
    private BigDecimal totalCount;
    private String unit;
    private BigDecimal unitCostTaxIncl;
    private BigDecimal amountTaxIncl;
    private String truckNo;
    private String remark;
    private LocalDateTime createTime;

}
