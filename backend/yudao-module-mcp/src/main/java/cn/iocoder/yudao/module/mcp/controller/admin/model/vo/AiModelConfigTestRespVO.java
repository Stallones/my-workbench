package cn.iocoder.yudao.module.mcp.controller.admin.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - AI 模型连通性测试结果 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiModelConfigTestRespVO {

    @Schema(description = "是否成功")
    private Boolean success;

    @Schema(description = "测试状态：SUCCESS / FAILED")
    private String status;

    @Schema(description = "测试反馈消息")
    private String message;

    @Schema(description = "耗时（毫秒）")
    private Long latencyMs;

    @Schema(description = "测试时间")
    private LocalDateTime testTime;

}
