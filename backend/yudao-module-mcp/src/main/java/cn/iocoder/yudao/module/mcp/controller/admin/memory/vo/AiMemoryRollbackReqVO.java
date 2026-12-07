package cn.iocoder.yudao.module.mcp.controller.admin.memory.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Schema(description = "管理后台 - 回滚项目记忆历史快照 Request VO")
@Data
public class AiMemoryRollbackReqVO {

    @Schema(description = "作用域：global 或 project-{id}", requiredMode = Schema.RequiredMode.REQUIRED, example = "project-1024")
    @NotBlank(message = "记忆作用域不能为空")
    private String scope;

    @Schema(description = "历史快照文件名", requiredMode = Schema.RequiredMode.REQUIRED, example = "20261127-004512-ai.md")
    @NotBlank(message = "快照文件名不能为空")
    private String file;

}
