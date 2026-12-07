package cn.iocoder.yudao.module.mcp.controller.admin.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 从 URL 拉取可用模型列表 Request VO")
@Data
public class AiModelFetchReqVO {

    @Schema(description = "已有模型配置 ID（编辑态未重输明文 Key 时用于复用已存储密文）", example = "1")
    private Long id;

    @Schema(description = "供应商：OPENAI_COMPAT / DEEPSEEK", example = "OPENAI_COMPAT")
    private String provider;

    @Schema(description = "供应商接口根地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://api.deepseek.com/v1")
    @NotBlank(message = "接口根地址不能为空")
    @Size(max = 512, message = "接口根地址长度不能超过 512")
    private String baseUrl;

    @Schema(description = "明文 API Key（可空或脱敏占位符）")
    private String apiKey;

}
