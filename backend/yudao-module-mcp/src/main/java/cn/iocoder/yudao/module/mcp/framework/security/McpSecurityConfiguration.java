package cn.iocoder.yudao.module.mcp.framework.security;

import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * MCP 独立安全过滤链配置（仅拦截 /mcp 与 /mcp/**，与 /admin-api/** 的 OAuth2 链路完全隔离）
 */
@Configuration(proxyBeanMethods = false)
public class McpSecurityConfiguration {

    @Bean
    @Order(1)
    public SecurityFilterChain mcpSecurityFilterChain(HttpSecurity http,
                                                      McpServerProperties properties,
                                                      AdminUserService adminUserService,
                                                      PermissionService permissionService,
                                                      RoleService roleService) throws Exception {
        McpApiKeyAuthenticationFilter mcpAuthFilter = new McpApiKeyAuthenticationFilter(
                properties, adminUserService, permissionService, roleService);
        http
                .securityMatcher("/mcp", "/mcp/**")
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(c -> c
                        .authenticationEntryPoint((request, response, authException) ->
                                McpApiKeyAuthenticationFilter.writeError(
                                        response, HttpStatus.UNAUTHORIZED, GlobalErrorCodeConstants.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                McpApiKeyAuthenticationFilter.writeError(
                                        response, HttpStatus.FORBIDDEN, GlobalErrorCodeConstants.FORBIDDEN)))
                .authorizeHttpRequests(c -> c
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(mcpAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

}
