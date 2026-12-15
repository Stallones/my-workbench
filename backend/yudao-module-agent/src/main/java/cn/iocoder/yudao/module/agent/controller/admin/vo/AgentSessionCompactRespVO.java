package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - Agent 手动压缩会话 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentSessionCompactRespVO {

    @Schema(description = "本次是否成功执行压缩")
    private Boolean compacted;

    @Schema(description = "未压缩时的说明原因")
    private String reason;

    @Schema(description = "本次被压缩归档的消息数")
    private Integer compactedMessages;

    @Schema(description = "压缩前上下文 token")
    private Integer beforeTokens;

    @Schema(description = "压缩后上下文 token")
    private Integer afterTokens;

    @Schema(description = "最新会话信息")
    private AgentSessionRespVO session;

    @Schema(description = "最新上下文统计")
    private AgentSessionStatsRespVO stats;

}
