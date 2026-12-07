package cn.iocoder.yudao.module.mcp.controller.admin.memory.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目记忆历史快照条目 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiMemoryHistoryRespVO {

    @Schema(description = "快照文件名", example = "20261127-004512-ai.md")
    private String fileName;

    @Schema(description = "文件大小（字节）")
    private Long sizeBytes;

    @Schema(description = "快照创建时间")
    private LocalDateTime createTime;

}
