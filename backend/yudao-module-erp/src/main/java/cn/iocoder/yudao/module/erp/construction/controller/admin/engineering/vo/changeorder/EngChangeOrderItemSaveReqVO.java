package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.changeorder;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 变更签证明细新增/修改 Request VO")
@Data
public class EngChangeOrderItemSaveReqVO {

    @Schema(description = "增减方向：1 增项 / -1 核减", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "增减方向不能为空")
    private Integer direction;

    @Schema(description = "计价来源：NEGOTIATED 协商定价（默认）/ BOQ 合同清单价 / QUOTA 定额价",
            example = "NEGOTIATED")
    private String pricingSource;

    @Schema(description = "BOQ 清单项编号（BOQ 时必填；NEGOTIATED 时必须为空）", example = "4096")
    private Long boqItemId;

    @Schema(description = "定额编号（QUOTA 可选；NEGOTIATED 时必须为空）", example = "8192")
    private Long quotaId;

    @Schema(description = "统一计价清单编号（新版统一选品优先传此字段）", example = "16384")
    private Long pricingItemId;

    @Schema(description = "工程量（绝对值，> 0；协商定价默认 1）", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "1.000000")
    @NotNull(message = "工程量不能为空")
    private BigDecimal quantity;

    @Schema(description = "单价（>= 0）；NEGOTIATED 时必填，其余为空时取来源单价", example = "3000.000000")
    private BigDecimal unitPrice;

    @Schema(description = "清单编码 / 定额编码；为空时取来源快照（NEGOTIATED 可为空）", example = "DE001")
    private String itemCode;

    @Schema(description = "工作内容；为空时取来源快照（NEGOTIATED 时必填）", example = "管道穿墙洞口封堵")
    private String itemName;

    @Schema(description = "规格/说明；为空时取来源快照", example = "DN100")
    private String spec;

    @Schema(description = "材质；为空时取来源快照", example = "碳钢")
    private String material;

    @Schema(description = "单位；NEGOTIATED 默认「项」，其余为空时取来源快照", example = "项")
    private String unit;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
