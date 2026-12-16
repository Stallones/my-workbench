package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵合计 Response VO")
@Data
public class AttendanceMealMatrixTotalsRespVO {

    @Schema(description = "考勤登记次数")
    private Long attendanceCount;

    @Schema(description = "出勤人日")
    private BigDecimal attendanceDays;

    @Schema(description = "全天次数")
    private Long fullDays;

    @Schema(description = "半天次数")
    private Long halfDays;

    @Schema(description = "请假次数")
    private Long leaveDays;

    @Schema(description = "正常工时")
    private BigDecimal normalHours;

    @Schema(description = "加班工时")
    private BigDecimal overtimeHours;

    @Schema(description = "考勤登记金额")
    private BigDecimal attendanceAmount;

    @Schema(description = "中餐份数")
    private Long lunchPortions;

    @Schema(description = "晚餐份数")
    private Long dinnerPortions;

    @Schema(description = "餐费登记金额")
    private BigDecimal mealAmount;

}
