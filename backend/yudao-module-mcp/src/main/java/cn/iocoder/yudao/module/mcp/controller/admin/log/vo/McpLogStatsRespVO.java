package cn.iocoder.yudao.module.mcp.controller.admin.log.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - MCP 审计日志今日统计 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpLogStatsRespVO {

    @Schema(description = "今日总调用次数", example = "42")
    private Long todayTotalCount;

    @Schema(description = "今日成功写入单据数", example = "18")
    private Long todaySuccessWriteCount;

    @Schema(description = "今日记忆沉淀次数", example = "5")
    private Long todayMemoryUpdateCount;

    @Schema(description = "今日异常/拦截次数", example = "2")
    private Long todayAbnormalCount;

}
