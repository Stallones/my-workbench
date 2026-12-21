package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 备份执行步骤日志")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupStepLogVO {

    @Schema(description = "步骤标识")
    private String stepKey;

    @Schema(description = "步骤名称")
    private String stepName;

    @Schema(description = "步骤状态")
    private String status;

    @Schema(description = "开始时间")
    private String startedAt;

    @Schema(description = "结束时间")
    private String finishedAt;

    @Schema(description = "耗时（毫秒）")
    private Long durationMs;

    @Schema(description = "步骤说明")
    private String message;

}
