package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 库存批次 Response VO")
@Data
public class ErpStockBatchRespVO {

    private Long id;
    private String batchNo;
    private Long projectId;
    private Long warehouseId;
    private String ownerType;
    private String sourceType;
    private Long sourceId;
    private String sourceNo;
    private LocalDate arrivalDate;
    private String truckNo;
    private Integer status;
    private BigDecimal totalAmountTaxIncl;
    private String costBasis;
    private String remark;
    private LocalDateTime createTime;
    private List<Item> items;

    @Data
    public static class Item {
        private Long id;
        private Long batchId;
        private Long boqItemId;
        private String itemSource;
        private Long itemId;
        private String itemCode;
        private String itemName;
        private String spec;
        private String unit;
        private Long sourceItemId;
        private BigDecimal inCount;
        private BigDecimal remainCount;
        private BigDecimal unitPrice;
        private BigDecimal unitCostTaxIncl;
        private BigDecimal amountTaxIncl;
    }

}
