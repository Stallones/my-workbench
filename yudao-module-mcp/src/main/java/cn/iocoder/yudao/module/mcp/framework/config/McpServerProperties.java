package cn.iocoder.yudao.module.mcp.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ERP MCP 模块配置项
 */
@Data
@ConfigurationProperties(prefix = "yudao.mcp")
public class McpServerProperties {

    /**
     * 是否启用 MCP 端点
     */
    private boolean enabled = true;

    /**
     * MCP Bearer API Key（从环境变量 ERP_MCP_API_KEY 注入）
     */
    private String apiKey = "";

    /**
     * 模型密钥 AES-GCM 主密钥（从环境变量 AI_CRYPTO_KEY 注入）
     */
    private String cryptoKey = "";

    /**
     * MCP 请求绑定的系统网关用户名
     */
    private String gatewayUsername = "ai-gateway";

    /**
     * 允许访问 /mcp 的客户端 IP 白名单
     */
    private List<String> allowedClientIps = new ArrayList<>(Arrays.asList("127.0.0.1", "0:0:0:0:0:0:0:1", "::1"));

    /**
     * 允许 MCP 工具读取本地媒体的目录白名单
     */
    private List<String> allowedMediaDirs = new ArrayList<>();

    /**
     * AI 链路测试台临时上传媒体目录（自动纳入本地媒体白名单）
     */
    private String playgroundMediaDir = "./data/ai-playground-media";

    /**
     * 单个媒体文件最大字节数（默认 20MB）
     */
    private long maxMediaBytes = 20L * 1024 * 1024;

    /**
     * 项目记忆 Markdown 存储根目录
     */
    private String memoryDir = "./data/ai-memory";

    /**
     * 每个作用域保留的历史快照最大份数
     */
    private int memoryMaxHistory = 50;

}
