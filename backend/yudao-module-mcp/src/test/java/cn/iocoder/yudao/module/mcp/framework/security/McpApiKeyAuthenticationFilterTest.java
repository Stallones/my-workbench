package cn.iocoder.yudao.module.mcp.framework.security;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpApiKeyAuthenticationFilterTest {

    @Mock
    private AdminUserService adminUserService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;

    private McpServerProperties properties;
    private McpApiKeyAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        properties = new McpServerProperties();
        properties.setEnabled(true);
        properties.setApiKey("mcp-secret-key-2026");
        properties.setGatewayUsername("ai-gateway");
        properties.setAllowedClientIps(List.of("127.0.0.1", "0:0:0:0:0:0:0:1", "::1"));
        filter = new McpApiKeyAuthenticationFilter(
                properties,
                new McpGatewayIdentityExecutor(properties, adminUserService, permissionService, roleService));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void nonWhitelistIp_returns403EvenWithSpoofedXForwardedFor() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/mcp");
        req.setRemoteAddr("192.168.1.99");
        req.addHeader("X-Forwarded-For", "127.0.0.1");
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer mcp-secret-key-2026");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, resp, chain);

        assertThat(resp.getStatus()).isEqualTo(403);
        assertThat(resp.getContentAsString()).contains("1031122001");
        assertThat(SecurityFrameworkUtils.getLoginUser()).isNull();
    }

    @Test
    void wrongBearerKey_returns401() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/mcp");
        req.setRemoteAddr("127.0.0.1");
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer wrong-key");
        MockHttpServletResponse resp = new MockHttpServletResponse();

        filter.doFilter(req, resp, new MockFilterChain());

        assertThat(resp.getStatus()).isEqualTo(401);
        assertThat(resp.getContentAsString()).contains("1031122002");
        assertThat(SecurityFrameworkUtils.getLoginUser()).isNull();
    }

    @Test
    void superAdminRoleOnGatewayUser_returns403() throws Exception {
        AdminUserDO user = AdminUserDO.builder()
                .id(888L).username("ai-gateway").status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserIdFromCache(888L)).thenReturn(Set.of(1L));
        when(roleService.hasAnySuperAdmin(Set.of(1L))).thenReturn(true);

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/mcp");
        req.setRemoteAddr("127.0.0.1");
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer mcp-secret-key-2026");
        MockHttpServletResponse resp = new MockHttpServletResponse();

        filter.doFilter(req, resp, new MockFilterChain());

        assertThat(resp.getStatus()).isEqualTo(403);
        assertThat(resp.getContentAsString()).contains("1031122003");
        assertThat(SecurityFrameworkUtils.getLoginUser()).isNull();
    }

    @Test
    void validLoopbackAndKeyAndNonSuperAdminUser_injectsLoginUser() throws Exception {
        AdminUserDO user = AdminUserDO.builder()
                .id(31700L).username("ai-gateway").nickname("AI 网关").deptId(100L)
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserIdFromCache(31700L)).thenReturn(Set.of(317L));
        when(roleService.hasAnySuperAdmin(Set.of(317L))).thenReturn(false);

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/mcp");
        req.setRemoteAddr("::1");
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer mcp-secret-key-2026");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, resp, chain);

        assertThat(resp.getStatus()).isEqualTo(200);
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        assertThat(loginUser).isNotNull();
        assertThat(loginUser.getId()).isEqualTo(31700L);
        assertThat(loginUser.getUserType()).isEqualTo(UserTypeEnum.ADMIN.getValue());
        assertThat(SecurityFrameworkUtils.getLoginUserNickname()).isEqualTo("AI 网关");
        assertThat(chain.getRequest()).isSameAs(req);
    }

    @Test
    void cidrWhitelist_matchesGatewaySubnetAndRejectsOutsideSubnet() throws Exception {
        properties.setAllowedClientIps(List.of("127.0.0.1", "172.29.0.0/24"));
        AdminUserDO user = AdminUserDO.builder()
                .id(31700L).username("ai-gateway").nickname("AI 网关")
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserIdFromCache(31700L)).thenReturn(Set.of(317L));
        when(roleService.hasAnySuperAdmin(Set.of(317L))).thenReturn(false);

        MockHttpServletRequest allowedReq = new MockHttpServletRequest("POST", "/mcp");
        allowedReq.setRemoteAddr("172.29.0.4");
        allowedReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer mcp-secret-key-2026");
        MockHttpServletResponse allowedResp = new MockHttpServletResponse();

        filter.doFilter(allowedReq, allowedResp, new MockFilterChain());
        assertThat(allowedResp.getStatus()).isEqualTo(200);
        assertThat(SecurityFrameworkUtils.getLoginUser()).isNotNull();

        SecurityContextHolder.clearContext();

        MockHttpServletRequest deniedReq = new MockHttpServletRequest("POST", "/mcp");
        deniedReq.setRemoteAddr("172.30.0.4");
        deniedReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer mcp-secret-key-2026");
        MockHttpServletResponse deniedResp = new MockHttpServletResponse();

        filter.doFilter(deniedReq, deniedResp, new MockFilterChain());
        assertThat(deniedResp.getStatus()).isEqualTo(403);
        assertThat(SecurityFrameworkUtils.getLoginUser()).isNull();
    }

    @Test
    void asyncDispatch_stillAuthenticatesAndInjectsLoginUser() throws Exception {
        AdminUserDO user = AdminUserDO.builder()
                .id(31700L).username("ai-gateway").nickname("AI 网关")
                .status(CommonStatusEnum.ENABLE.getStatus()).build();
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserIdFromCache(31700L)).thenReturn(Set.of(317L));
        when(roleService.hasAnySuperAdmin(Set.of(317L))).thenReturn(false);

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/mcp");
        req.setDispatcherType(DispatcherType.ASYNC);
        req.setRemoteAddr("127.0.0.1");
        req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer mcp-secret-key-2026");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, resp, chain);

        assertThat(resp.getStatus()).isEqualTo(200);
        assertThat(SecurityFrameworkUtils.getLoginUser()).isNotNull();
        assertThat(SecurityFrameworkUtils.getLoginUser().getId()).isEqualTo(31700L);
        assertThat(chain.getRequest()).isSameAs(req);
    }

}
