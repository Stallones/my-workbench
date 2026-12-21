package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 备份/同步任务运行记录")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupRunRespVO {

    @Schema(description = "任务 ID")
    private String runId;

    @Schema(description = "任务类型")
    private String runType;

    @Schema(description = "任务状态")
    private String status;

    @Schema(description = "触发人")
    private String triggeredBy;

    @Schema(description = "目标列表")
    private List<String> targets;

    @Schema(description = "快照时间戳标识")
    private String snapshotStamp;

    @Schema(description = "开始时间")
    private String startedAt;

    @Schema(description = "结束时间")
    private String finishedAt;

    @Schema(description = "耗时（毫秒）")
    private Long durationMs;

    @Schema(description = "源库 Flyway 版本")
    private String sourceFlywayVersion;

    @Schema(description = "PostgreSQL 导出字节数")
    private Long pgDumpBytes;

    @Schema(description = "MinIO 对象数量")
    private Integer minioObjectCount;

    @Schema(description = "MinIO 总字节数")
    private Long minioTotalBytes;

    @Schema(description = "AI 项目记忆文件数量")
    private Integer aiMemoryFileCount;

    @Schema(description = "AI 项目记忆总字节数")
    private Long aiMemoryTotalBytes;

    @Schema(description = "跨存储一致性校验结果")
    private BackupCrossStoreCheckVO crossStoreCheck;

    @Schema(description = "各目标执行结果")
    private List<BackupTargetResultVO> targetResults;

    @Schema(description = "步骤日志")
    private List<BackupStepLogVO> steps;

    @Schema(description = "错误信息")
    private String errorMessage;

    @Schema(description = "恢复与运维提醒")
    private List<String> recoveryReminders;

}
