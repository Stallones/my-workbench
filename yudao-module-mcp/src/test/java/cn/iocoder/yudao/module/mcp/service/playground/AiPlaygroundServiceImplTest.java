package cn.iocoder.yudao.module.mcp.service.playground;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.controller.admin.playground.vo.AiPlaygroundChatRespVO;
import cn.iocoder.yudao.module.mcp.controller.admin.playground.vo.AiPlaygroundMenuRespVO;
import cn.iocoder.yudao.module.mcp.dal.dataobject.model.ErpAiModelConfigDO;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.ModelCryptoService;
import cn.iocoder.yudao.module.mcp.service.model.ErpAiModelConfigService;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiPlaygroundServiceImplTest {

    @TempDir
    Path tempDir;

    @Mock
    private ErpAiModelConfigService modelConfigService;
    @Mock
    private ModelCryptoService modelCryptoService;
    @Mock
    private ToolCallbackProvider toolCallbackProvider;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;
    @Mock
    private FileService fileService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private McpServerProperties properties;
    private Queue<AiPlaygroundServiceImpl.ProviderTurnResponse> scriptedResponses;
    private List<String> capturedToolInputs;
    private AiPlaygroundServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new McpServerProperties();
        properties.setGatewayUsername("ai-gateway");
        properties.setPlaygroundMediaDir(tempDir.resolve("playground-media").toString());

        scriptedResponses = new ArrayDeque<>();
        capturedToolInputs = new ArrayList<>();

        service = new AiPlaygroundServiceImpl(
                modelConfigService,
                modelCryptoService,
                toolCallbackProvider,
                properties,
                adminUserService,
                permissionService,
                roleService,
                fileService,
                objectMapper
        ) {
            @Override
            protected ProviderTurnResponse invokeChatProvider(
                    ErpAiModelConfigDO config,
                    String apiKey,
                    List<Map<String, Object>> messages,
                    List<Map<String, Object>> openAiTools,
                    String primaryFilename) {
                assertThat(scriptedResponses).isNotEmpty();
                return scriptedResponses.poll();
            }
        };

        lenient().when(modelCryptoService.decrypt("enc")).thenReturn("fake-key");
    }

    @Test
    void getMenuInfo_reportsReadyAndUnconfiguredStates() {
        ToolCallback cb = mockTool("erp_memory_read", "{\"status\":\"OK\"}");
        when(toolCallbackProvider.getToolCallbacks()).thenReturn(new ToolCallback[]{cb});

        ErpAiModelConfigDO cfg = ErpAiModelConfigDO.builder()
                .id(1L).name("Fake默认模型").provider("OPENAI_COMPAT").modelId("fake-v1").status(0).isDefault(true).build();
        when(modelConfigService.getActiveDefaultModelConfig()).thenReturn(cfg);

        AiPlaygroundMenuRespVO readyMenu = service.getMenuInfo();
        assertThat(readyMenu.getModelReady()).isTrue();
        assertThat(readyMenu.getActiveModelName()).isEqualTo("Fake默认模型");
        assertThat(readyMenu.getCommands()).hasSize(10);
        assertThat(readyMenu.getImageFlows()).hasSize(6);
        assertThat(readyMenu.getRegisteredTools()).containsExactly("erp_memory_read");

        when(modelConfigService.getActiveDefaultModelConfig())
                .thenThrow(exception(McpErrorCodeConstants.AI_VISION_MODEL_NOT_CONFIGURED));
        AiPlaygroundMenuRespVO emptyMenu = service.getMenuInfo();
        assertThat(emptyMenu.getModelReady()).isFalse();
        assertThat(emptyMenu.getActiveModelName()).isNull();
    }

    @Test
    void chat_executesToolCallLoopStagesImagesAndHandlesForbiddenGracefully() throws Exception {
        ErpAiModelConfigDO cfg = ErpAiModelConfigDO.builder()
                .id(1L).name("Fake模型").provider("OPENAI_COMPAT").modelId("fake-v1").apiKeyEncrypted("enc").build();
        when(modelConfigService.getActiveDefaultModelConfig()).thenReturn(cfg);

        AdminUserDO gatewayUser = new AdminUserDO();
        gatewayUser.setId(31700L);
        gatewayUser.setUsername("ai-gateway");
        gatewayUser.setNickname("AI网关");
        gatewayUser.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(gatewayUser);
        when(permissionService.getUserRoleIdListByUserIdFromCache(31700L)).thenReturn(Set.of(317L));
        when(roleService.hasAnySuperAdmin(Set.of(317L))).thenReturn(false);

        when(fileService.createFile(any(), eq("purchase_ok.png"), eq("ai-playground"), eq("image/png")))
                .thenReturn("http://127.0.0.1:48080/files/purchase_ok.png");

        ToolCallback okTool = mockTool("erp_prepare_purchase_and_in",
                "{\"status\":\"NEED_CONFIRM\",\"summary\":\"共2行，合计1850.00元\",\"confirmToken\":\"tk_1\",\"bizRef\":{\"bizType\":\"PURCHASE_IN\",\"bizId\":99,\"bizNo\":\"CGRK001\"}}");
        ToolCallback deniedTool = mock(ToolCallback.class);
        ToolDefinition deniedDef = ToolDefinition.builder()
                .name("erp_batch_preview").description("batch").inputSchema("{\"type\":\"object\"}").build();
        when(deniedTool.getToolDefinition()).thenReturn(deniedDef);
        when(deniedTool.call(any())).thenThrow(new RuntimeException(new AccessDeniedException("403 forbidden")));
        when(toolCallbackProvider.getToolCallbacks()).thenReturn(new ToolCallback[]{okTool, deniedTool});

        // Round 1 -> erp_prepare_purchase_and_in; Round 2 -> erp_batch_preview (denied); Round 3 -> final reply
        scriptedResponses.add(new AiPlaygroundServiceImpl.ProviderTurnResponse(null, List.of(Map.of(
                "id", "call_1", "type", "function",
                "function", Map.of("name", "erp_prepare_purchase_and_in", "arguments", "{\"projectId\":2}")
        ))));
        scriptedResponses.add(new AiPlaygroundServiceImpl.ProviderTurnResponse(null, List.of(Map.of(
                "id", "call_2", "type", "function",
                "function", Map.of("name", "erp_batch_preview", "arguments", "{\"operationType\":\"FIN_PAYMENT_CREATE\"}")
        ))));
        scriptedResponses.add(new AiPlaygroundServiceImpl.ProviderTurnResponse("已核算完成，且财务越权操作已被拦截。", Collections.emptyList()));

        // Outer admin auth must remain intact after gateway tool swap
        LoginUser adminUser = new LoginUser().setId(1L).setUserType(1);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(adminUser, null, Collections.emptyList()));
        try {
            MockMultipartFile img = new MockMultipartFile("files", "purchase_ok.png", "image/png", new byte[]{1, 2, 3});
            AiPlaygroundChatRespVO resp = service.chat("采购入库", List.of(img), null, 2L);

            assertThat(resp.getReply()).contains("财务越权操作已被拦截");
            assertThat(resp.getUploadedImages()).hasSize(1);
            Path stagedPath = Path.of(resp.getUploadedImages().get(0).getLocalPath());
            assertThat(stagedPath.getFileName().toString()).isEqualTo("purchase_ok.png");
            assertThat(Files.exists(stagedPath)).isTrue();

            assertThat(resp.getToolTraces()).hasSize(2);
            assertThat(resp.getToolTraces().get(0).getToolName()).isEqualTo("erp_prepare_purchase_and_in");
            assertThat(resp.getToolTraces().get(0).getStatus()).isEqualTo("NEED_CONFIRM");
            assertThat(resp.getToolTraces().get(0).getBizNo()).isEqualTo("CGRK001");
            assertThat(resp.getToolTraces().get(1).getToolName()).isEqualTo("erp_batch_preview");
            assertThat(resp.getToolTraces().get(1).getStatus()).isEqualTo("FORBIDDEN");

            assertThat(capturedToolInputs).containsExactly("{\"projectId\":2}");
            assertThat(((LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).getId())
                    .isEqualTo(1L);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private ToolCallback mockTool(String name, String result) {
        ToolCallback cb = mock(ToolCallback.class);
        ToolDefinition def = ToolDefinition.builder()
                .name(name).description(name).inputSchema("{\"type\":\"object\"}").build();
        when(cb.getToolDefinition()).thenReturn(def);
        lenient().when(cb.call(any())).thenAnswer(inv -> {
            capturedToolInputs.add(inv.getArgument(0));
            return result;
        });
        return cb;
    }

}
