package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 发票台账新增/修改 Request VO")
@Data
public class FinInvoiceSaveReqVO {

    @Schema(description = "发票台账编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号，可空", example = "2048")
    private Long contractId;

    @Schema(description = "发票方向：QUAL_TO_OWNER/SELF_TO_QUAL/SUPPLIER_IN",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "QUAL_TO_OWNER")
    @NotEmpty(message = "发票方向不能为空")
    private String direction;

    @Schema(description = "受票方：OWNER/QUAL_COMPANY/SELF；为空按方向取默认", example = "OWNER")
    private String receiverType;

    @Schema(description = "开票方名称", example = "某某建设集团")
    private String issuerName;

    @Schema(description = "受票方抬头名称", example = "某某建设集团")
    private String receiverName;

    @Schema(description = "发票类型：NORMAL/SPECIAL", requiredMode = Schema.RequiredMode.REQUIRED, example = "SPECIAL")
    @NotEmpty(message = "发票类型不能为空")
    private String invoiceType;

    @Schema(description = "发票号码", example = "25112000000012345678")
    private String invoiceNo;

    @Schema(description = "开票日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-22")
    @NotNull(message = "开票日期不能为空")
    private LocalDate invoiceDate;

    @Schema(description = "归属月份 YYYY-MM；为空取开票日期所在月", example = "2026-11")
    private String periodYm;

    @Schema(description = "含税金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "109000.000000")
    @NotNull(message = "含税金额不能为空")
    private BigDecimal amountTaxIncl;

    @Schema(description = "税率（百分比 0~100）", example = "9.0000")
    private BigDecimal taxPercent;

    @Schema(description = "不含税金额；为空按含税金额与税率计算", example = "100000.000000")
    private BigDecimal amountTaxExcl;

    @Schema(description = "票面税额；为空按含税金额与税率计算", example = "9000.000000")
    private BigDecimal taxAmount;

    @Schema(description = "个体实缴税额（仅 SELF_TO_QUAL 可填）", example = "0")
    private BigDecimal selfTaxPaid;

    @Schema(description = "个体实缴税是否计入项目成本 TAX", example = "false")
    private Boolean includeInCost;

    @Schema(description = "发票附件地址", example = "https://example.com/invoice.pdf")
    private String fileUrl;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
