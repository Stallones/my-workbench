package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - Agent 对话会话 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentSessionRespVO {

    @Schema(description = "会话唯一键")
    private String sessionKey;

    @Schema(description = "会话标题")
    private String title;

    @Schema(description = "默认关联项目 ID")
    private Long projectId;

    @Schema(description = "最近压缩摘要")
    private String summaryText;

    @Schema(description = "工作记忆消息条数")
    private Integer messageCount;

    @Schema(description = "累计压缩次数")
    private Integer compactedCount;

    @Schema(description = "已压缩截止的 turn_log.id")
    private Long compactedBeforeTurnId;

    @Schema(description = "最近压缩时间")
    private LocalDateTime lastCompactedTime;

    @Schema(description = "是否正在后台流式生成")
    private Boolean running;

    @Schema(description = "最近活跃时间")
    private LocalDateTime lastActiveTime;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
