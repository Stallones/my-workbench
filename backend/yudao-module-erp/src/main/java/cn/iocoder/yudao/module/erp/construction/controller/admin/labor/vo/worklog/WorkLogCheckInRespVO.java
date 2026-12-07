package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 每日签到 Response VO")
@Data
public class WorkLogCheckInRespVO {

    @Schema(description = "记工单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long logId;

    @Schema(description = "本次新生成的记工明细数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer createdCount;

    @Schema(description = "已存在而跳过的工人数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer skippedCount;

}
