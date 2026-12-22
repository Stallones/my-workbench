package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ERP MCP 资源处理器端口：将统一的 erp_query / erp_write 请求按资源代码分发到各领域 Tool。
 */
public interface McpResourceHandler {

    /**
     * 声明本处理器支持只读查询的资源代码集合
     */
    default Set<String> readableResources() {
        return Set.of();
    }

    /**
     * 声明本处理器支持写入（含 VALIDATE dry-run）的资源代码集合
     */
    default Set<String> writableResources() {
        return Set.of();
    }

    /**
     * 执行只读查询
     */
    default McpToolResult query(String resource,
                                Long projectId,
                                Map<String, Object> filters,
                                Integer pageNo,
                                Integer pageSize) {
        return McpToolResult.validationError("未实现的查询资源：" + resource);
    }

    /**
     * 执行单行 VALIDATE dry-run 业务规则校验，返回错误描述列表
     */
    default List<String> validateDryRun(String resource,
                                        String rowAction,
                                        Long defaultProjectId,
                                        Map<String, Object> row) {
        return List.of();
    }

    /**
     * 执行单行正式写入
     */
    default McpToolResult write(String resource,
                                String action,
                                Long effectiveProjectId,
                                Map<String, Object> row,
                                String idempotencyKey) {
        return McpToolResult.validationError("未实现的写入资源：" + resource);
    }

}
