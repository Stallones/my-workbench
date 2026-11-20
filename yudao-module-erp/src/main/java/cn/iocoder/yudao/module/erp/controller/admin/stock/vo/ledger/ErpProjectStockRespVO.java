package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目库存 Response VO")
@Data
public class ErpProjectStockRespVO {

    @Schema(description = "库存编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "BOQ 材料项编号", example = "4096")
    private Long boqItemId;

    @Schema(description = "材料编码")
    private String itemCode;

    @Schema(description = "材料名称")
    private String itemName;

    @Schema(description = "单位")
    private String unit;

    @Schema(description = "现场仓编号", example = "2048")
    private Long warehouseId;

    @Schema(description = "货主类型：A 甲供 / B 乙自购", example = "B")
    private String ownerType;

    @Schema(description = "库存数量", example = "100.000000")
    private BigDecimal count;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
