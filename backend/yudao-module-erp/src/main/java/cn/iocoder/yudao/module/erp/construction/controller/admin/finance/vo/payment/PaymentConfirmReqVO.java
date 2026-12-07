package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 付款出纳确认过账 Request VO")
@Data
public class PaymentConfirmReqVO {

    @Schema(description = "付款单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "付款单编号不能为空")
    private Long id;

    @Schema(description = "付款账户编号", example = "512")
    private Long accountId;

    @Schema(description = "付款日期", example = "2026-11-24")
    private LocalDate paymentDate;

    @Schema(description = "付款方式：BANK/CASH/WECHAT/ALIPAY/OTHER", example = "BANK")
    private String paymentMethod;

    @Schema(description = "备注", example = "出纳核对无误")
    private String remark;

}
