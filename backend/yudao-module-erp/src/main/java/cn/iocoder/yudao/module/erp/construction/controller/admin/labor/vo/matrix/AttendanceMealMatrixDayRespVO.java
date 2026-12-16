package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵日期列 Response VO")
@Data
public class AttendanceMealMatrixDayRespVO {

    @Schema(description = "日期")
    private LocalDate date;

    @Schema(description = "日期在月内的序号")
    private Integer dayOfMonth;

    @Schema(description = "星期，1 至 7 表示周一至周日")
    private Integer weekday;

}
