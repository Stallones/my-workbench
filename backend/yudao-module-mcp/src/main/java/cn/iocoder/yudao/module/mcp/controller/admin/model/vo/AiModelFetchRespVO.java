package cn.iocoder.yudao.module.mcp.controller.admin.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - 从 URL 拉取可用模型列表 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiModelFetchRespVO {

    @Schema(description = "实际请求的模型列表 URL")
    private String resolvedModelsUrl;

    @Schema(description = "拉取到的模型总数")
    private Integer total;

    @Schema(description = "可用模型列表及自动识别的上下文与思考强度")
    private List<ModelOption> models;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ModelOption {

        @Schema(description = "模型 ID", example = "deepseek-reasoner")
        private String modelId;

        @Schema(description = "所属提供方", example = "deepseek")
        private String ownedBy;

        @Schema(description = "识别或推断的上下文窗口（token）", example = "131072")
        private Integer contextWindow;

        @Schema(description = "是否支持思考/推理模式", example = "true")
        private Boolean supportsThinking;

        @Schema(description = "推荐默认思考强度：NONE / LOW / MEDIUM / HIGH", example = "MEDIUM")
        private String recommendedReasoningEffort;

        @Schema(description = "元数据来源：REMOTE / INFERRED", example = "INFERRED")
        private String metadataSource;

    }

}
