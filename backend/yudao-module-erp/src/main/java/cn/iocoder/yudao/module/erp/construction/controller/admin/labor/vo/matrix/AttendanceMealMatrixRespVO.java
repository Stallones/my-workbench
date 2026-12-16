package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.matrix;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - erp 考勤就餐汇总矩阵 Response VO")
@Data
public class AttendanceMealMatrixRespVO {

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "项目开工日期")
    private LocalDate projectStartDate;

    @Schema(description = "项目竣工日期")
    private LocalDate projectEndDate;

    @Schema(description = "所选月份，格式 yyyy-MM")
    private String selectedMonth;

    @Schema(description = "项目可查询首月，格式 yyyy-MM")
    private String firstMonth;

    @Schema(description = "项目可查询末月，格式 yyyy-MM")
    private String lastMonth;

    @Schema(description = "有效日期范围开始")
    private LocalDate rangeStartDate;

    @Schema(description = "有效日期范围结束")
    private LocalDate rangeEndDate;

    @Schema(description = "是否存在考勤或就餐记录")
    private Boolean hasRecords;

    @Schema(description = "日期列")
    private List<AttendanceMealMatrixDayRespVO> days;

    @Schema(description = "工人行")
    private List<AttendanceMealMatrixWorkerRespVO> workers;

    @Schema(description = "有数据的单元格")
    private List<AttendanceMealMatrixCellRespVO> cells;

    @Schema(description = "按日期汇总")
    private List<AttendanceMealMatrixColumnRespVO> columns;

    @Schema(description = "全表汇总")
    private AttendanceMealMatrixGrandTotalsRespVO grandTotals;

}
