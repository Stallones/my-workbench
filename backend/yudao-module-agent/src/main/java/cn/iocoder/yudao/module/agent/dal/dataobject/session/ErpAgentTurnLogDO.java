package cn.iocoder.yudao.module.agent.dal.dataobject.session;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentToolTraceVO;
import cn.iocoder.yudao.module.mcp.framework.mybatis.PgJsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.util.List;

/**
 * ERP Agent 对话展示消息与工具调用轨迹 DO
 */
@TableName(value = "erp_agent_turn_log", autoResultMap = true)
@KeySequence("erp_agent_turn_log_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpAgentTurnLogDO extends BaseDO {

    @TableId
    private Long id;

    /**
     * 所属会话唯一键
     */
    private String sessionKey;

    /**
     * 归属后台操作员 ID
     */
    private Long userId;

    /**
     * 会话内顺序号
     */
    private Integer turnIndex;

    /**
     * 角色：user / assistant
     */
    private String role;

    /**
     * 对话文本内容
     */
    private String contentText;

    /**
     * 模型推理/思考过程文本
     */
    private String thinkingText;

    /**
     * 上传图片列表（JSONB 数组）
     */
    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private List<String> mediaUrls;

    /**
     * 工具调用轨迹列表（JSONB 数组）
     */
    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private List<AgentToolTraceVO> toolTraces;

    /**
     * 状态：SUCCESS / INTERRUPTED / FAILED
     */
    private String status;

    /**
     * 响应模型标识
     */
    private String modelName;

    /**
     * 模型供应商
     */
    private String provider;

}
