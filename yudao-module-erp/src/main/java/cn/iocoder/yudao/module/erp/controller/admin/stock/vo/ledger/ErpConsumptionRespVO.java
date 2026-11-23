package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 工程量消耗台账 Response VO")
@Data
public class ErpConsumptionRespVO {

    private Long id;
    private String sourceType;
    private Long sourceId;
    private Long sourceItemId;
    private Long projectId;
    private Long boqItemId;
    private String itemSource;
    private Long itemId;
    private String itemCode;
    private String itemName;
    private String ownerType;
    private Long warehouseId;
    private BigDecimal quantity;
    private String unit;
    private Integer status;
    private Integer postingVersion;
    private String remark;
    private LocalDateTime createTime;

}
