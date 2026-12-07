package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 收款出纳确认过账 Request VO")
@Data
public class OwnerReceiptConfirmReqVO {

    @Schema(description = "收款单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "收款单编号不能为空")
    private Long id;

    @Schema(description = "结算账户编号", example = "512")
    private Long accountId;

    @Schema(description = "收款日期", example = "2026-11-24")
    private LocalDate receiptDate;

    @Schema(description = "结算方式：CASH/OWNER_DIRECT_PAY/ACCEPTANCE_BILL/MATERIAL_OFFSET/OTHER",
            example = "CASH")
    private String settlementType;

    @Schema(description = "银行流水号", example = "TXN20261124001")
    private String bankTxnNo;

    @Schema(description = "资质公司扣税/税差", example = "3000.000000")
    private BigDecimal qualTaxDeductAmount;

    @Schema(description = "资质公司扣管理费/挂靠费", example = "2000.000000")
    private BigDecimal qualMgmtFeeAmount;

    @Schema(description = "备注", example = "出纳核对无误")
    private String remark;

}
