package cn.iocoder.yudao.module.agent.dal.dataobject.session;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.time.LocalDateTime;

/**
 * ERP Agent 对话会话与工作记忆快照 DO
 */
@TableName("erp_agent_session")
@KeySequence("erp_agent_session_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpAgentSessionDO extends BaseDO {

    @TableId
    private Long id;

    /**
     * 会话唯一键（如 ag_xxx）
     */
    private String sessionKey;

    /**
     * 归属后台操作员 ID
     */
    private Long userId;

    /**
     * 会话默认关联项目 ID
     */
    private Long projectId;

    /**
     * 会话标题
     */
    private String title;

    /**
     * 关联使用的模型配置 ID
     */
    private Long modelConfigId;

    /**
     * AgentStateStore 序列化快照 JSON
     */
    private String stateJson;

    /**
     * 最近一次上下文压缩摘要
     */
    private String summaryText;

    /**
     * 累计上下文压缩次数
     */
    private Integer compactedCount;

    /**
     * 已压缩截止的 erp_agent_turn_log.id
     */
    private Long compactedBeforeTurnId;

    /**
     * 最近一次上下文压缩时间
     */
    private LocalDateTime lastCompactedTime;

    /**
     * 最近一次模型调用真实 input_tokens
     */
    private Integer lastPromptTokens;

    /**
     * 采集 last_prompt_tokens 时对应的 turn_log.id
     */
    private Long lastUsageTurnId;

    /**
     * AgentState 上下文消息数
     */
    private Integer messageCount;

    /**
     * 乐观锁版本号
     */
    private Long version;

    /**
     * 最近活跃时间
     */
    private LocalDateTime lastActiveTime;

}
