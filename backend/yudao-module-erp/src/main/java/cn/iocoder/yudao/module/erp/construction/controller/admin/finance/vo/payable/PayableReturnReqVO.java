package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 应付台账退回源单 Request VO")
@Data
public class PayableReturnReqVO {

    @Schema(description = "应付来源类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "REIMBURSE")
    @NotBlank(message = "应付来源类型不能为空")
    private String sourceType;

    @Schema(description = "源单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "源单编号不能为空")
    private Long sourceId;

    @Schema(description = "退回原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "凭证不清晰，请补充后重新提交")
    @NotBlank(message = "退回原因不能为空")
    @Size(max = 500, message = "退回原因长度不能超过 500 个字符")
    private String returnReason;

}
