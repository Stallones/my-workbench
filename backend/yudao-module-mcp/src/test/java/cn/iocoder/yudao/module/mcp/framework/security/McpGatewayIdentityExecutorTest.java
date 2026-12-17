package cn.iocoder.yudao.module.mcp.framework.security;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpGatewayIdentityExecutorTest {

    @Mock
    private AdminUserService adminUserService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;

    private McpGatewayIdentityExecutor executor;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        McpAuditContext.clear();
        McpServerProperties props = new McpServerProperties();
        props.setGatewayUsername("ai-gateway");
        executor = new McpGatewayIdentityExecutor(props, adminUserService, permissionService, roleService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        McpAuditContext.clear();
    }

    @Test
    void resolveGatewayLoginUser_rejectsMissingDisabledAndSuperAdmin() {
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(null);
        assertThatThrownBy(executor::resolveGatewayLoginUser)
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_GATEWAY_USER_INVALID.getCode());

        AdminUserDO disabled = AdminUserDO.builder()
                .id(31700L).username("ai-gateway").status(CommonStatusEnum.DISABLE.getStatus()).build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(disabled);
        assertThatThrownBy(executor::resolveGatewayLoginUser)
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_GATEWAY_USER_INVALID.getCode());

        AdminUserDO superUser = AdminUserDO.builder()
                .id(31700L).username("ai-gateway").status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(superUser);
        when(permissionService.getUserRoleIdListByUserIdFromCache(31700L)).thenReturn(Set.of(1L));
        when(roleService.hasAnySuperAdmin(Set.of(1L))).thenReturn(true);
        assertThatThrownBy(executor::resolveGatewayLoginUser)
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_GATEWAY_USER_INVALID.getCode());
    }

    @Test
    void executeAsGateway_setsContextsAndRestoresOrClearsOnSuccessAndException() {
        AdminUserDO gatewayUser = AdminUserDO.builder()
                .id(31700L).username("ai-gateway").nickname("AI网关").deptId(10L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(gatewayUser);
        when(permissionService.getUserRoleIdListByUserIdFromCache(31700L)).thenReturn(Set.of(317L));
        when(roleService.hasAnySuperAdmin(Set.of(317L))).thenReturn(false);

        // Case 1: Existing outer user must be restored and audit context cleared
        LoginUser outer = new LoginUser().setId(1L).setUserType(1);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(outer, null, Collections.emptyList()));
        AtomicLong insideUserId = new AtomicLong();
        AtomicReference<String> insideTraceId = new AtomicReference<>();

        String result = executor.executeAsGateway("trace-1", 42L, () -> {
            LoginUser current = (LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            insideUserId.set(current.getId());
            insideTraceId.set(McpAuditContext.getTraceId());
            return "ok";
        });

        assertThat(result).isEqualTo("ok");
        assertThat(insideUserId.get()).isEqualTo(31700L);
        assertThat(insideTraceId.get()).isEqualTo("trace-1");
        assertThat(((LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).getId())
                .isEqualTo(1L);
        assertThat(McpAuditContext.getTraceId()).isNull();
        assertThat(McpAuditContext.get().getProjectId()).isNull();

        // Case 2: No prior auth + action throws -> SecurityContext and McpAuditContext must both be empty
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> executor.executeAsGateway("trace-err", 99L, () -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(McpAuditContext.getTraceId()).isNull();
        assertThat(McpAuditContext.get().getProjectId()).isNull();
    }

}
