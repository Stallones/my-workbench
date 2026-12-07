package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 甲方收款新增/修改 Request VO")
@Data
public class OwnerReceiptSaveReqVO {

    @Schema(description = "收款编号", example = "1024")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "合同编号，预收/无合同可为空", example = "2048")
    private Long contractId;

    @Schema(description = "客户编号，为空时从业主合同快照", example = "1024")
    private Long customerId;

    @Schema(description = "收款类型：ADVANCE/PROGRESS/SETTLEMENT/RETENTION/OTHER",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "PROGRESS")
    @NotEmpty(message = "收款类型不能为空")
    private String receiptType;

    @Schema(description = "结算方式：CASH/OWNER_DIRECT_PAY/ACCEPTANCE_BILL/MATERIAL_OFFSET/OTHER",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "CASH")
    @NotEmpty(message = "结算方式不能为空")
    private String settlementType;

    @Schema(description = "结算账户编号，仅 CASH 必填", example = "512")
    private Long accountId;

    @Schema(description = "收款日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "收款日期不能为空")
    private LocalDate receiptDate;

    @Schema(description = "收款毛额/冲抵应收总额；为空时按 净额+资质扣税+管理费 自动计算", example = "100000.000000")
    private BigDecimal amount;

    @Schema(description = "银行实收净额；历史调用未传时默认等于收款金额", example = "95000.000000")
    private BigDecimal netCashAmount;

    @Schema(description = "资质公司扣税/税差，过账写入项目成本 TAX", example = "30000.000000")
    private BigDecimal qualTaxDeductAmount;

    @Schema(description = "资质公司扣管理费/挂靠费，过账写入项目成本 EXPENSE", example = "20000.000000")
    private BigDecimal qualMgmtFeeAmount;

    @Schema(description = "银行流水号", example = "TXN20261118001")
    private String bankTxnNo;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "核销明细，草稿落库但不更新应收；可为空表示预收")
    @Valid
    private List<ReceiptAllocationSaveReqVO> allocations;

}
