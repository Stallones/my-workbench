package cn.iocoder.yudao.module.mcp.framework.config;

import cn.iocoder.yudao.framework.swagger.config.YudaoSwaggerAutoConfiguration;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MCP 模块 Web 与 OpenAPI 分组配置
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({McpServerProperties.class, BackupRunnerProperties.class})
public class McpWebConfiguration {

    /**
     * AI 管理端 API 分组（匹配 /admin-api/erp/ai/**）
     */
    @Bean
    public GroupedOpenApi aiGroupedOpenApi() {
        return YudaoSwaggerAutoConfiguration.buildGroupedOpenApi("ai", "erp/ai");
    }

}
