package cn.iocoder.yudao.module.agent.controller.admin.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Schema(description = "管理后台 - Agent 运行状态 Response VO")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentStatusRespVO {

    @Schema(description = "默认模型是否已就绪")
    private Boolean modelReady;

    @Schema(description = "当前激活的默认模型名称")
    private String activeModelName;

    @Schema(description = "当前激活的模型供应商")
    private String activeProvider;

    @Schema(description = "已注册的收敛工具名称列表")
    private List<String> registeredTools;

    @Schema(description = "模型上下文窗口大小（token）")
    private Integer contextWindow;

    @Schema(description = "思考强度：NONE / LOW / MEDIUM / HIGH")
    private String reasoningEffort;

}
