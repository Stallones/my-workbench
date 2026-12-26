package cn.iocoder.yudao.module.mcp.tool.gateway.handler;

import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.FinanceQueryTool;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpGatewayPayloadSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpResourceHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * 财务只读查询资源处理器（FINANCE_OVERVIEW / PAYABLE / RECEIVABLE / MEASUREMENT / OVERVIEW_TODO）
 */
@Component
@RequiredArgsConstructor
public class FinanceQueryResourceHandler implements McpResourceHandler {

    private static final Set<String> READABLE = Set.of(
            "FINANCE_OVERVIEW", "PAYABLE", "RECEIVABLE", "MEASUREMENT", "OVERVIEW_TODO");

    private final FinanceQueryTool financeQueryTool;

    @Override
    public Set<String> readableResources() {
        return READABLE;
    }

    @Override
    public McpToolResult query(String resource,
                               Long projectId,
                               Map<String, Object> filters,
                               Integer pageNo,
                               Integer pageSize) {
        return switch (resource) {
            case "FINANCE_OVERVIEW" -> financeQueryTool.erpQueryProjectFinanceOverview(
                    projectId,
                    McpGatewayPayloadSupport.parseFieldsFilter(filters.get("fields")),
                    McpToolSupport.toInteger(filters.get("recentCostLimit")));
            case "PAYABLE" -> financeQueryTool.erpQueryPayablesAndReceivables(
                    projectId,
                    McpToolSupport.toLong(filters.get("supplierId")),
                    "PAYABLE",
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toStr(filters.get("sourceType")),
                    null,
                    null,
                    null,
                    pageNo,
                    pageSize);
            case "RECEIVABLE" -> financeQueryTool.erpQueryPayablesAndReceivables(
                    projectId,
                    null,
                    "RECEIVABLE",
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toStr(filters.get("sourceType")),
                    McpToolSupport.toLong(filters.get("customerId")),
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    pageNo,
                    pageSize);
            case "MEASUREMENT" -> financeQueryTool.erpQueryMeasurements(
                    projectId,
                    McpToolSupport.toLong(filters.get("contractId")),
                    McpToolSupport.toStr(filters.get("periodYm")),
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toStr(filters.get("stage")),
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    pageNo,
                    pageSize);
            case "OVERVIEW_TODO" -> financeQueryTool.erpQueryOverviewTodos(projectId);
            default -> McpToolResult.validationError("未实现的查询资源：" + resource);
        };
    }

}
