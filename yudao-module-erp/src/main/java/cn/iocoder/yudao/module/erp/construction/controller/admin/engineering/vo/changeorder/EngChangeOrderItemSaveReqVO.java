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

    @Schema(description = "计价来源：BOQ 合同清单价 / QUOTA 定额价",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "BOQ")
    @NotNull(message = "计价来源不能为空")
    private String pricingSource;

    @Schema(description = "BOQ 清单项编号（BOQ 时必填）", example = "4096")
    private Long boqItemId;

    @Schema(description = "定额编号（QUOTA 时必填）", example = "8192")
    private Long quotaId;

    @Schema(description = "工程量（绝对值，> 0）", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "10.000000")
    @NotNull(message = "工程量不能为空")
    private BigDecimal quantity;

    @Schema(description = "单价（>= 0）；为空时取所选 BOQ/定额来源单价，填写时按此价快照", example = "120.000000")
    private BigDecimal unitPrice;

    @Schema(description = "清单编码 / 定额编码；为空时取来源快照（QUOTA 未关联定额时必填）", example = "DE001")
    private String itemCode;

    @Schema(description = "工件/工作名称；为空时取来源快照（QUOTA 未关联定额时必填）", example = "旧件拆除")
    private String itemName;

    @Schema(description = "规格型号；为空时取来源快照", example = "DN100")
    private String spec;

    @Schema(description = "材质；为空时取来源快照", example = "碳钢")
    private String material;

    @Schema(description = "单位；为空时取来源快照", example = "米")
    private String unit;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
