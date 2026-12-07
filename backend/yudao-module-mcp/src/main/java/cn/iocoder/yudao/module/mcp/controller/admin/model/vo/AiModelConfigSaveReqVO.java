package cn.iocoder.yudao.module.mcp.controller.admin.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - AI 模型配置新增/修改 Request VO")
@Data
public class AiModelConfigSaveReqVO {

    @Schema(description = "编号（修改时必传）", example = "1")
    private Long id;

    @Schema(description = "配置名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "阿里云千问视觉")
    @NotBlank(message = "配置名称不能为空")
    @Size(max = 100, message = "配置名称长度不能超过 100")
    private String name;

    @Schema(description = "供应商：OPENAI_COMPAT / DEEPSEEK", requiredMode = Schema.RequiredMode.REQUIRED, example = "OPENAI_COMPAT")
    @NotBlank(message = "供应商不能为空")
    private String provider;

    @Schema(description = "用途：GENERAL / VISION_OCR / TEXT_EXTRACT / EMBEDDING", example = "VISION_OCR")
    private String purpose;

    @Schema(description = "供应商接口根地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://dashscope.aliyuncs.com/compatible-mode/v1")
    @NotBlank(message = "接口根地址不能为空")
    @Size(max = 512, message = "接口根地址长度不能超过 512")
    private String baseUrl;

    @Schema(description = "API Key（编辑时留空或保留脱敏占位符则维持原密文不变）", example = "sk-xxxxxxxx")
    private String apiKey;

    @Schema(description = "模型标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "deepseek-chat")
    @NotBlank(message = "模型标识不能为空")
    @Size(max = 128, message = "模型标识长度不能超过 128")
    private String modelId;

    @Schema(description = "上下文窗口大小（token）", example = "131072")
    @Min(value = 1024, message = "上下文窗口不能小于 1024")
    @Max(value = 4000000, message = "上下文窗口不能大于 4000000")
    private Integer contextWindow;

    @Schema(description = "思考强度：NONE / LOW / MEDIUM / HIGH", example = "MEDIUM")
    @Size(max = 16, message = "思考强度长度不能超过 16")
    private String reasoningEffort;

    @Schema(description = "采样温度", example = "0.10")
    @DecimalMin(value = "0.00", message = "采样温度不能小于 0")
    @DecimalMax(value = "2.00", message = "采样温度不能大于 2")
    private BigDecimal temperature;

    @Schema(description = "超时时间（秒）", example = "60")
    @Min(value = 3, message = "超时时间不能小于 3 秒")
    @Max(value = 600, message = "超时时间不能大于 600 秒")
    private Integer timeoutSeconds;

    @Schema(description = "最大重试次数", example = "1")
    @Min(value = 0, message = "重试次数不能小于 0")
    @Max(value = 5, message = "重试次数不能大于 5")
    private Integer maxRetries;

    @Schema(description = "是否为同用途默认模型", example = "false")
    private Boolean isDefault;

    @Schema(description = "状态（0启用 1停用）", example = "0")
    private Integer status;

    @Schema(description = "备注")
    @Size(max = 500, message = "备注长度不能超过 500")
    private String remark;

}
