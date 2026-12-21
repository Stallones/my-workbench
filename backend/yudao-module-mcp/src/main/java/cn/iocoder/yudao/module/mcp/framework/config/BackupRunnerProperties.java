package cn.iocoder.yudao.module.mcp.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 分层备份与同步 Runner 连接配置
 */
@Data
@ConfigurationProperties(prefix = "yudao.backup")
public class BackupRunnerProperties {

    /**
     * 是否启用备份管理功能（默认关闭）
     */
    private boolean enabled = false;

    /**
     * 当前运行环境标识（DEV / PROD）
     */
    private String environment = "DEV";

    /**
     * 是否允许从界面触发刷新开发库（生产环境必须为 false）
     */
    private boolean allowDevRefresh = false;

    /**
     * WSL Backup Runner 基础地址
     */
    private String runnerBaseUrl = "http://127.0.0.1:18990";

    /**
     * 调用 WSL Backup Runner 的 Bearer Token
     */
    private String runnerToken = "";

    /**
     * HTTP 连接超时（毫秒）
     */
    private int connectTimeoutMs = 3000;

    /**
     * HTTP 读取超时（毫秒）
     */
    private int readTimeoutMs = 30000;

}
