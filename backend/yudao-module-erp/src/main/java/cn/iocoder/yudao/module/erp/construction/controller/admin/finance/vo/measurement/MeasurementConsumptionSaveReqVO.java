package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.measurement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 月度计量材料消耗修改 Request VO")
@Data
public class MeasurementConsumptionSaveReqVO {

    @Schema(description = "计量单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计量单编号不能为空")
    private Long measurementId;

    @Schema(description = "材料消耗行；整体替换草稿消耗行")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "计量行编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
        @NotNull(message = "计量行编号不能为空")
        private Long sourceItemId;

        @Schema(description = "库存物料来源：PRICING / CATALOG / BOQ_LEGACY", example = "PRICING")
        private String itemSource;

        @Schema(description = "来源主键（计价清单/物料清单编号）", example = "3113")
        private Long itemId;

        @Schema(description = "BOQ 材料项编号（兼容旧参）", example = "3113")
        private Long boqItemId;

        @Schema(description = "货主：A 甲供 / B 乙自购", requiredMode = Schema.RequiredMode.REQUIRED, example = "B")
        @NotBlank(message = "货主不能为空")
        @Pattern(regexp = "A|B", message = "货主必须为 A 或 B")
        private String ownerType;

        @Schema(description = "现场仓编号；为空时使用项目默认现场仓", example = "1024")
        private Long warehouseId;

        @Schema(description = "消耗数量（实际用量绝对数）", requiredMode = Schema.RequiredMode.REQUIRED, example = "12.500000")
        @NotNull(message = "消耗数量不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "消耗数量必须大于 0")
        private BigDecimal quantity;

        @Schema(description = "备注", example = "混凝土浇筑")
        private String remark;

    }

}
