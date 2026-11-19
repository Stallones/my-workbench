package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 记工明细改价 Request VO")
@Data
public class WorkLogItemUpdateReqVO {

    @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "明细编号不能为空")
    private Long id;

    @Schema(description = "日工价，单位：元/天；为空时沿用记录工价", example = "380.000000")
    @DecimalMin(value = "0", message = "日工价不能为负")
    private BigDecimal dailyWage;

    @Schema(description = "出勤类型：FULL/HALF/LEAVE，为空时保持不变", example = "FULL")
    private String attendanceType;

    @Schema(description = "正常工时，为空时保持不变", example = "9.00")
    private BigDecimal normalHours;

    @Schema(description = "加班工时，为空时保持不变", example = "1.00")
    private BigDecimal overtimeHours;

    @Schema(description = "加班倍率，为空时保持不变", example = "1.000000")
    private BigDecimal overtimeMultiplier;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
