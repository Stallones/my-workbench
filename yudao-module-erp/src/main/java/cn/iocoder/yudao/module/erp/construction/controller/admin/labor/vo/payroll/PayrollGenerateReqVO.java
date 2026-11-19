package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.payroll;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - 生成工资单 Request VO")
@Data
public class PayrollGenerateReqVO {

    @Schema(description = "工资月份，格式 yyyy-MM", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11")
    @NotEmpty(message = "工资月份不能为空")
    private String periodYm;

    @Schema(description = "范围类型：ALL/PROJECT/TEAM", requiredMode = Schema.RequiredMode.REQUIRED, example = "ALL")
    @NotEmpty(message = "范围类型不能为空")
    private String scopeType;

    @Schema(description = "范围编号：scopeType=PROJECT 时为项目编号，=TEAM 时为班组编号", example = "1024")
    private Long scopeId;

    @Schema(description = "是否扣税", example = "false")
    private Boolean taxEnabled;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
