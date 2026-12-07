package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 发票台账 Response VO")
@Data
public class FinInvoiceRespVO {

    @Schema(description = "发票台账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "内部编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "FP20261122000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "发票方向", example = "QUAL_TO_OWNER")
    private String direction;

    @Schema(description = "受票方类型", example = "OWNER")
    private String receiverType;

    @Schema(description = "开票方名称", example = "某某建设集团")
    private String issuerName;

    @Schema(description = "受票方抬头名称", example = "某某建设集团")
    private String receiverName;

    @Schema(description = "发票类型：NORMAL/SPECIAL", example = "SPECIAL")
    private String invoiceType;

    @Schema(description = "发票号码", example = "25112000000012345678")
    private String invoiceNo;

    @Schema(description = "开票日期", example = "2026-11-22")
    private LocalDate invoiceDate;

    @Schema(description = "归属月份", example = "2026-11")
    private String periodYm;

    @Schema(description = "含税金额", example = "109000.000000")
    private BigDecimal amountTaxIncl;

    @Schema(description = "税率", example = "9.0000")
    private BigDecimal taxPercent;

    @Schema(description = "不含税金额", example = "100000.000000")
    private BigDecimal amountTaxExcl;

    @Schema(description = "票面税额", example = "9000.000000")
    private BigDecimal taxAmount;

    @Schema(description = "个体实缴税额", example = "0")
    private BigDecimal selfTaxPaid;

    @Schema(description = "是否计入成本 TAX", example = "false")
    private Boolean includeInCost;

    @Schema(description = "来源业务类型", example = "PURCHASE_IN")
    private String sourceBizType;

    @Schema(description = "来源业务编号", example = "2048")
    private Long sourceBizId;

    @Schema(description = "来源业务单号", example = "CGRK20261122000001")
    private String sourceBizNo;

    @Schema(description = "发票附件地址", example = "https://example.com/invoice.pdf")
    private String fileUrl;

    @Schema(description = "状态：20 已生效，40 已作废", example = "20")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "是否采购入库同步生成：金额/票号只读，仅抬头可改", example = "true")
    private Boolean purchaseInSynced;

}
