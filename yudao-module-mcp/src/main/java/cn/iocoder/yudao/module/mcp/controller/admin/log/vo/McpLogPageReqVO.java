package cn.iocoder.yudao.module.mcp.controller.admin.log.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - MCP 审计日志分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class McpLogPageReqVO extends PageParam {

    @Schema(description = "创建时间范围")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

    @Schema(description = "归属项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "所属模块", example = "LABOR")
    private String module;

    @Schema(description = "工具名称", example = "erp_submit_daily_checkin")
    private String toolName;

    @Schema(description = "执行状态", example = "SUCCESS")
    private String status;

    @Schema(description = "是否仅看非 SUCCESS 记录", example = "false")
    private Boolean onlyNonSuccess;

    @Schema(description = "关键字（匹配单据号/追踪号/工具名/摘要）", example = "JG20261127")
    private String keyword;

}
