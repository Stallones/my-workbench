package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Schema(description = "管理后台 - Agent 手动压缩会话 Request VO")
@Data
public class AgentSessionCompactReqVO {

    @Schema(description = "会话唯一键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "sessionKey 不能为空")
    private String sessionKey;

    @Schema(description = "保留最近对话轮数（默认 2）")
    @Min(value = 1, message = "保留轮数最小为 1")
    @Max(value = 10, message = "保留轮数最大为 10")
    private Integer keepRecentTurns;

    @Schema(description = "当活跃轮次较少时是否强制压缩早期已结束轮次（默认 true）")
    private Boolean force;

}
