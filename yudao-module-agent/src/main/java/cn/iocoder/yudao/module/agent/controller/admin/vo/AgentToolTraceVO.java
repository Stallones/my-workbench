package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - Agent 单次工具调用轨迹 VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentToolTraceVO {

    @Schema(description = "工具调用唯一 ID")
    private String toolCallId;

    @Schema(description = "工具名称：erp_schema / erp_query / erp_write")
    private String toolName;

    @Schema(description = "调用参数 JSON")
    private String argumentsJson;

    @Schema(description = "执行状态：OK / NEED_CONFIRM / AMBIGUOUS / VALIDATION_ERROR / FORBIDDEN / ERROR")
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
