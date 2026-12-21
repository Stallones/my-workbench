package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 分层备份策略配置")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupConfigVO {

    @Schema(description = "是否启用定时备份")
    private Boolean scheduleEnabled;

    @Schema(description = "定时频率：DAILY / WEEKLY / INTERVAL_HOURS")
    private String scheduleFrequency;

    @Schema(description = "定时执行时间（HH:mm）")
    private String scheduleTime;

    @Schema(description = "每周执行日（1-7）")
    private Integer scheduleDayOfWeek;

    @Schema(description = "间隔小时数")
    private Integer scheduleIntervalHours;

    @Schema(description = "过期告警阈值（小时）")
    private Integer staleThresholdHours;

    @Schema(description = "是否包含 AI 项目记忆目录")
    private Boolean includeAiMemory;

    @Schema(description = "是否启用同机 Common 镜像层")
    private Boolean commonMirrorEnabled;

    @Schema(description = "Common 镜像是否同步 MinIO")
    private Boolean commonMirrorSyncMinio;

    @Schema(description = "是否启用 Windows 归档层")
    private Boolean windowsArchiveEnabled;

    @Schema(description = "Windows 归档目录路径")
    private String windowsArchivePath;

    @Schema(description = "Windows 归档保留份数")
    private Integer windowsArchiveKeepCount;

    @Schema(description = "移动硬盘/U 盘子目录名")
    private String removableSubdir;

    public static BackupConfigVO defaults() {
        return BackupConfigVO.builder()
                .scheduleEnabled(false)
                .scheduleFrequency("DAILY")
                .scheduleTime("02:00")
                .scheduleDayOfWeek(1)
                .scheduleIntervalHours(24)
                .staleThresholdHours(36)
                .includeAiMemory(true)
                .commonMirrorEnabled(true)
                .commonMirrorSyncMinio(true)
                .windowsArchiveEnabled(false)
                .windowsArchivePath("")
                .windowsArchiveKeepCount(7)
                .removableSubdir("my-workbench-backups")
                .build();
    }

}
