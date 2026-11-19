package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.receipt;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 收款核销明细新增/修改 Request VO")
@Data
public class ReceiptAllocationSaveReqVO {

    @Schema(description = "应收编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "应收编号不能为空")
    private Long receivableId;

    @Schema(description = "分配金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000.000000")
    @NotNull(message = "分配金额不能为空")
    private BigDecimal amount;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
