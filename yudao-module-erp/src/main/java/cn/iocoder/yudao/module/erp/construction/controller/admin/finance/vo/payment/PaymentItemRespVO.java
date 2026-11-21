package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 付款明细 Response VO")
@Data
public class PaymentItemRespVO {

    @Schema(description = "付款明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "付款单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long paymentId;

    @Schema(description = "业务类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "PAYROLL")
    private String bizType;

    @Schema(description = "业务单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "4096")
    private Long bizId;

    @Schema(description = "应付金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "1000.000000")
    private BigDecimal payableAmount;

    @Schema(description = "本次付款前的已付金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.000000")
    private BigDecimal paidAmount;

    @Schema(description = "本次付款金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "400.000000")
    private BigDecimal amount;

    @Schema(description = "状态：0 待处理，10 成功，20 失败", example = "10")
    private Integer status;

    @Schema(description = "银行流水号", example = "TXN20261118001")
    private String bankTxnNo;

    @Schema(description = "失败原因", example = "账户余额不足")
    private String failReason;

    @Schema(description = "源单项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "源单号", example = "CGRK20261118000001")
    private String bizNo;

    @Schema(description = "项目分摊明细")
    private List<PaymentItemProjectRespVO> allocations;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
