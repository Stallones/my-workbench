package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 甲方收款 Response VO")
@Data
public class OwnerReceiptRespVO {

    @Schema(description = "收款编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "收款单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "SK20261118000001")
    private String no;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long projectId;

    @Schema(description = "项目名称", example = "某某工程")
    private String projectName;

    @Schema(description = "合同编号", example = "2048")
    private Long contractId;

    @Schema(description = "合同名称", example = "某某工程业主合同")
    private String contractName;

    @Schema(description = "客户编号", example = "1024")
    private Long customerId;

    @Schema(description = "客户名称", example = "某某建设集团")
    private String customerName;

    @Schema(description = "收款类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "PROGRESS")
    private String receiptType;

    @Schema(description = "结算方式", requiredMode = Schema.RequiredMode.REQUIRED, example = "CASH")
    private String settlementType;

    @Schema(description = "结算账户编号", example = "512")
    private Long accountId;

    @Schema(description = "结算账户名称", example = "基本户")
    private String accountName;

    @Schema(description = "收款日期", example = "2026-11-18")
    private LocalDate receiptDate;

    @Schema(description = "收款金额（冲抵应收毛额）", example = "100000.000000")
    private BigDecimal amount;

    @Schema(description = "银行实收净额", example = "95000.000000")
    private BigDecimal netCashAmount;

    @Schema(description = "资质公司扣税/税差", example = "30000.000000")
    private BigDecimal qualTaxDeductAmount;

    @Schema(description = "资质公司扣管理费/挂靠费", example = "20000.000000")
    private BigDecimal qualMgmtFeeAmount;

    @Schema(description = "已分配金额", example = "80000.000000")
    private BigDecimal allocatedAmount;

    @Schema(description = "未分配金额", example = "20000.000000")
    private BigDecimal unallocatedAmount;

    @Schema(description = "银行流水号", example = "TXN20261118001")
    private String bankTxnNo;

    @Schema(description = "状态：0 草稿，10 已过账，40 已作废", example = "10")
    private Integer status;

    @Schema(description = "出纳退回原因", example = "账户信息不符，请核对后重发")
    private String returnReason;

    @Schema(description = "过账时间")
    private LocalDateTime postedTime;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "核销明细")
    private List<ReceiptAllocationRespVO> allocations;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
