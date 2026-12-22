package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receivable;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 应收台账退回源单 Request VO")
@Data
public class ReceivableReturnReqVO {

    @Schema(description = "应收编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "应收编号不能为空")
    private Long id;

    @Schema(description = "退回原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "产值核对有误，请调整后重新提交")
    @NotBlank(message = "退回原因不能为空")
    @Size(max = 500, message = "退回原因长度不能超过 500 个字符")
    private String returnReason;

}
