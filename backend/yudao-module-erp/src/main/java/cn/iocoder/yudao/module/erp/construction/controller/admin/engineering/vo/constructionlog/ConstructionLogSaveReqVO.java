package cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 施工日志新增/修改 Request VO")
@Data
public class ConstructionLogSaveReqVO {

    @Schema(description = "施工日志编号", example = "1")
    private Long id;

    @Schema(description = "所属项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "所属项目编号不能为空")
    private Long projectId;

    @Schema(description = "施工日志编号/版号（留空沿用项目默认版号 HFL-WX-2026-001）", example = "HFL-WX-2026-001")
    private String logNo;

    @Schema(description = "施工日志日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-09")
    @NotNull(message = "施工日志日期不能为空")
    private LocalDate logDate;

    @Schema(description = "工程名称", example = "亨峰隆 车间钢架平台")
    private String engineeringName;

    @Schema(description = "施工单位", example = "湖北万兴建安有限公司")
    private String constructionUnit;

    @Schema(description = "施工人员人数", example = "12")
    private Integer workerCount;

    @Schema(description = "管理人员人数", example = "3")
    private Integer managerCount;

    @Schema(description = "施工机械")
    private String machineryDesc;

    @Schema(description = "天气多选（SUNNY/CLOUDY/RAINY/SNOWY）")
    private List<String> weatherTypes;

    @Schema(description = "最低气温（℃）", example = "18")
    private String tempMin;

    @Schema(description = "最高气温（℃）", example = "24")
    private String tempMax;

    @Schema(description = "当日到货材料设备摘要快照（留空时自动从当日甲供入库生成）")
    private String dailyArrivalText;

    @Schema(description = "总体进度")
    private String overallProgress;

    @Schema(description = "今日工作完成情况")
    private String todayWorkSummary;

    @Schema(description = "明日工作计划")
    private String tomorrowWorkPlan;

    @Schema(description = "现场需协调解决事项及紧前工作")
    private String coordinationIssues;

    @Schema(description = "填报来源：MANUAL 人工 / AI 代填（系统内部使用）", example = "MANUAL")
    private String sourceType;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "第 2 页材料构配件设备到货情况汇总快照")
    @Valid
    private List<ConstructionLogMaterialSaveReqVO> materials;

    @Schema(description = "第 2 页材料汇总表启用的可选列编码（null=默认兼容，空数组=不启用任何可选列）")
    private List<String> materialOptionalColumns;

}
