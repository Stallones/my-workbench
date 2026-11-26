package cn.iocoder.yudao.module.mcp.controller.admin.vision.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - AI 视觉识别报销单据 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiVisionReimburseExtractRespVO {

    @Schema(description = "原图落盘访问 URL", requiredMode = Schema.RequiredMode.REQUIRED)
    private String fileUrl;

    @Schema(description = "使用的 AI 模型名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String modelName;

    @Schema(description = "消费日期（yyyy-MM-dd）", example = "2026-11-26")
    private String expenseDate;

    @Schema(description = "报销金额", example = "128.50")
    private BigDecimal amount;

    @Schema(description = "费用类别：MEAL/HOTEL/PURCHASE_ADVANCE/REPAIR/FUEL/TRAVEL/OTHER", example = "MEAL")
    private String expenseCategory;

    @Schema(description = "摘要/事由", example = "工地加班工作餐")
    private String summary;

    @Schema(description = "商户/收款方名称", example = "老街餐馆")
    private String merchantName;

    @Schema(description = "支付渠道", example = "微信支付")
    private String paymentChannel;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "识别警告或人工核对提示")
    private List<String> warnings;

}
