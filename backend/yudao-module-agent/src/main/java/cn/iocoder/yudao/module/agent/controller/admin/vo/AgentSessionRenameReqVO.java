package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 重命名 Agent 对话会话 Request VO")
@Data
public class AgentSessionRenameReqVO {

    @Schema(description = "会话唯一键", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "会话编号不能为空")
    private String sessionKey;

    @Schema(description = "新会话标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "会话标题不能为空")
    @Size(max = 120, message = "会话标题长度不能超过 120 个字符")
    private String title;

}
