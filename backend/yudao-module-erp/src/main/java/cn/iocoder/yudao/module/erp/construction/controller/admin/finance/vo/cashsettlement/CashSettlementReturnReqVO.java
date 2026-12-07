package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cashsettlement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 收付款出纳退回 Request VO")
@Data
public class CashSettlementReturnReqVO {

    @Schema(description = "单据编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "单据编号不能为空")
    private Long id;

    @Schema(description = "退回原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "账户信息不符，请核对后重发")
    @NotBlank(message = "退回原因不能为空")
    @Size(max = 500, message = "退回原因不能超过 500 个字符")
    private String returnReason;

}
