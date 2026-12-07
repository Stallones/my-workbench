package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 月度计量材料消耗 Response VO")
@Data
public class MeasurementConsumptionRespVO {

    @Schema(description = "消耗行编号", example = "4096")
    private Long id;

    @Schema(description = "计量行编号", example = "2048")
    private Long sourceItemId;

    @Schema(description = "库存物料来源：PRICING / CATALOG / BOQ_LEGACY", example = "PRICING")
    private String itemSource;

    @Schema(description = "来源主键（计价清单/物料清单编号）", example = "3113")
    private Long itemId;

    @Schema(description = "BOQ 材料项编号（兼容旧参）", example = "3113")
    private Long boqItemId;

    @Schema(description = "材料编码快照")
    private String itemCode;

    @Schema(description = "材料名称快照")
    private String itemName;

    @Schema(description = "货主：A 甲供 / B 乙自购", example = "B")
    private String ownerType;

    @Schema(description = "现场仓编号", example = "1024")
    private Long warehouseId;

    @Schema(description = "消耗数量", example = "12.500000")
    private BigDecimal quantity;

    @Schema(description = "单位快照", example = "m3")
    private String unit;

    @Schema(description = "状态：0 草稿 / 20 已过账 / 40 已反冲", example = "20")
    private Integer status;

    @Schema(description = "过账版本", example = "1")
    private Integer postingVersion;

    @Schema(description = "备注")
    private String remark;

}
