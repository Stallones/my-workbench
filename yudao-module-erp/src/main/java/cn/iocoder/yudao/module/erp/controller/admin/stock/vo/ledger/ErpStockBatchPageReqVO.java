package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 库存批次分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ErpStockBatchPageReqVO extends PageParam {

    @Schema(description = "批次号", example = "20251119-A01")
    private String batchNo;

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "现场仓编号", example = "1024")
    private Long warehouseId;

    @Schema(description = "货主：A 甲供 / B 乙自购", example = "B")
    private String ownerType;

    @Schema(description = "BOQ 材料项编号（兼容旧参）", example = "3113")
    private Long boqItemId;

    @Schema(description = "库存物料来源：PRICING / CATALOG / BOQ_LEGACY", example = "PRICING")
    private String itemSource;

    @Schema(description = "来源主键（计价清单/物料清单编号）", example = "3113")
    private Long itemId;

    @Schema(description = "来源类型", example = "PURCHASE_IN")
    private String sourceType;

    @Schema(description = "状态：20 有效 / 40 作废", example = "20")
    private Integer status;

    @Schema(description = "到场日")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] arrivalDate;

    @Schema(description = "仅看有余量明细，默认 false", example = "true")
    private Boolean onlyPositive;

    @Schema(description = "按 FIFO（到场日升序、批次编号升序）排序，默认 false（按批次编号降序）", example = "true")
    private Boolean fifoOrder;

}
