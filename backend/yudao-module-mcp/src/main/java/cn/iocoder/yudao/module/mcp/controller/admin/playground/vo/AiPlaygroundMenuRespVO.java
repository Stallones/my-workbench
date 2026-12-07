package cn.iocoder.yudao.module.mcp.controller.admin.playground.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - AI 链路测试台默认菜单与状态 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiPlaygroundMenuRespVO {

    @Schema(description = "当前启用默认模型名称")
    private String activeModelName;

    @Schema(description = "当前启用默认模型供应商")
    private String activeProvider;

    @Schema(description = "是否存在可用模型配置")
    private Boolean modelReady;

    @Schema(description = "默认数字快捷指令菜单（0~9）")
    private List<MenuCommand> commands;

    @Schema(description = "固定图片名触发说明")
    private List<ImageFlow> imageFlows;

    @Schema(description = "已注册的 MCP 工具名列表")
    private List<String> registeredTools;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MenuCommand {
        @Schema(description = "数字指令编号")
        private String code;
        @Schema(description = "指令标题")
        private String label;
        @Schema(description = "对应调用工具与用途说明")
        private String description;
        @Schema(description = "发送示例文本")
        private String sampleInput;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImageFlow {
        @Schema(description = "固定图片文件名")
        private String fileName;
        @Schema(description = "场景名称")
        private String label;
        @Schema(description = "预期触发链路")
        private String description;
    }

}
