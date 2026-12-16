package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵日期列合计 Response VO")
@Data
public class AttendanceMealMatrixColumnRespVO {

    @Schema(description = "日期")
    private LocalDate date;

    @Schema(description = "已确认合计")
    private AttendanceMealMatrixTotalsRespVO confirmed;

    @Schema(description = "未确认合计")
    private AttendanceMealMatrixTotalsRespVO unconfirmed;

}
