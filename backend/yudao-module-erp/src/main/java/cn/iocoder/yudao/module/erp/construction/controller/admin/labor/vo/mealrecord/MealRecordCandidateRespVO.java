package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.mealrecord;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - erp 餐费统计候选工人 Response VO")
@Data
public class MealRecordCandidateRespVO {

    @Schema(description = "工人编号")
    private Long workerId;

    @Schema(description = "工号")
    private String workerNo;

    @Schema(description = "工人姓名")
    private String workerName;

    @Schema(description = "工种编号")
    private Long workTypeId;

    @Schema(description = "工种名称")
    private String workTypeName;

    @Schema(description = "当日是否已在当前项目签到")
    private Boolean checkedInToday;

}
