package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - ERP 采购订单明细新增/修改 Request VO")
@Data
public class ErpPurchaseOrderItemSaveReqVO {

    @Schema(description = "明细编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "采购订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "采购订单编号不能为空")
    private Long orderId;

    @Schema(description = "采购清单编号；为空表示手填新辅材", example = "1024")
    private Long catalogId;

    @Schema(description = "BOQ 材料项编号；为空时按名称/规格/单位自动匹配或创建", example = "3113")
    private Long boqItemId;

    @Schema(description = "材料分类", example = "OTHER")
    private String category;

    @Schema(description = "材料名称（手填时必填）", example = "焊条")
    private String itemName;

    @Schema(description = "规格型号", example = "J422 φ3.2")
    private String spec;

    @Schema(description = "单位（手填时必填）", example = "kg")
    private String unit;

    @Schema(description = "数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "数量不能为空")
    private BigDecimal count;

    @Schema(description = "未税单价", example = "5.20")
    private BigDecimal purchasePrice;

    @Schema(description = "税率，百分比", example = "13")
    private BigDecimal taxPercent;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
