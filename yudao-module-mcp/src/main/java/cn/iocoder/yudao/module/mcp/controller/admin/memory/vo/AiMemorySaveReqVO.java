package cn.iocoder.yudao.module.mcp.controller.admin.memory.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 保存项目记忆 Markdown Request VO")
@Data
public class AiMemorySaveReqVO {

    @Schema(description = "作用域：global 或 project-{id}", requiredMode = Schema.RequiredMode.REQUIRED, example = "project-1024")
    @NotBlank(message = "记忆作用域不能为空")
    private String scope;

    @Schema(description = "完整 Markdown 内容", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "记忆内容不能为空")
    private String rawContent;

}
