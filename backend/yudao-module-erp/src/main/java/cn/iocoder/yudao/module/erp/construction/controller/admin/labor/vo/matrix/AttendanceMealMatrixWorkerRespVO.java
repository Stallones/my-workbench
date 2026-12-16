package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵工人行 Response VO")
@Data
public class AttendanceMealMatrixWorkerRespVO {

    @Schema(description = "工人编号")
    private Long workerId;

    @Schema(description = "工人姓名")
    private String workerName;

    @Schema(description = "入场日期")
    private LocalDate entryDate;

    @Schema(description = "退场日期")
    private LocalDate leaveDate;

    @Schema(description = "裁剪后的有效开始日期")
    private LocalDate activeStartDate;

    @Schema(description = "裁剪后的有效结束日期")
    private LocalDate activeEndDate;

    @Schema(description = "已确认合计")
    private AttendanceMealMatrixTotalsRespVO confirmed;

    @Schema(description = "未确认合计")
    private AttendanceMealMatrixTotalsRespVO unconfirmed;

}
