package cn.iocoder.yudao.module.mcp.controller.admin.backup.vo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 分层备份系统总览状态")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BackupStatusRespVO {

    @Schema(description = "后端备份特性开关是否启用")
    private Boolean featureEnabled;

    @Schema(description = "当前运行环境标识（DEV / PROD）")
    private String environment;

    @Schema(description = "是否允许刷新开发库")
    private Boolean allowDevRefresh;

    @Schema(description = "功能关闭原因说明")
    private String disabledReason;

    @Schema(description = "WSL Runner 是否在线")
    private Boolean runnerOnline;

    @Schema(description = "WSL Runner 版本")
    private String runnerVersion;

    @Schema(description = "WSL Runner 状态说明")
    private String runnerMessage;

    @Schema(description = "备份是否过期")
    private Boolean stale;

    @Schema(description = "备份过期原因")
    private String staleReason;

    @Schema(description = "是否错过定时窗口")
    private Boolean missedScheduleWindow;

    @Schema(description = "距离上次成功备份的小时数")
    private Double hoursSinceLastSuccess;

    @Schema(description = "下次计划执行时间")
    private String nextScheduledAt;

    @Schema(description = "当前执行中的任务")
    private BackupRunRespVO activeRun;

    @Schema(description = "最近一次成功任务")
    private BackupRunRespVO lastSuccessRun;

    @Schema(description = "Common 镜像信息")
    private BackupCommonMirrorInfoVO commonMirrorInfo;

    @Schema(description = "当前备份策略配置")
    private BackupConfigVO config;

}
