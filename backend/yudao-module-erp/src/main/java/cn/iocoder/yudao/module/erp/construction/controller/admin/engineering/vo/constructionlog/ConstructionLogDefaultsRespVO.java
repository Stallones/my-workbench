package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 新建施工日志默认带出值 Response VO")
@Data
public class ConstructionLogDefaultsRespVO {

    @Schema(description = "最近一篇日志日期（用于前端展示来源提示）")
    private LocalDate latestLogDate;

    @Schema(description = "默认编号/版号")
    private String logNo;

    @Schema(description = "默认工程名称")
    private String engineeringName;

    @Schema(description = "默认施工单位")
    private String constructionUnit;

    @Schema(description = "施工人员人数")
    private Integer workerCount;

    @Schema(description = "管理人员人数")
    private Integer managerCount;

    @Schema(description = "施工机械")
    private String machineryDesc;

    @Schema(description = "天气多选（SUNNY/CLOUDY/RAINY/SNOWY）")
    private List<String> weatherTypes;

    @Schema(description = "最低气温（℃）")
    private String tempMin;

    @Schema(description = "最高气温（℃）")
    private String tempMax;

    @Schema(description = "当日到货材料设备摘要（无到货时为 /）")
    private String dailyArrivalText;

    @Schema(description = "总体进度")
    private String overallProgress;

    @Schema(description = "今日工作完成情况")
    private String todayWorkSummary;

    @Schema(description = "明日工作计划")
    private String tomorrowWorkPlan;

    @Schema(description = "现场需协调解决事项及紧前工作")
    private String coordinationIssues;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "沿用上一篇日志的材料汇总列表")
    private List<ConstructionLogMaterialRespVO> materials;

    @Schema(description = "沿用上一篇日志的材料汇总表可选列编码")
    private List<String> materialOptionalColumns;

}
