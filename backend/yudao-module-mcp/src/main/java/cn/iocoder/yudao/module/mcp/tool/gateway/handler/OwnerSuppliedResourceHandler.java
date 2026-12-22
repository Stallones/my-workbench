package cn.iocoder.yudao.module.mcp.tool.gateway.handler;

import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.OwnerSuppliedTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpGatewayPayloadSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpResourceHandler;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 甲供材资源处理器（OWNER_SUPPLIED_IN / OWNER_RETURN）
 */
@Component
@RequiredArgsConstructor
public class OwnerSuppliedResourceHandler implements McpResourceHandler {

    private static final Set<String> WRITABLE = Set.of("OWNER_SUPPLIED_IN", "OWNER_RETURN");

    private final OwnerSuppliedTool ownerSuppliedTool;
    private final ObjectMapper objectMapper;

    @Override
    public Set<String> writableResources() {
        return WRITABLE;
    }

    @Override
    public List<String> validateDryRun(String resource,
                                       String rowAction,
                                       Long defaultProjectId,
                                       Map<String, Object> row) {
        Object rawItems = row.get("items");
        if (!(rawItems instanceof List<?> list) || list.isEmpty()) {
            return List.of("明细 items 不能为空");
        }
        return List.of();
    }

    @Override
    public McpToolResult write(String resource,
                               String action,
                               Long effectiveProjectId,
                               Map<String, Object> row,
                               String idempotencyKey) {
        if ("OWNER_SUPPLIED_IN".equals(resource)) {
            return ownerSuppliedTool.erpCreateOwnerSuppliedIn(
                    effectiveProjectId,
                    McpToolSupport.toLong(row.get("contractId")),
                    McpToolSupport.toLong(row.get("warehouseId")),
                    McpToolSupport.toLong(row.get("customerId")),
                    McpToolSupport.toStr(row.get("inTime")),
                    McpToolSupport.toStr(row.get("arrivalDate")),
                    McpToolSupport.toStr(row.get("truckNo")),
                    McpGatewayPayloadSupport.convertList(
                            objectMapper,
                            row.get("items"),
                            new TypeReference<List<OwnerSuppliedTool.OwnerSuppliedLineItem>>() {}),
                    McpGatewayPayloadSupport.toStringList(row.get("proofImagePaths")),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
        }
        return ownerSuppliedTool.erpCreateOwnerReturn(
                effectiveProjectId,
                McpToolSupport.toLong(row.get("contractId")),
                McpToolSupport.toLong(row.get("warehouseId")),
                McpToolSupport.toLong(row.get("customerId")),
                McpToolSupport.toStr(row.get("outTime")),
                McpGatewayPayloadSupport.convertList(
                        objectMapper,
                        row.get("items"),
                        new TypeReference<List<OwnerSuppliedTool.OwnerReturnLineItem>>() {}),
                McpGatewayPayloadSupport.toStringList(row.get("proofImagePaths")),
                McpToolSupport.toStr(row.get("remark")),
                idempotencyKey);
    }

}
