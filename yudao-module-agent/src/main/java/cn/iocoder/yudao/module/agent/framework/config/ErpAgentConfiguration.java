package cn.iocoder.yudao.module.agent.framework.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Agent 模块自动配置入口
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ErpAgentProperties.class)
public class ErpAgentConfiguration {
}
