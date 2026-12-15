package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - Agent 历史消息 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentTurnMessageRespVO {

    @Schema(description = "记录 ID")
    private Long id;

    @Schema(description = "会话内序号")
    private Integer turnIndex;

    @Schema(description = "角色：user / assistant")
    private String role;

    @Schema(description = "文本内容")
    private String contentText;

    @Schema(description = "思考过程文本")
    private String thinkingText;

    @Schema(description = "上传图片 URL 列表")
    private List<String> mediaUrls;

    @Schema(description = "工具调用轨迹列表")
    private List<AgentToolTraceVO> toolTraces;

    @Schema(description = "状态：SUCCESS / INTERRUPTED / FAILED")
    private String status;

    @Schema(description = "响应模型名称")
    private String modelName;

    @Schema(description = "模型供应商")
    private String provider;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
