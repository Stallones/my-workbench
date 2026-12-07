package cn.iocoder.yudao.module.mcp.controller.admin.memory.vo;

import cn.iocoder.yudao.module.mcp.service.memory.MemoryMarkdownEngine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 项目记忆内容 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiMemoryContentRespVO {

    @Schema(description = "作用域", example = "project-1024")
    private String scope;

    @Schema(description = "标题")
    private String title;

    @Schema(description = "最后更新时间")
    private String lastUpdated;

    @Schema(description = "更新人")
    private String updatedBy;

    @Schema(description = "文件是否已落盘")
    private Boolean exists;

    @Schema(description = "原始 Markdown 文本")
    private String rawContent;

    @Schema(description = "第 1 节：人员与班组映射")
    private List<MemoryMarkdownEngine.MemoryTableRow> section1Rows;

    @Schema(description = "第 2 节：供应商与物料目录映射")
    private List<MemoryMarkdownEngine.MemoryTableRow> section2Rows;

    @Schema(description = "第 3 节：计价清单与合同清单映射")
    private List<MemoryMarkdownEngine.MemoryTableRow> section3Rows;

    @Schema(description = "第 4 节：业务规则与习惯")
    private List<String> section4Rules;

}
