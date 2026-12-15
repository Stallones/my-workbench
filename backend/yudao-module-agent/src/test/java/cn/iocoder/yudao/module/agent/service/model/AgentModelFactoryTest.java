package cn.iocoder.yudao.module.agent.service.model;

import cn.iocoder.yudao.module.agent.framework.config.ErpAgentProperties;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.enums.AiModelProviderEnum;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class AgentModelFactoryTest {

    private final AgentModelFactory factory = new AgentModelFactory(
            new ModelCryptoService(new McpServerProperties()), new ErpAgentProperties());

    @Test
    void shouldDisableReasoningForCompactionModelOnly() {
        ErpAiModelConfigDO config = ErpAiModelConfigDO.builder()
                .provider(AiModelProviderEnum.OPENAI_COMPAT.name())
                .modelId("workbuddy/deepseek-v4.1-flash")
                .reasoningEffort("HIGH")
                .temperature(new BigDecimal("0.10"))
                .build();

        GenerateOptions normal = factory.buildGenerateOptions(
                config, 0.10d, AiModelProviderEnum.OPENAI_COMPAT,
                "http://127.0.0.1:3425/v1", null, true);
        GenerateOptions compaction = factory.buildGenerateOptions(
                config, 0.10d, AiModelProviderEnum.OPENAI_COMPAT,
                "http://127.0.0.1:3425/v1", null, false);

        assertEquals("high", normal.getReasoningEffort());
        assertNull(compaction.getReasoningEffort());
        assertFalse(normal.getAdditionalBodyParams().containsKey("thinking"));
    }

    @Test
    void shouldNotEnableDeepSeekThinkingForCompactionModel() {
        ErpAiModelConfigDO config = ErpAiModelConfigDO.builder()
                .provider(AiModelProviderEnum.DEEPSEEK.name())
                .modelId("deepseek-chat")
                .reasoningEffort("HIGH")
                .temperature(new BigDecimal("0.10"))
                .build();

        GenerateOptions normal = factory.buildGenerateOptions(
                config, 0.10d, AiModelProviderEnum.DEEPSEEK,
                "http://127.0.0.1:3425/v1", null, true);
        GenerateOptions compaction = factory.buildGenerateOptions(
                config, 0.10d, AiModelProviderEnum.DEEPSEEK,
                "http://127.0.0.1:3425/v1", null, false);

        assertEquals("high", normal.getReasoningEffort());
        assertEquals(Map.of("type", "enabled"), normal.getAdditionalBodyParams().get("thinking"));
        assertNull(compaction.getReasoningEffort());
        assertFalse(compaction.getAdditionalBodyParams().containsKey("thinking"));
    }

    @Test
    void shouldStripThinkingBlocksFromCompactionModelResponse() {
        Model delegate = new Model() {
            @Override
            public Flux<ChatResponse> stream(
                    List<Msg> messages,
                    List<ToolSchema> tools,
                    GenerateOptions options) {
                return Flux.just(ChatResponse.builder()
                        .id("summary-1")
                        .content(List.of(
                                ThinkingBlock.builder().thinking("内部推理").build(),
                                TextBlock.builder().text("最终摘要").build()))
                        .metadata(Map.of("source", "test"))
                        .finishReason("stop")
                        .build());
            }

            @Override
            public String getModelName() {
                return "stub-reasoning-model";
            }
        };

        AgentModelFactory.TextOnlyModel model = new AgentModelFactory.TextOnlyModel(delegate);
        ChatResponse response = model.stream(
                List.of(), List.of(), GenerateOptions.builder().build()).blockFirst();

        assertNotNull(response);
        assertEquals("summary-1", response.getId());
        assertEquals("stop", response.getFinishReason());
        assertEquals(Map.of("source", "test"), response.getMetadata());
        assertEquals(1, response.getContent().size());
        TextBlock textBlock = assertInstanceOf(TextBlock.class, response.getContent().get(0));
        assertEquals("最终摘要", textBlock.getText());
    }
}
