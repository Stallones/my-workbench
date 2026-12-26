package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.iocoder.yudao.module.mcp.tool.FinanceQueryTool;
import cn.iocoder.yudao.module.mcp.tool.LaborCheckInTool;
import cn.iocoder.yudao.module.mcp.tool.LaborMealTool;
import cn.iocoder.yudao.module.mcp.tool.MachineAndEngineeringTool;
import cn.iocoder.yudao.module.mcp.tool.MemoryAndMasterTool;
import cn.iocoder.yudao.module.mcp.tool.OwnerSuppliedTool;
import cn.iocoder.yudao.module.mcp.tool.PurchaseAndStockTool;
import cn.iocoder.yudao.module.mcp.tool.ReimburseTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.FinanceQueryResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.LaborMealResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.LaborResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.MachineAndEngineeringResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.MemoryAndMasterResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.OwnerSuppliedResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.PurchaseAndStockResourceHandler;
import cn.iocoder.yudao.module.mcp.tool.gateway.handler.ReimburseResourceHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ERP MCP 资源处理器注册表：按资源代码集中管理读写处理器映射，启动期强校验无重复注册。
 */
@Component
public class McpResourceHandlerRegistry {

    private final Map<String, McpResourceHandler> readHandlers;
    private final Map<String, McpResourceHandler> writeHandlers;

    public McpResourceHandlerRegistry(List<McpResourceHandler> handlers) {
        Map<String, McpResourceHandler> readable = new LinkedHashMap<>();
        Map<String, McpResourceHandler> writable = new LinkedHashMap<>();
        if (handlers != null) {
            for (McpResourceHandler handler : handlers) {
                for (String code : handler.readableResources()) {
                    McpResourceHandler previous = readable.putIfAbsent(code, handler);
                    if (previous != null) {
                        throw new IllegalStateException(
                                "Duplicate MCP read handler for resource " + code + ": "
                                        + previous.getClass().getSimpleName() + " vs "
                                        + handler.getClass().getSimpleName());
                    }
                }
                for (String code : handler.writableResources()) {
                    McpResourceHandler previous = writable.putIfAbsent(code, handler);
                    if (previous != null) {
                        throw new IllegalStateException(
                                "Duplicate MCP write handler for resource " + code + ": "
                                        + previous.getClass().getSimpleName() + " vs "
                                        + handler.getClass().getSimpleName());
                    }
                }
            }
        }
        this.readHandlers = Collections.unmodifiableMap(readable);
        this.writeHandlers = Collections.unmodifiableMap(writable);
    }

    public McpResourceHandler findReadHandler(String code) {
        return readHandlers.get(code);
    }

    public McpResourceHandler findWriteHandler(String code) {
        return writeHandlers.get(code);
    }

    public Set<String> getReadableResourceCodes() {
        return readHandlers.keySet();
    }

    public Set<String> getWritableResourceCodes() {
        return writeHandlers.keySet();
    }

    /**
     * 供单元测试与非 Spring 上下文装配默认全量处理器
     */
    public static McpResourceHandlerRegistry defaultRegistry(
            ObjectMapper objectMapper,
            MemoryAndMasterTool memoryAndMasterTool,
            LaborCheckInTool laborCheckInTool,
            LaborMealTool laborMealTool,
            ReimburseTool reimburseTool,
            PurchaseAndStockTool purchaseAndStockTool,
            OwnerSuppliedTool ownerSuppliedTool,
            MachineAndEngineeringTool machineAndEngineeringTool,
            FinanceQueryTool financeQueryTool) {
        return new McpResourceHandlerRegistry(List.of(
                new MemoryAndMasterResourceHandler(memoryAndMasterTool, objectMapper),
                new LaborResourceHandler(laborCheckInTool, objectMapper),
                new LaborMealResourceHandler(laborMealTool, objectMapper),
                new ReimburseResourceHandler(reimburseTool),
                new PurchaseAndStockResourceHandler(purchaseAndStockTool, objectMapper),
                new OwnerSuppliedResourceHandler(ownerSuppliedTool, objectMapper),
                new MachineAndEngineeringResourceHandler(machineAndEngineeringTool, objectMapper),
                new FinanceQueryResourceHandler(financeQueryTool)
        ));
    }

    /**
     * 兼容历史 8 参调用（不含 LaborMealResourceHandler）
     */
    public static McpResourceHandlerRegistry defaultRegistry(
            ObjectMapper objectMapper,
            MemoryAndMasterTool memoryAndMasterTool,
            LaborCheckInTool laborCheckInTool,
            ReimburseTool reimburseTool,
            PurchaseAndStockTool purchaseAndStockTool,
            OwnerSuppliedTool ownerSuppliedTool,
            MachineAndEngineeringTool machineAndEngineeringTool,
            FinanceQueryTool financeQueryTool) {
        return new McpResourceHandlerRegistry(List.of(
                new MemoryAndMasterResourceHandler(memoryAndMasterTool, objectMapper),
                new LaborResourceHandler(laborCheckInTool, objectMapper),
                new ReimburseResourceHandler(reimburseTool),
                new PurchaseAndStockResourceHandler(purchaseAndStockTool, objectMapper),
                new OwnerSuppliedResourceHandler(ownerSuppliedTool, objectMapper),
                new MachineAndEngineeringResourceHandler(machineAndEngineeringTool, objectMapper),
                new FinanceQueryResourceHandler(financeQueryTool)
        ));
    }

}
