package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 工资明细项目拆解更新 Request VO")
@Data
public class PayrollItemAllocUpdateReqVO {

    @Schema(description = "拆解编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "拆解编号不能为空")
    private Long id;

    @Schema(description = "月薪金额，仅 MONTHLY_SALARY 来源可改，单位：元", example = "12000.00")
    private BigDecimal workAmount;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
