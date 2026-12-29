package cn.iocoder.yudao.module.agent.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ERP 对话 Agent 运行时配置属性
 */
@ConfigurationProperties(prefix = "yudao.agent")
@Data
public class ErpAgentProperties {

    /**
     * 单轮 ReAct 最大推理-工具步数
     */
    private int maxIters = 8;

    /**
     * 默认模型上下文窗口大小（token）
     */
    private int contextWindowSize = 32768;

    /**
     * 模型真实上下文窗口之外需要额外保留的安全余量（token）
     */
    private int compactionReserved = 4096;

    /**
     * 工具 schema 的预算（token）
     */
    private int compactionToolSchemaBudget = 4096;

    /**
     * 用户轮次边界软压缩阈值占可用上下文的比例
     */
    private double compactionTriggerRatio = 0.72;

    /**
     * 单轮 ReAct 执行期间的硬阈值比例；仅在逼近真实窗口上限时兜底压缩
     */
    private double compactionEmergencyTriggerRatio = 0.94;

    /**
     * 可选的手动 token 触发上限；小于等于 0 时按真实窗口动态计算
     */
    private int compactionTriggerTokens = 0;

    /**
     * 仅在用户轮次边界生效的消息条数阈值；0 表示仅按 token 触发
     */
    private int compactionTriggerMessages = 0;

    /**
     * 压缩后保留最近对话的 token 上限；小于等于 0 时按可用窗口动态计算
     */
    private int compactionKeepTokens = 0;

    /**
     * 压缩后恢复上下文保留比例
     */
    private double compactionKeepTokensRatio = 0.25;

    /**
     * 压缩后恢复上下文的最大 token 数
     */
    private int compactionKeepTokensMax = 32768;

    /**
     * 当 keepTokens <= 0 时按消息条数保留的最近消息数
     */
    private int compactionKeepMessages = 8;

    /**
     * 轻量裁剪旧工具结果时的最大输出字符数
     */
    private int compactionPruneMaxOutputChars = 1200;

    /**
     * 是否优先开启流式模型调用（遇到不支持流式 tool_calls 的兼容模型可设为 false 回退非流式再推送）
     */
    private boolean streamEnabled = true;

    /**
     * SSE 超时时间（毫秒），默认 11 分钟（大于后台 runTimeoutMs，避免长任务提前断流）
     */
    private long sseTimeoutMs = 660_000L;

    /**
     * 后台 Agent 单轮独立执行超时时间（毫秒），默认 10 分钟（与前端 SSE 连接断开解耦）
     */
    private long runTimeoutMs = 600_000L;

    /**
     * AgentScope 占位工作区目录（已禁用文件系统工具，仅作初始化占位）
     */
    private String workspaceDir = System.getProperty("java.io.tmpdir") + "/yudao-erp-agent-workspace";

}
