package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - ERP 采购清单新增/修改 Request VO")
@Data
public class ErpPurchaseCatalogSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "分类，对应字典 erp_material_category，默认 OTHER", example = "PIPE_FITTING")
    @Size(max = 32, message = "分类长度不能超过 32 个字符")
    private String category;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "焊条")
    @NotEmpty(message = "名称不能为空")
    private String name;

    @Schema(description = "规格型号", example = "J422 φ3.2")
    private String spec;

    @Schema(description = "单位", requiredMode = Schema.RequiredMode.REQUIRED, example = "kg")
    @NotEmpty(message = "单位不能为空")
    private String unit;

    @Schema(description = "供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "供应商不能为空")
    private Long supplierId;

    @Schema(description = "参考未税单价", example = "5.20")
    private BigDecimal refUnitPrice;

    @Schema(description = "默认发票类型：NONE/NORMAL/SPECIAL", example = "SPECIAL")
    private String defaultInvoiceType;

    @Schema(description = "默认税率，百分比", example = "13")
    private BigDecimal defaultTaxPercent;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "常用辅材")
    private String remark;

}
