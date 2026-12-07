package cn.iocoder.yudao.module.mcp.controller.admin.vision.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - AI 视觉识别采购单据 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiVisionPurchaseExtractRespVO {

    @Schema(description = "原图落盘访问 URL", requiredMode = Schema.RequiredMode.REQUIRED)
    private String fileUrl;

    @Schema(description = "使用的 AI 模型名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String modelName;

    @Schema(description = "识别出的供应商名称")
    private String supplierName;

    @Schema(description = "系统匹配到的供应商编号")
    private Long matchedSupplierId;

    @Schema(description = "系统匹配到的供应商名称")
    private String matchedSupplierName;

    @Schema(description = "采购日期（yyyy-MM-dd）", example = "2026-11-26")
    private String orderDate;

    @Schema(description = "车号", example = "沪A12345")
    private String truckNo;

    @Schema(description = "发票类型：NONE/NORMAL/SPECIAL", example = "NONE")
    private String invoiceType;

    @Schema(description = "单据识别总金额")
    private BigDecimal declaredTotal;

    @Schema(description = "服务端重算明细含税总金额")
    private BigDecimal computedTotal;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "识别出的采购明细列表")
    private List<Item> items;

    @Schema(description = "识别警告或人工核对提示")
    private List<String> warnings;

    @Schema(description = "采购识别明细行")
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {

        @Schema(description = "材料名称")
        private String itemName;

        @Schema(description = "规格型号")
        private String spec;

        @Schema(description = "单位")
        private String unit;

        @Schema(description = "数量")
        private BigDecimal count;

        @Schema(description = "未税单价")
        private BigDecimal purchasePrice;

        @Schema(description = "税率(%)")
        private BigDecimal taxPercent;

        @Schema(description = "含税小计（服务端重算值，缺失单价/数量时回退识别值）")
        private BigDecimal lineTotal;

        @Schema(description = "行备注")
        private String remark;

    }

}
