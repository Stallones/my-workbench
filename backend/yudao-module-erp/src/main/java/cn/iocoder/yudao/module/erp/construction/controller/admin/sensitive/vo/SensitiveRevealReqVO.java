package cn.iocoder.yudao.module.erp.construction.controller.admin.sensitive.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - ERP 敏感字段按需查看 Request VO")
@Data
public class SensitiveRevealReqVO {

    @Schema(description = "业务类型：WORKER / PAYROLL_ITEM / ACCOUNT / ACCOUNT_TRANSFER / SUPPLIER", requiredMode = Schema.RequiredMode.REQUIRED, example = "ACCOUNT")
    @NotBlank(message = "业务类型不能为空")
    private String bizType;

    @Schema(description = "业务记录编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "业务记录编号不能为空")
    private Long bizId;

    @Schema(description = "字段名", requiredMode = Schema.RequiredMode.REQUIRED, example = "bankAccountNo")
    @NotBlank(message = "字段名不能为空")
    private String field;

}
