package cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 报销单审批 Request VO")
@Data
public class ReimburseApproveReqVO {

    @Schema(description = "报销单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "报销单编号不能为空")
    private Long id;

    @Schema(description = "审批金额，单位：元", requiredMode = Schema.RequiredMode.REQUIRED, example = "200.00")
    @NotNull(message = "审批金额不能为空")
    private BigDecimal approvedAmount;

    @Schema(description = "冲借支金额，单位：元（为空时沿用单头）", example = "0.00")
    private BigDecimal loanOffsetAmount;

    @Schema(description = "审批意见", example = "同意")
    private String comment;

}
