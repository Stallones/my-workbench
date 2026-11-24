package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - ERP 采购清单 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ErpPurchaseCatalogRespVO {

    @Schema(description = "编号", example = "1024")
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "编码", example = "CGQD20261121000001")
    @ExcelProperty("编码")
    private String code;

    @Schema(description = "分类", example = "PIPE_FITTING")
    private String category;

    @Schema(description = "名称", example = "焊条")
    @ExcelProperty("名称")
    private String name;

    @Schema(description = "规格型号", example = "J422 φ3.2")
    private String spec;

    @Schema(description = "单位", example = "kg")
    private String unit;

    @Schema(description = "供应商编号", example = "1")
    private Long supplierId;

    @Schema(description = "供应商名称", example = "镇江水暖五金")
    private String supplierName;

    @Schema(description = "参考未税单价", example = "5.20")
    private BigDecimal refUnitPrice;

    @Schema(description = "参考含税单价", example = "5.88")
    private BigDecimal refUnitPriceTaxIncl;

    @Schema(description = "默认发票类型", example = "SPECIAL")
    private String defaultInvoiceType;

    @Schema(description = "默认税率，百分比", example = "13")
    private BigDecimal defaultTaxPercent;

    @Schema(description = "累计采购数量", example = "100")
    private BigDecimal cumulativeCount;

    @Schema(description = "累计采购含税金额", example = "588")
    private BigDecimal cumulativeAmount;

    @Schema(description = "最近采购日期", example = "2026-11-21")
    private LocalDate lastPurchaseDate;

    @Schema(description = "来源类型", example = "MANUAL")
    private String sourceType;

    @Schema(description = "状态：0 启用 / 1 停用", example = "0")
    private Integer status;

    @Schema(description = "备注", example = "常用辅材")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
