package cn.iocoder.yudao.module.mcp.framework.config;

import cn.iocoder.yudao.module.mcp.framework.support.McpIsoJsonSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.List;

/**
 * Spring AI MCP 工具注册配置（收敛为 erp_schema / erp_query / erp_write 三个统一工具，
 * 并清理 JsonNode 参数的 JSON Schema，使 /mcp 端点统一声明 object/array/string anyOf 契约）
 */
@Configuration(proxyBeanMethods = false)
public class McpToolRegistrationConfiguration {

    @Bean
    public ToolCallbackProvider erpMcpToolCallbackProvider(ErpGatewayTool erpGatewayTool) {
        ToolCallbackProvider delegate = MethodToolCallbackProvider.builder()
                .toolObjects(erpGatewayTool)
                .build();
        ToolCallback[] decorated = Arrays.stream(delegate.getToolCallbacks())
                .map(McpToolRegistrationConfiguration::decorateSchema)
                .toArray(ToolCallback[]::new);
        return () -> decorated;
    }

    private static ToolCallback decorateSchema(ToolCallback delegate) {
        ToolDefinition originalDef = delegate.getToolDefinition();
        if (originalDef == null || originalDef.inputSchema() == null) {
            return delegate;
        }
        String patchedSchema = patchInputSchema(originalDef.name(), originalDef.inputSchema());
        ToolDefinition patchedDef = DefaultToolDefinition.builder()
                .name(originalDef.name())
                .description(originalDef.description())
                .inputSchema(patchedSchema)
                .build();
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return patchedDef;
            }

            @Override
            public ToolMetadata getToolMetadata() {
                return delegate.getToolMetadata();
            }

            @Override
            public String call(String toolInput) {
                return delegate.call(toolInput);
            }

            @Override
            public String call(String toolInput, ToolContext toolContext) {
                return delegate.call(toolInput, toolContext);
            }
        };
    }

    private static String patchInputSchema(String toolName, String rawSchema) {
        try {
            ObjectMapper mapper = McpIsoJsonSupport.getMapper();
            JsonNode root = mapper.readTree(rawSchema);
            if (!(root instanceof ObjectNode obj) || !(obj.get("properties") instanceof ObjectNode props)) {
                return rawSchema;
            }
            if ("erp_query".equals(toolName) && props.get("filtersJson") instanceof ObjectNode filtersNode) {
                filtersNode.remove("properties");
                filtersNode.remove("type");
                filtersNode.remove("additionalProperties");
                ArrayNode anyOf = mapper.createArrayNode();
                anyOf.add(mapper.createObjectNode().put("type", "object"));
                anyOf.add(mapper.createObjectNode().put("type", "string"));
                filtersNode.set("anyOf", anyOf);
            } else if ("erp_write".equals(toolName) && props.get("recordsJson") instanceof ObjectNode recordsNode) {
                recordsNode.remove("properties");
                recordsNode.remove("type");
                recordsNode.remove("additionalProperties");
                ArrayNode anyOf = mapper.createArrayNode();
                anyOf.add(mapper.createObjectNode().put("type", "object"));
                ObjectNode arr = mapper.createObjectNode().put("type", "array");
                arr.set("items", mapper.createObjectNode().put("type", "object"));
                anyOf.add(arr);
                anyOf.add(mapper.createObjectNode().put("type", "string"));
                recordsNode.set("anyOf", anyOf);
            }
            return mapper.writeValueAsString(obj);
        } catch (Exception ignored) {
            return rawSchema;
        }
    }

}
