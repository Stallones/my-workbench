package cn.iocoder.yudao.module.mcp.dal.dataobject.model;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * ERP AI 模型配置 DO
 */
@TableName("erp_ai_model_config")
@KeySequence("erp_ai_model_config_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErpAiModelConfigDO extends BaseDO {

    @TableId
    private Long id;

    /**
     * 配置名称（如：阿里云千问视觉 / Gemini Flash）
     */
    private String name;

    /**
     * 供应商：OPENAI_COMPAT / DEEPSEEK
     */
    private String provider;

    /**
     * 用途：GENERAL / VISION_OCR / TEXT_EXTRACT / EMBEDDING
     */
    private String purpose;

    /**
     * 供应商接口根地址
     */
    private String baseUrl;

    /**
     * AES-GCM 密文 API Key
     */
    private String apiKeyEncrypted;

    /**
     * 脱敏展示密钥，如 sk-****1234
     */
    private String apiKeyMasked;

    /**
     * 模型标识，如 qwen-vl-max / deepseek-chat / deepseek-reasoner
     */
    private String modelId;

    /**
     * 上下文窗口大小（token，默认 32768）
     */
    private Integer contextWindow;

    /**
     * 思考强度：NONE / LOW / MEDIUM / HIGH
     */
    private String reasoningEffort;

    /**
     * 采样温度（0.00 ~ 2.00）
     */
    private BigDecimal temperature;

    /**
     * 超时时间（秒）
     */
    private Integer timeoutSeconds;

    /**
     * 最大重试次数
     */
    private Integer maxRetries;

    /**
     * 是否为同 purpose 下的默认启用路由
     */
    private Boolean isDefault;

    /**
     * 状态：0 启用 / 1 停用
     */
    private Integer status;

    /**
     * 最近连通性测试状态：UNTESTED / SUCCESS / FAILED
     */
    private String lastTestStatus;

    /**
     * 最近连通性测试时间
     */
    private LocalDateTime lastTestTime;

    /**
     * 最近连通性测试消息
     */
    private String lastTestMessage;

    /**
     * 备注
     */
    private String remark;

}
