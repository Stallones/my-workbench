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

@Schema(description = "管理后台 - 月度计量明细新增/修改 Request VO")
@Data
public class MeasurementItemSaveReqVO {

    @Schema(description = "业务分类：NEW_INSTALL 装新 / DEMOLITION 拆除；缺省 NEW_INSTALL", example = "NEW_INSTALL")
    private String workCategory;

    @Schema(description = "计价来源：BOQ 清单价 / QUOTA 定额价；手工行缺省 BOQ", example = "QUOTA")
    private String pricingSource;

    @Schema(description = "BOQ 清单项编号（清单价时必填）", example = "1024")
    private Long boqItemId;

    @Schema(description = "定额编号（定额价时必填）", example = "2048")
    private Long quotaId;

    @Schema(description = "统一计价清单编号（新版统一选品优先传此字段）", example = "4096")
    private Long pricingItemId;

    @Schema(description = "申报数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.000000")
    @NotNull(message = "申报数量不能为空")
    private BigDecimal declaredQuantity;

    @Schema(description = "申报单价：仅 QUOTA 行可调整；为空时取定额单价，BOQ 行强制取合同单价",
            example = "220.000000")
    private BigDecimal unitPrice;

    @Schema(description = "材料消耗行")
    @Valid
    private List<Consumption> consumptions;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Data
    public static class Consumption {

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
