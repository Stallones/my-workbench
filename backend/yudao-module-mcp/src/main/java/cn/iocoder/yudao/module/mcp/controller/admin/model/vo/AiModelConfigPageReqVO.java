package cn.iocoder.yudao.module.mcp.controller.admin.model.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - AI 模型配置分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AiModelConfigPageReqVO extends PageParam {

    @Schema(description = "配置名称", example = "阿里云千问视觉")
    private String name;

    @Schema(description = "供应商", example = "OPENAI_COMPAT")
    private String provider;

    @Schema(description = "用途", example = "VISION_OCR")
    private String purpose;

    @Schema(description = "状态（0启用 1停用）", example = "0")
    private Integer status;

}
