package cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 每日签到 Request VO")
@Data
public class WorkLogCheckInReqVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "项目编号不能为空")
    private Long projectId;

    @Schema(description = "记工日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-11-18")
    @NotNull(message = "记工日期不能为空")
    private LocalDate workDate;

    @Schema(description = "天气", example = "晴")
    private String weather;

    @Schema(description = "签到工人编号数组", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1024, 2048]")
    private List<Long> workerIds;

}
