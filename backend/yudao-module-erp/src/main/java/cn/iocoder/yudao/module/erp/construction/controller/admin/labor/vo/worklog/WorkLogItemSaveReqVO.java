package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 记工明细新增/修改 Request VO")
@Data
public class WorkLogItemSaveReqVO {

    @Schema(description = "工人编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "工人编号不能为空")
    private Long workerId;

    @Schema(description = "工种编号，为空时取工人档案默认工种", example = "2048")
    private Long workTypeId;

    @Schema(description = "出勤类型：FULL/HALF/LEAVE，默认 FULL", example = "FULL")
    private String attendanceType;

    @Schema(description = "正常工时，默认 FULL=9.00、HALF=4.50、LEAVE=0.00", example = "9.00")
    private BigDecimal normalHours;

    @Schema(description = "加班工时，默认 0", example = "0.00")
    private BigDecimal overtimeHours;

    @Schema(description = "日工价，单位：元/天；为空时取工人默认，再回退工种默认", example = "380.000000")
    @DecimalMin(value = "0", message = "日工价不能为负")
    private BigDecimal dailyWage;

    @Schema(description = "加班倍率，默认 1.0", example = "1.500000")
    private BigDecimal overtimeMultiplier;

    @Schema(description = "备注", example = "备注")
    private String remark;

}
