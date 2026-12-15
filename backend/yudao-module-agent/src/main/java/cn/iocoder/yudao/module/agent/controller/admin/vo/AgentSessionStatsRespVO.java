package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - Agent 会话上下文统计 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentSessionStatsRespVO {

    @Schema(description = "会话唯一键")
    private String sessionKey;

    @Schema(description = "当前已占用 token（优先结合真实 prompt_tokens 与估算值）")
    private Integer usedTokens;

    @Schema(description = "基于上下文消息估算 token")
    private Integer estTokens;

    @Schema(description = "模型上下文窗口上限 token")
    private Integer contextWindow;

    @Schema(description = "上下文占用百分比（0~100）")
    private Double usagePct;

    @Schema(description = "当前活跃窗口消息数")
    private Integer activeMessages;

    @Schema(description = "会话历史总消息数")
    private Integer totalMessages;

    @Schema(description = "累计压缩次数")
    private Integer compactedCount;

    @Schema(description = "已压缩截止的 turn_log.id")
    private Long compactedBeforeTurnId;

    @Schema(description = "压缩摘要字符数")
    private Integer summaryChars;

    @Schema(description = "最近压缩时间")
    private LocalDateTime lastCompactedTime;

    @Schema(description = "自动触发压缩阈值百分比")
    private Integer autoThresholdPct;

    @Schema(description = "当前是否正在后台生成")
    private Boolean running;

}
