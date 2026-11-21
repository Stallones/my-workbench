package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 项目开票与税费汇总 Response VO")
@Data
public class FinInvoiceProjectSummaryRespVO {

    @Schema(description = "项目编号", example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "统计月份 YYYY-MM；为空表示累计", example = "2026-11")
    private String periodYm;

    // ==================== 对外开票（资质 → 甲方） ====================

    @Schema(description = "项目累计审定产值", example = "1000000.000000")
    private BigDecimal approvedOutputAmount;

    @Schema(description = "资质开给甲方含税开票合计", example = "800000.000000")
    private BigDecimal qualToOwnerAmount;

    @Schema(description = "未给甲方开票额 = 审定产值 - 资质开给甲方", example = "200000.000000")
    private BigDecimal unbilledOwnerAmount;

    @Schema(description = "资质开给甲方销项税额合计", example = "66055.050000")
    private BigDecimal qualToOwnerTaxAmount;

    // ==================== 对内补票与缺票提醒 ====================

    @Schema(description = "个体开给资质发票合计", example = "200000.000000")
    private BigDecimal selfToQualAmount;

    @Schema(description = "供应商开给资质公司发票合计", example = "300000.000000")
    private BigDecimal supplierToQualAmount;

    @Schema(description = "供应商开给我方个体发票合计（参考，不抵资质缺票）", example = "50000.000000")
    private BigDecimal supplierToSelfAmount;

    @Schema(description = "供应商专票进项税参考", example = "34513.270000")
    private BigDecimal supplierSpecialTaxAmount;

    @Schema(description = "尚缺资质公司票额 = 资质开给甲方 - 个体开给资质 - 供应商开给资质", example = "300000.000000")
    private BigDecimal qualInvoiceGapAmount;

    // ==================== 项目税费与资质扣费 ====================

    @Schema(description = "个体开票实缴税合计（计入成本部分）", example = "1000.000000")
    private BigDecimal selfTaxPaidAmount;

    @Schema(description = "收款单资质扣税合计", example = "30000.000000")
    private BigDecimal qualTaxDeductAmount;

    @Schema(description = "收款单资质管理费合计", example = "20000.000000")
    private BigDecimal qualMgmtFeeAmount;

    @Schema(description = "其他税金成本合计（付款单等 TAX，已排除资质扣税与个体实缴税）", example = "0")
    private BigDecimal otherTaxCostAmount;

    @Schema(description = "项目税金成本合计，与毛利表 TAX 列对齐", example = "51000.000000")
    private BigDecimal totalTaxCostAmount;

}
