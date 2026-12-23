package cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.overview;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - ERP 概览 Response VO")
@Data
public class ErpOverviewRespVO {

    @Schema(description = "服务器当日日期（yyyy-MM-dd）", example = "2026-11-30")
    private String today;

    @Schema(description = "筛选的项目编号", example = "2")
    private Long projectId;

    @Schema(description = "核心指标卡片")
    private Kpi kpi;

    @Schema(description = "待办事项汇总")
    private List<TodoItem> todos;

    @Schema(description = "近 7 天出勤人数趋势")
    private List<AttendanceTrendItem> attendanceTrend;

    @Schema(description = "未开工与在建项目列表（不受 projectId 筛选影响）")
    private List<ProjectItem> projects;

    @Schema(description = "库存有货品项汇总")
    private StockSummary stock;

    @Data
    public static class Kpi {
        private Long projectTotal;
        private Long projectActive;
        private Long projectNotStarted;
        private Long workerActive;
        private Integer todayAttendance;
        private Long monthPurchaseInCount;
        private BigDecimal monthPurchaseInAmount;
        private BigDecimal monthShiftDays;
        private BigDecimal monthDailyMeasureAmount;
    }

    @Data
    public static class TodoItem {
        private String key;
        private Long count;
        @Schema(description = "单项目视角下额外存在的全局/班组待办数（如工资单 ALL/TEAM）")
        private Long extraGlobalCount;
    }

    @Data
    public static class AttendanceTrendItem {
        private String date;
        private Integer headcount;
    }

    @Data
    public static class ProjectItem {
        private Long id;
        private String name;
        private Integer status;
        private String startDate;
        private Integer todayAttendance;
        private BigDecimal monthDailyMeasureAmount;
        private Long pendingCount;
    }

    @Data
    public static class StockSummary {
        private Long ownerAItemCount;
        private Long ownerBItemCount;
    }

}
