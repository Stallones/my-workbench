package cn.iocoder.yudao.module.mcp.controller.admin.log.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - MCP 审计日志 Response VO")
@Data
public class McpLogRespVO {

    @Schema(description = "日志编号", example = "1")
    private Long id;

    @Schema(description = "追踪号", example = "mcp-9f3a12bc")
    private String traceId;

    @Schema(description = "幂等键")
    private String idempotencyKey;

    @Schema(description = "客户端 IP", example = "127.0.0.1")
    private String clientIp;

    @Schema(description = "工具名称", example = "erp_submit_daily_checkin")
    private String toolName;

    @Schema(description = "所属模块", example = "LABOR")
    private String module;

    @Schema(description = "动作类型", example = "WRITE")
    private String actionType;

    @Schema(description = "归属项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "业务单据类型", example = "WORK_LOG")
    private String bizType;

    @Schema(description = "业务主单据 ID", example = "1088")
    private Long bizId;

    @Schema(description = "业务单据号", example = "JG20261127001")
    private String bizNo;

    @Schema(description = "脱敏后的完整入参")
    private Map<String, Object> requestArgs;

    @Schema(description = "人类可读执行摘要")
    private String responseSummary;

    @Schema(description = "结构化返回结果")
    private Object responseData;

    @Schema(description = "告警列表")
    private List<String> warnings;

    @Schema(description = "入库文件 ID 列表")
    private List<Long> mediaFileIds;

    @Schema(description = "入库原图访问 URL 列表")
    private List<String> mediaUrls;

    @Schema(description = "执行状态", example = "SUCCESS")
    private String status;

    @Schema(description = "错误码")
    private Integer errorCode;

    @Schema(description = "错误详情")
    private String errorMessage;

    @Schema(description = "耗时（毫秒）", example = "125")
    private Integer durationMs;

    @Schema(description = "创建人")
    private String creator;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "关联业务单据当前最新状态编码")
    private Integer currentBizStatus;

    @Schema(description = "关联业务单据当前最新状态名称")
    private String currentBizStatusLabel;

    @Schema(description = "关联业务单据当前最新状态标签色")
    private String currentBizStatusColor;

}
