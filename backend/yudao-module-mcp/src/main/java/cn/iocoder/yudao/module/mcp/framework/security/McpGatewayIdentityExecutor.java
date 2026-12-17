package cn.iocoder.yudao.module.mcp.framework.security;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.MCP_GATEWAY_USER_INVALID;

/**
 * MCP 网关身份解析与安全/审计上下文生命周期单一执行器
 *
 * <p>集中守卫 {@code ai-gateway} 启用状态、非超级管理员红线以及线程级
 * {@link SecurityContextHolder} / {@link McpAuditContext} 的切换与恢复。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class McpGatewayIdentityExecutor {

    private final McpServerProperties mcpServerProperties;
    private final AdminUserService adminUserService;
    private final PermissionService permissionService;
    private final RoleService roleService;

    /**
     * 校验并加载受限网关账号（禁止不存在、停用或持有 super_admin 角色）
     */
    public LoginUser resolveGatewayLoginUser() {
        String username = StrUtil.blankToDefault(mcpServerProperties.getGatewayUsername(), "ai-gateway");
        AdminUserDO gatewayUser = adminUserService.getUserByUsername(username);
        if (gatewayUser == null || !CommonStatusEnum.isEnable(gatewayUser.getStatus())) {
            throw exception(MCP_GATEWAY_USER_INVALID, username);
        }
        Set<Long> roleIds = permissionService.getUserRoleIdListByUserIdFromCache(gatewayUser.getId());
        if (roleService.hasAnySuperAdmin(roleIds)) {
            log.error("[McpAuth][安全阻断：网关账号({}) 违规持有 super_admin 角色]", username);
            throw exception(MCP_GATEWAY_USER_INVALID, username);
        }

        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_NICKNAME,
                StrUtil.blankToDefault(gatewayUser.getNickname(), gatewayUser.getUsername()));
        if (gatewayUser.getDeptId() != null) {
            info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(gatewayUser.getDeptId()));
        }
        return new LoginUser()
                .setId(gatewayUser.getId())
                .setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(info);
    }

    public <T> T executeAsGateway(Supplier<T> action) {
        return executeAsGateway(null, null, action);
    }

    /**
     * 在当前线程临时切换为受限网关身份与审计上下文，并在 finally 严格恢复/清理
     */
    public <T> T executeAsGateway(String traceId, Long defaultProjectId, Supplier<T> action) {
        LoginUser gatewayLoginUser = resolveGatewayLoginUser();
        SecurityContext previousContext = SecurityContextHolder.getContext();
        try {
            SecurityContext gatewayContext = SecurityContextHolder.createEmptyContext();
            gatewayContext.setAuthentication(
                    new UsernamePasswordAuthenticationToken(gatewayLoginUser, null, Collections.emptyList()));
            SecurityContextHolder.setContext(gatewayContext);
            McpAuditContext.clear();
            if (StrUtil.isNotBlank(traceId)) {
                McpAuditContext.setTraceId(traceId);
            }
            if (defaultProjectId != null) {
                McpAuditContext.setProjectId(defaultProjectId);
            }
            return action.get();
        } finally {
            McpAuditContext.clear();
            if (previousContext != null && previousContext.getAuthentication() != null) {
                SecurityContextHolder.setContext(previousContext);
            } else {
                SecurityContextHolder.clearContext();
            }
        }
    }

}
