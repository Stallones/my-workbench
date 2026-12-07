package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 发票抬头归属修改 Request VO")
@Data
public class FinInvoiceReceiverTypeReqVO {

    @Schema(description = "发票台账编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "发票台账编号不能为空")
    private Long id;

    @Schema(description = "受票方：OWNER/QUAL_COMPANY/SELF", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "QUAL_COMPANY")
    @NotEmpty(message = "受票方不能为空")
    private String receiverType;

}
