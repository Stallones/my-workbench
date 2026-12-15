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
     * 压缩保留区 token（避免默认 20000 在 16K~32K 模型下触发钳制）
     */
    private int compactionReserved = 4096;

    /**
     * 上下文压缩触发阈值（token）
     */
    private int compactionTriggerTokens = 24000;

    /**
     * 上下文压缩触发阈值（消息条数）
     */
    private int compactionTriggerMessages = 30;

    /**
     * 压缩后保留最近对话的 token 上限
     */
    private int compactionKeepTokens = 6000;

    /**
     * 当 keepTokens <= 0 时按消息条数保留的最近消息数
     */
    private int compactionKeepMessages = 8;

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
