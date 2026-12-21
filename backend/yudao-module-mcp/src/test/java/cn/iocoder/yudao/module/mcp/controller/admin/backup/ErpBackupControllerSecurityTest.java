package cn.iocoder.yudao.module.mcp.controller.admin.backup;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class ErpBackupControllerSecurityTest {

    @Test
    void controller_hasExactRequestMappingPermissionsAndNoRestoreOrImportEndpoint() {
        RequestMapping baseMapping = ErpBackupController.class.getAnnotation(RequestMapping.class);
        assertThat(baseMapping).isNotNull();
        assertThat(baseMapping.value()).containsExactly("/erp/ai/backup");

        Map<String, String> expectedPermissions = new LinkedHashMap<>();
        expectedPermissions.put("GET /status", "@ss.hasPermission('erp:backup:query')");
        expectedPermissions.put("GET /drives", "@ss.hasPermission('erp:backup:query')");
        expectedPermissions.put("PUT /config", "@ss.hasPermission('erp:backup:config')");
        expectedPermissions.put("POST /run", "@ss.hasPermission('erp:backup:run')");
        expectedPermissions.put("POST /refresh-dev", "@ss.hasPermission('erp:backup:refresh-dev')");
        expectedPermissions.put("GET /runs", "@ss.hasPermission('erp:backup:query')");
        expectedPermissions.put("GET /runs/{runId}", "@ss.hasPermission('erp:backup:query')");
        expectedPermissions.put("POST /verify", "@ss.hasPermission('erp:backup:query')");

        Map<String, String> actualPermissions = new LinkedHashMap<>();
        for (Method method : ErpBackupController.class.getDeclaredMethods()) {
            String route = resolveRoute(method);
            if (route == null) {
                continue;
            }
            assertThat(method.getName().toLowerCase())
                    .doesNotContain("restore")
                    .doesNotContain("import");
            assertThat(route.toLowerCase())
                    .doesNotContain("restore")
                    .doesNotContain("import");

            PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
            assertThat(preAuthorize)
                    .as("Method %s (%s) must declare @PreAuthorize", method.getName(), route)
                    .isNotNull();
            actualPermissions.put(route, preAuthorize.value());
        }

        assertThat(actualPermissions).containsExactlyInAnyOrderEntriesOf(expectedPermissions);
    }

    @Test
    void flywayV75_grantsMenusOnlyToSuperAdminRole1() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Path migrationPath = repoRoot.resolve("backend/yudao-server/src/main/resources/db/migration/V75__erp_backup_menu.sql");
        assertThat(migrationPath).exists();
        String sql = Files.readString(migrationPath, StandardCharsets.UTF_8);

        assertThat(sql)
                .contains("(31704, '数据备份', 'erp:backup:query', 2, 4, 31700, 'backup', 'ep:cloudy'")
                .contains("'erp/ai/backup/index', 'ErpAiBackup'")
                .contains("(31750, '备份查询', 'erp:backup:query', 3, 1, 31704")
                .contains("(31751, '备份配置', 'erp:backup:config', 3, 2, 31704")
                .contains("(31752, '触发备份', 'erp:backup:run', 3, 3, 31704")
                .contains("(31753, '刷新开发库', 'erp:backup:refresh-dev', 3, 4, 31704")
                .contains("ON CONFLICT (id) DO UPDATE")
                .contains("COALESCE((SELECT MAX(id) FROM system_menu), 31753)");

        String grantSql = stripSqlComments(sql);
        Matcher roleValuesMatcher = Pattern.compile("FROM\\s*\\(\\s*VALUES\\s*([^)]+(?:\\([^)]*\\)[^)]*)*)\\)\\s*AS\\s*r",
                Pattern.CASE_INSENSITIVE).matcher(grantSql);
        assertThat(roleValuesMatcher.find()).isTrue();
        String roleValues = roleValuesMatcher.group(1);
        assertThat(roleValues).contains("1::bigint");
        assertThat(roleValues).doesNotContain("300");

        assertThat(grantSql.toLowerCase()).doesNotContain("ai_operator");
        assertThat(grantSql).doesNotContain("300::bigint");
    }

    private static String resolveRoute(Method method) {
        GetMapping get = method.getAnnotation(GetMapping.class);
        if (get != null) {
            return "GET " + firstPath(get.value(), get.path());
        }
        PostMapping post = method.getAnnotation(PostMapping.class);
        if (post != null) {
            return "POST " + firstPath(post.value(), post.path());
        }
        PutMapping put = method.getAnnotation(PutMapping.class);
        if (put != null) {
            return "PUT " + firstPath(put.value(), put.path());
        }
        return null;
    }

    private static String firstPath(String[] values, String[] paths) {
        if (values.length > 0) {
            return values[0];
        }
        if (paths.length > 0) {
            return paths[0];
        }
        return Arrays.toString(values);
    }

    private static String stripSqlComments(String sql) {
        return sql.replaceAll("--[^\\r\\n]*", "");
    }

    private static Path resolveRepoRoot() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("AGENTS.md"))
                    && Files.exists(current.resolve("backend/yudao-server/src/main/resources/db/migration"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Could not resolve repository root from " + System.getProperty("user.dir"));
    }

}
