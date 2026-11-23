package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 库存流水分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ErpStockLedgerRecordPageReqVO extends PageParam {

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "BOQ 材料项编号（兼容旧参）", example = "3113")
    private Long boqItemId;

    @Schema(description = "库存物料来源：PRICING / CATALOG / BOQ_LEGACY", example = "PRICING")
    private String itemSource;

    @Schema(description = "来源主键（计价清单/物料清单编号）", example = "3113")
    private Long itemId;

    @Schema(description = "货主：A 甲供 / B 乙自购", example = "B")
    private String ownerType;

    @Schema(description = "现场仓编号", example = "1024")
    private Long warehouseId;

    @Schema(description = "批次号", example = "20251119-B01")
    private String batchNo;

    @Schema(description = "来源类型", example = "PURCHASE_IN")
    private String sourceType;

    @Schema(description = "业务类型", example = "70")
    private Integer bizType;

    @Schema(description = "业务时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] bizTime;

}
