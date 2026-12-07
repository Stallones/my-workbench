package cn.iocoder.yudao.module.mcp.dal.dataobject.log;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.mcp.framework.mybatis.PgJsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.util.List;
import java.util.Map;

/**
 * MCP 调用审计日志 DO
 */
@TableName(value = "erp_ai_mcp_log", autoResultMap = true)
@KeySequence("erp_ai_mcp_log_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpAiMcpLogDO extends BaseDO {

    @TableId
    private Long id;

    /**
     * 同一轮对话或批量请求的追踪号
     */
    private String traceId;

    /**
     * 幂等键
     */
    private String idempotencyKey;

    /**
     * 客户端来源 IP
     */
    private String clientIp;

    /**
     * 工具名称（如 erp_submit_daily_checkin）
     */
    private String toolName;

    /**
     * 所属模块（LABOR / REIMBURSE / PURCHASE / STOCK / MACHINE / ENG / FINANCE_QUERY / MEMORY / MASTER）
     */
    private String module;

    /**
     * 动作类型（READ / WRITE / MEMORY）
     */
    private String actionType;

    /**
     * 归属项目 ID
     */
    private Long projectId;

    /**
     * 业务单据类型
     */
    private String bizType;

    /**
     * 业务主单据 ID
     */
    private Long bizId;

    /**
     * 业务单据号
     */
    private String bizNo;

    /**
     * 脱敏后的完整入参（JSONB）
     */
    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private Map<String, Object> requestArgs;

    /**
     * 人类可读执行摘要
     */
    private String responseSummary;

    /**
     * 结构化返回结果（JSONB）
     */
    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private Object responseData;

    /**
     * 告警列表（JSONB）
     */
    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private List<String> warnings;

    /**
     * 本次入库的 infra_file ID 数组（JSONB）
     */
    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private List<Long> mediaFileIds;

    /**
     * 本次入库原图访问 URL 数组（JSONB）
     */
    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private List<String> mediaUrls;

    /**
     * 执行状态：SUCCESS / NEED_CONFIRM / AMBIGUOUS / VALIDATION_ERROR / FORBIDDEN / FAILED / IDEMPOTENT_HIT
     */
    private String status;

    /**
     * 错误码
     */
    private Integer errorCode;

    /**
     * 错误详情
     */
    private String errorMessage;

    /**
     * 耗时（毫秒）
     */
    private Integer durationMs;

}
