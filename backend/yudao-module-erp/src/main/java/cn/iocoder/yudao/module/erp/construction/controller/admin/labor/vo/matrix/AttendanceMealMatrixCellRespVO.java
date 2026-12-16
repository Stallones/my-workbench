package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵单元格 Response VO")
@Data
public class AttendanceMealMatrixCellRespVO {

    @Schema(description = "工人编号")
    private Long workerId;

    @Schema(description = "日期")
    private LocalDate date;

    @Schema(description = "考勤")
    private AttendanceMealMatrixAttendanceRespVO attendance;

    @Schema(description = "中餐")
    private AttendanceMealMatrixMealRespVO lunch;

    @Schema(description = "晚餐")
    private AttendanceMealMatrixMealRespVO dinner;

}
