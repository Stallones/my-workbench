package cn.iocoder.yudao.module.mcp.framework.config;

import cn.iocoder.yudao.module.mcp.tool.BatchEngineTool;
import cn.iocoder.yudao.module.mcp.tool.FinanceQueryTool;
import cn.iocoder.yudao.module.mcp.tool.LaborCheckInTool;
import cn.iocoder.yudao.module.mcp.tool.MachineAndEngineeringTool;
import cn.iocoder.yudao.module.mcp.tool.MemoryAndMasterTool;
import cn.iocoder.yudao.module.mcp.tool.OwnerSuppliedTool;
import cn.iocoder.yudao.module.mcp.tool.PurchaseAndStockTool;
import cn.iocoder.yudao.module.mcp.tool.ReimburseTool;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring AI MCP 工具注册配置
 */
@Configuration(proxyBeanMethods = false)
public class McpToolRegistrationConfiguration {

    @Bean
    public ToolCallbackProvider erpMcpToolCallbackProvider(
            MemoryAndMasterTool memoryAndMasterTool,
            LaborCheckInTool laborCheckInTool,
            ReimburseTool reimburseTool,
            PurchaseAndStockTool purchaseAndStockTool,
            OwnerSuppliedTool ownerSuppliedTool,
            MachineAndEngineeringTool machineAndEngineeringTool,
            FinanceQueryTool financeQueryTool,
            BatchEngineTool batchEngineTool) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(
                        memoryAndMasterTool,
                        laborCheckInTool,
                        reimburseTool,
                        purchaseAndStockTool,
                        ownerSuppliedTool,
                        machineAndEngineeringTool,
                        financeQueryTool,
                        batchEngineTool)
                .build();
    }

}
