package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - ERP 采购清单精简 Response VO")
@Data
public class ErpPurchaseCatalogSimpleRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "名称", example = "焊条")
    private String name;

    @Schema(description = "规格型号", example = "J422 φ3.2")
    private String spec;

    @Schema(description = "单位", example = "kg")
    private String unit;

    @Schema(description = "分类", example = "LOW_PRESSURE")
    private String category;

    @Schema(description = "供应商编号", example = "1")
    private Long supplierId;

    @Schema(description = "参考未税单价", example = "5.20")
    private BigDecimal refUnitPrice;

    @Schema(description = "默认发票类型", example = "SPECIAL")
    private String defaultInvoiceType;

    @Schema(description = "默认税率，百分比", example = "13")
    private BigDecimal defaultTaxPercent;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

}
