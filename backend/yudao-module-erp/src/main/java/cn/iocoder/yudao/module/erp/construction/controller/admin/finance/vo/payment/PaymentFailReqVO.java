package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 付款明细标记失败 Request VO")
@Data
public class PaymentFailReqVO {

    @Schema(description = "付款明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "付款明细编号不能为空")
    private Long itemId;

    @Schema(description = "失败原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "账户余额不足")
    @NotEmpty(message = "失败原因不能为空")
    private String failReason;

}
