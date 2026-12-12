package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 施工日志 Response VO")
@Data
public class ConstructionLogRespVO {

    @Schema(description = "施工日志编号")
    private Long id;

    @Schema(description = "所属项目编号")
    private Long projectId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "编号/版号")
    private String logNo;

    @Schema(description = "日期")
    private LocalDate logDate;

    @Schema(description = "工程名称")
    private String engineeringName;

    @Schema(description = "施工单位")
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

    @Schema(description = "当日到货材料设备摘要快照")
    private String dailyArrivalText;

    @Schema(description = "总体进度")
    private String overallProgress;

    @Schema(description = "今日工作完成情况")
    private String todayWorkSummary;

    @Schema(description = "明日工作计划")
    private String tomorrowWorkPlan;

    @Schema(description = "现场需协调解决事项及紧前工作")
    private String coordinationIssues;

    @Schema(description = "填报来源：MANUAL 人工 / AI 代填")
    private String sourceType;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "材料汇总项数量（列表展示用）")
    private Integer materialCount;

    @Schema(description = "材料构配件设备到货情况汇总快照")
    private List<ConstructionLogMaterialRespVO> materials;

    @Schema(description = "第 2 页材料汇总表启用的可选列编码")
    private List<String> materialOptionalColumns;

}
