package cn.iocoder.yudao.module.mcp.tool.gateway.handler;

import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.LaborCheckInTool;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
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
 * 劳务考勤资源处理器（CHECKIN_CANDIDATE / WORK_LOG）
 */
@Component
@RequiredArgsConstructor
public class LaborResourceHandler implements McpResourceHandler {

    private static final Set<String> READABLE = Set.of("CHECKIN_CANDIDATE", "WORK_LOG");
    private static final Set<String> WRITABLE = Set.of("WORK_LOG");

    private final LaborCheckInTool laborCheckInTool;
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
        if ("CHECKIN_CANDIDATE".equals(resource)) {
            return laborCheckInTool.erpGetCheckinCandidates(
                    projectId,
                    McpToolSupport.toStr(filters.get("workDate")),
                    pageNo,
                    pageSize);
        }
        return laborCheckInTool.erpQueryWorkLogs(
                projectId,
                McpToolSupport.toStr(filters.get("startDate")),
                McpToolSupport.toStr(filters.get("endDate")),
                McpToolSupport.toLong(filters.get("workerId")),
                McpToolSupport.toInteger(filters.get("status")),
                pageNo,
                pageSize);
    }

    @Override
    public List<String> validateDryRun(String resource,
                                       String rowAction,
                                       Long defaultProjectId,
                                       Map<String, Object> row) {
        if (defaultProjectId == null && McpToolSupport.toLong(row.get("projectId")) == null) {
            return List.of("记工单需要提供 projectId");
        }
        return List.of();
    }

    @Override
    public McpToolResult write(String resource,
                               String action,
                               Long effectiveProjectId,
                               Map<String, Object> row,
                               String idempotencyKey) {
        return laborCheckInTool.erpSubmitDailyCheckin(
                effectiveProjectId,
                McpToolSupport.toStr(row.get("workDate")),
                McpGatewayPayloadSupport.toStringList(row.get("absentNames")),
                McpGatewayPayloadSupport.convertList(
                        objectMapper,
                        row.get("overrides"),
                        new TypeReference<List<LaborCheckInTool.CheckInOverride>>() {}),
                McpToolSupport.toStr(row.get("weather")),
                McpToolSupport.toStr(row.get("remark")),
                McpGatewayPayloadSupport.toStringList(row.get("photoPaths")),
                idempotencyKey);
    }

}
