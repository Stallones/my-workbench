package cn.iocoder.yudao.module.mcp.controller.admin.memory.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目记忆作用域信息 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiMemoryScopeRespVO {

    @Schema(description = "作用域标识：global 或 project-{id}", example = "project-1024")
    private String scope;

    @Schema(description = "展示名称", example = "东区市政改造")
    private String label;

    @Schema(description = "关联项目 ID（global 时为空）", example = "1024")
    private Long projectId;

    @Schema(description = "项目编码")
    private String projectNo;

    @Schema(description = "记忆文件是否已落盘")
    private Boolean exists;

    @Schema(description = "记忆条目总数")
    private Integer itemCount;

    @Schema(description = "最后更新时间")
    private LocalDateTime lastModifiedTime;

}
