package cn.iocoder.yudao.module.mcp.tool.gateway.handler;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.MemoryAndMasterTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpGatewayPayloadSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpResourceHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 项目记忆与主数据资源处理器（MEMORY / PROJECT / PRICING_ITEM / WAREHOUSE / WORK_TYPE / WORKER / TEAM / SUPPLIER / CATALOG / MACHINE）
 */
@Component
@RequiredArgsConstructor
public class MemoryAndMasterResourceHandler implements McpResourceHandler {

    private static final Set<String> READABLE = Set.of(
            "MEMORY", "PROJECT", "PRICING_ITEM", "WAREHOUSE", "WORK_TYPE",
            "WORKER", "TEAM", "SUPPLIER", "CATALOG", "MACHINE");
    private static final Set<String> WRITABLE = Set.of(
            "MEMORY", "WORKER", "TEAM", "SUPPLIER", "CATALOG", "MACHINE");

    private final MemoryAndMasterTool memoryAndMasterTool;
    private final ObjectMapper objectMapper;

    @Override
    public Set<String> readableResources() {
        return READABLE;
    }

    @Override
    public Set<String> writableResources() {
        return WRITABLE;
    }

    @Override
    public McpToolResult query(String resource,
                               Long projectId,
                               Map<String, Object> filters,
                               Integer pageNo,
                               Integer pageSize) {
        if ("MEMORY".equals(resource)) {
            String scope = StrUtil.trimToNull(McpToolSupport.toStr(filters.get("scope")));
            if (scope == null && projectId != null) {
                scope = "project-" + projectId;
            }
            return memoryAndMasterTool.erpMemoryRead(scope);
        }
        return memoryAndMasterTool.erpSearchEntities(resource, filters, projectId, pageNo, pageSize);
    }

    @Override
    public List<String> validateDryRun(String resource,
                                       String rowAction,
                                       Long defaultProjectId,
                                       Map<String, Object> row) {
        List<String> errors = new ArrayList<>();
        if ("MACHINE".equals(resource) && "CREATE".equals(rowAction)) {
            // ownershipType / supplierId 仅允许在 CREATE 传入；UPDATE 保留机械原归属，不重复校验
            String ownershipType = StrUtil.blankToDefault(McpToolSupport.toStr(row.get("ownershipType")), "LEASED")
                    .trim().toUpperCase(Locale.ROOT);
            Long supId = McpToolSupport.toLong(row.get("supplierId"));
            if ("LEASED".equals(ownershipType) && supId == null) {
                errors.add("外租机械（ownershipType=LEASED）必须提供出租供应商 supplierId");
            } else if ("OWNED".equals(ownershipType) && supId != null) {
                errors.add("自有机械（ownershipType=OWNED）不允许指定供应商 supplierId");
            }
        }
        return errors;
    }

    @Override
    public McpToolResult write(String resource,
                               String action,
                               Long effectiveProjectId,
                               Map<String, Object> row,
                               String idempotencyKey) {
        if ("MEMORY".equals(resource)) {
            String scope = StrUtil.trimToNull(McpToolSupport.toStr(row.get("scope")));
            if (scope == null && effectiveProjectId != null) {
                scope = "project-" + effectiveProjectId;
            }
            return memoryAndMasterTool.erpMemoryUpsert(
                    scope,
                    McpToolSupport.toInteger(row.get("section")),
                    McpToolSupport.toStr(row.get("key")),
                    McpToolSupport.toStr(row.get("type")),
                    McpToolSupport.toStr(row.get("targetId")),
                    McpToolSupport.toStr(row.get("standardName")),
                    McpToolSupport.toStr(row.get("note")));
        }
        String name = McpToolSupport.toStr(row.get("name"));
        String code = McpToolSupport.toStr(row.get("code"));
        Map<String, Object> extra = new LinkedHashMap<>(row);
        extra.remove("name");
        extra.remove("code");
        extra.remove("status");
        if ("CREATE".equals(action)) {
            extra.remove("id");
        }
        if ("TEAM".equals(resource) && extra.get("projectId") == null && effectiveProjectId != null) {
            extra.put("projectId", effectiveProjectId);
        }
        String extraJson = McpGatewayPayloadSupport.writeJsonSafe(objectMapper, extra);
        return memoryAndMasterTool.erpUpsertMasterData(resource, name, code, extraJson, idempotencyKey);
    }

}
