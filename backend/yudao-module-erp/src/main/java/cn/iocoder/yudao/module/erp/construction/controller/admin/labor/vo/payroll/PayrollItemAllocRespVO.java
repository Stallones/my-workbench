package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 工资明细项目拆解 Response VO")
@Data
public class PayrollItemAllocRespVO {

    @Schema(description = "拆解编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "工资单编号", example = "2048")
    private Long payrollId;

    @Schema(description = "工资明细编号", example = "4096")
    private Long payrollItemId;

    @Schema(description = "工人编号", example = "1024")
    private Long workerId;

    @Schema(description = "项目编号", example = "10")
    private Long projectId;

    @Schema(description = "项目名称", example = "公司（公共费用）")
    private String projectName;

    @Schema(description = "项目类型：PROJECT / OVERHEAD", example = "OVERHEAD")
    private String projectType;

    @Schema(description = "来源类型：WORK_LOG / MONTHLY_SALARY", example = "MONTHLY_SALARY")
    private String sourceKind;

    @Schema(description = "正常工时", example = "0.00")
    private BigDecimal normalHours;

    @Schema(description = "加班工时", example = "0.00")
    private BigDecimal overtimeHours;

    @Schema(description = "金额，单位：元", example = "12000.000000")
    private BigDecimal workAmount;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
