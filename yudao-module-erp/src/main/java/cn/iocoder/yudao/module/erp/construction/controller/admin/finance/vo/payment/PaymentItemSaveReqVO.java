package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 付款明细新增/修改 Request VO")
@Data
public class PaymentItemSaveReqVO {

    @Schema(description = "业务类型：PAYROLL/REIMBURSE/TAX/OTHER/PURCHASE_IN/PURCHASE_RETURN；采购退货金额为负", requiredMode = Schema.RequiredMode.REQUIRED, example = "PURCHASE_IN")
    @NotEmpty(message = "业务类型不能为空")
    private String bizType;

    @Schema(description = "业务单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "业务单据编号不能为空")
    private Long bizId;

    @Schema(description = "本次付款金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "400.00")
    @NotNull(message = "付款金额不能为空")
    private BigDecimal amount;

    @Schema(description = "银行流水号", example = "TXN20261118001")
    private String bankTxnNo;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
