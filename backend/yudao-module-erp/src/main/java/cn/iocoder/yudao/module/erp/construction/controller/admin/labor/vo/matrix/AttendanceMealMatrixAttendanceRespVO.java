package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵考勤 Response VO")
@Data
public class AttendanceMealMatrixAttendanceRespVO {

    @Schema(description = "记工单状态")
    private Integer status;

    @Schema(description = "出勤类型")
    private String attendanceType;

    @Schema(description = "正常工时")
    private BigDecimal normalHours;

    @Schema(description = "加班工时")
    private BigDecimal overtimeHours;

    @Schema(description = "登记金额")
    private BigDecimal amount;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "记工单编号")
    private Long workLogId;

    @Schema(description = "记工明细编号")
    private Long itemId;

}
