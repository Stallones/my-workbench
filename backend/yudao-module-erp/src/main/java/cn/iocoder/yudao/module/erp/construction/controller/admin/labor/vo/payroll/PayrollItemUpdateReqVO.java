package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 工资明细更新 Request VO")
@Data
public class PayrollItemUpdateReqVO {

    @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "明细编号不能为空")
    private Long id;

    @Schema(description = "借支冲销金额", example = "100.00")
    private BigDecimal loanOffsetAmount;

    @Schema(description = "扣款金额", example = "0.00")
    private BigDecimal deductionAmount;

    @Schema(description = "税额", example = "290.00")
    private BigDecimal taxAmount;

    @Schema(description = "备注", example = "备注")
    private String remark;

    @Schema(description = "项目拆解更新项（仅 MONTHLY_SALARY 来源可改金额）")
    @Valid
    private List<PayrollItemAllocUpdateReqVO> allocs;

}
