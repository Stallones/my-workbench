package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 创建 Agent 对话会话 Request VO")
@Data
public class AgentSessionCreateReqVO {

    @Schema(description = "默认关联项目 ID")
    private Long projectId;

    @Schema(description = "会话标题")
    @Size(max = 120, message = "会话标题长度不能超过 120 个字符")
    private String title;

}
