package cn.iocoder.yudao.module.mcp.framework.security;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.*;

/**
 * MCP 端点 API Key 认证过滤器（仅绑定至独立的 /mcp 安全过滤链，不注册为全局 Servlet Filter）
 */
@Slf4j
@RequiredArgsConstructor
public class McpApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final McpServerProperties properties;
    private final AdminUserService adminUserService;
    private final PermissionService permissionService;
    private final RoleService roleService;

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    @SuppressWarnings("NullableProblems")
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 1. 开关与密钥配置校验
        if (!properties.isEnabled() || StrUtil.isBlank(properties.getApiKey())) {
            writeError(response, HttpStatus.UNAUTHORIZED, MCP_AUTH_DISABLED.getCode(), MCP_AUTH_DISABLED.getMsg());
            return;
        }

        // 2. 来源 IP 白名单校验（使用连接层 remoteAddr，避免伪造 X-Forwarded-For 绕过）
        String remoteIp = normalizeIp(request.getRemoteAddr());
        if (!isIpAllowed(remoteIp, properties.getAllowedClientIps())) {
            log.warn("[McpAuth][拒绝非白名单 IP 访问: {}]", remoteIp);
            writeError(response, HttpStatus.FORBIDDEN, MCP_AUTH_IP_FORBIDDEN.getCode(),
                    StrUtil.format("来源 IP({}) 不在 MCP 白名单内", remoteIp));
            return;
        }

        // 3. Bearer API Key 常量时间比对
        String bearerToken = extractBearerToken(request.getHeader(HttpHeaders.AUTHORIZATION));
        if (StrUtil.isBlank(bearerToken) || !constantTimeEquals(properties.getApiKey(), bearerToken)) {
            writeError(response, HttpStatus.UNAUTHORIZED, MCP_AUTH_KEY_INVALID.getCode(), MCP_AUTH_KEY_INVALID.getMsg());
            return;
        }

        // 4. 加载网关账号并校验启用状态与禁止 super_admin
        String username = properties.getGatewayUsername();
        AdminUserDO gatewayUser = adminUserService.getUserByUsername(username);
        if (gatewayUser == null || !CommonStatusEnum.isEnable(gatewayUser.getStatus())) {
            writeError(response, HttpStatus.FORBIDDEN, MCP_GATEWAY_USER_INVALID.getCode(),
                    StrUtil.format("MCP 网关账号({})不存在或已禁用", username));
            return;
        }
        Set<Long> roleIds = permissionService.getUserRoleIdListByUserIdFromCache(gatewayUser.getId());
        if (roleService.hasAnySuperAdmin(roleIds)) {
            log.error("[McpAuth][安全阻断：网关账号({}) 违规持有 super_admin 角色]", username);
            writeError(response, HttpStatus.FORBIDDEN, MCP_GATEWAY_USER_INVALID.getCode(),
                    StrUtil.format("MCP 网关账号({})违规持有超级管理员角色", username));
            return;
        }

        // 5. 构建 LoginUser 并注入 Spring Security 上下文
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_NICKNAME, StrUtil.blankToDefault(gatewayUser.getNickname(), gatewayUser.getUsername()));
        if (gatewayUser.getDeptId() != null) {
            info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(gatewayUser.getDeptId()));
        }
        LoginUser loginUser = new LoginUser()
                .setId(gatewayUser.getId())
                .setUserType(UserTypeEnum.ADMIN.getValue())
                .setInfo(info);
        SecurityFrameworkUtils.setLoginUser(loginUser, request);

        chain.doFilter(request, response);
    }

    private String extractBearerToken(String authHeader) {
        if (StrUtil.isBlank(authHeader)) {
            return null;
        }
        if (authHeader.length() > BEARER_PREFIX.length()
                && authHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return authHeader.substring(BEARER_PREFIX.length()).trim();
        }
        return null;
    }

    private boolean constantTimeEquals(String expected, String actual) {
        byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = actual.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expectedBytes, actualBytes);
    }

    private boolean isIpAllowed(String remoteIp, List<String> allowedIps) {
        if (StrUtil.isBlank(remoteIp) || CollUtil.isEmpty(allowedIps)) {
            return false;
        }
        InetAddress remoteAddr = parseInetAddress(remoteIp);
        for (String allowed : allowedIps) {
            if (StrUtil.isBlank(allowed)) {
                continue;
            }
            String trimmed = allowed.trim();
            if (trimmed.equals(remoteIp)) {
                return true;
            }
            if (trimmed.contains("/")) {
                if (remoteAddr != null && isInCidr(remoteAddr, trimmed)) {
                    return true;
                }
                continue;
            }
            if (remoteAddr != null) {
                InetAddress allowedAddr = parseInetAddress(trimmed);
                if (allowedAddr != null && remoteAddr.equals(allowedAddr)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isInCidr(InetAddress remoteAddr, String cidr) {
        int slashIdx = cidr.indexOf('/');
        if (slashIdx <= 0 || slashIdx >= cidr.length() - 1 || cidr.indexOf('/', slashIdx + 1) >= 0) {
            return false;
        }
        InetAddress networkAddr = parseInetAddress(cidr.substring(0, slashIdx));
        if (networkAddr == null) {
            return false;
        }
        byte[] remoteBytes = remoteAddr.getAddress();
        byte[] networkBytes = networkAddr.getAddress();
        if (remoteBytes.length != networkBytes.length) {
            return false;
        }
        int prefixLen;
        try {
            prefixLen = Integer.parseInt(cidr.substring(slashIdx + 1).trim());
        } catch (NumberFormatException ignored) {
            return false;
        }
        int maxPrefix = networkBytes.length * 8;
        if (prefixLen < 0 || prefixLen > maxPrefix) {
            return false;
        }
        int fullBytes = prefixLen / 8;
        int remBits = prefixLen % 8;
        for (int i = 0; i < fullBytes; i++) {
            if (remoteBytes[i] != networkBytes[i]) {
                return false;
            }
        }
        if (remBits > 0) {
            int mask = 0xFF << (8 - remBits);
            return (remoteBytes[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
        }
        return true;
    }

    private String normalizeIp(String ip) {
        if (StrUtil.isBlank(ip)) {
            return "";
        }
        String trimmed = ip.trim();
        int zoneIdx = trimmed.indexOf('%');
        return zoneIdx > 0 ? trimmed.substring(0, zoneIdx) : trimmed;
    }

    private InetAddress parseInetAddress(String ip) {
        try {
            return InetAddress.getByName(normalizeIp(ip));
        } catch (Exception ignored) {
            return null;
        }
    }

    static void writeError(HttpServletResponse response, HttpStatus status, int code, String message) throws IOException {
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(JsonUtils.toJsonString(CommonResult.error(code, message)));
    }

    static void writeError(HttpServletResponse response, HttpStatus status, ErrorCode errorCode) throws IOException {
        writeError(response, status, errorCode.getCode(), errorCode.getMsg());
    }

}
