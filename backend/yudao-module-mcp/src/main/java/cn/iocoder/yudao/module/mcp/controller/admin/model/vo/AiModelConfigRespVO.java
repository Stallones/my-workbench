package cn.iocoder.yudao.module.mcp.controller.admin.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 模型配置 Response VO")
@Data
public class AiModelConfigRespVO {

    @Schema(description = "编号", example = "1")
    private Long id;

    @Schema(description = "配置名称", example = "阿里云千问视觉")
    private String name;

    @Schema(description = "供应商", example = "OPENAI_COMPAT")
    private String provider;

    @Schema(description = "用途", example = "VISION_OCR")
    private String purpose;

    @Schema(description = "供应商接口根地址")
    private String baseUrl;

    @Schema(description = "脱敏 API Key", example = "sk-****1234")
    private String apiKeyMasked;

    @Schema(description = "模型标识", example = "deepseek-chat")
    private String modelId;

    @Schema(description = "上下文窗口大小（token）", example = "131072")
    private Integer contextWindow;

    @Schema(description = "思考强度：NONE / LOW / MEDIUM / HIGH", example = "MEDIUM")
    private String reasoningEffort;

    @Schema(description = "采样温度", example = "0.10")
    private BigDecimal temperature;

    @Schema(description = "超时时间（秒）", example = "60")
    private Integer timeoutSeconds;

    @Schema(description = "最大重试次数", example = "1")
    private Integer maxRetries;

    @Schema(description = "是否为同用途默认模型")
    private Boolean isDefault;

    @Schema(description = "状态（0启用 1停用）")
    private Integer status;

    @Schema(description = "最近连通性测试状态：UNTESTED / SUCCESS / FAILED")
    private String lastTestStatus;

    @Schema(description = "最近连通性测试时间")
    private LocalDateTime lastTestTime;

    @Schema(description = "最近连通性测试消息")
    private String lastTestMessage;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

}
