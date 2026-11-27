package cn.iocoder.yudao.module.mcp.controller.admin.playground.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 链路测试台对话响应 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiPlaygroundChatRespVO {

    @Schema(description = "AI 最终回复内容")
    private String reply;

    @Schema(description = "实际调用的默认模型名称")
    private String modelName;

    @Schema(description = "实际调用的模型供应商")
    private String provider;

    @Schema(description = "本次随消息上传并落盘的测试图片列表")
    private List<UploadedMedia> uploadedImages;

    @Schema(description = "本轮对话触发的工具调用追踪列表")
    private List<ToolTrace> toolTraces;

    @Schema(description = "更新后的精简对话历史（不含 Base64，便于多轮续传）")
    private List<Map<String, Object>> messages;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UploadedMedia {
        @Schema(description = "原始文件名")
        private String fileName;
        @Schema(description = "本地临时白名单路径（供 MCP 媒体工具读取）")
        private String localPath;
        @Schema(description = "预览访问 URL")
        private String fileUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ToolTrace {
        @Schema(description = "MCP 工具名")
        private String toolName;
        @Schema(description = "调用参数 JSON")
        private String argumentsJson;
        @Schema(description = "执行状态（OK / NEED_CONFIRM / AMBIGUOUS / VALIDATION_ERROR / FORBIDDEN / ERROR）")
        private String status;
        @Schema(description = "执行摘要")
        private String summary;
        @Schema(description = "关联业务类型")
        private String bizType;
        @Schema(description = "关联业务单据 ID")
        private Long bizId;
        @Schema(description = "关联业务单据号")
        private String bizNo;
        @Schema(description = "告警信息列表")
        private List<String> warnings;
        @Schema(description = "工具执行耗时（毫秒）")
        private Integer durationMs;
        @Schema(description = "原始结构化返回结果")
        private Object rawResult;
    }

}
