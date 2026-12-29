package cn.iocoder.yudao.module.agent.service.tool;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.security.McpGatewayIdentityExecutor;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager;
import cn.iocoder.yudao.module.mcp.framework.support.AiUploadImageStager.StagedUploadImage;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService.IngestedMedia;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.gateway.ErpGatewayTool;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpAgentImageHandleFlowTest {

    @TempDir
    Path tempDir;

    @Mock
    private FileService fileService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private ErpGatewayTool erpGatewayTool;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RoleService roleService;

    @AfterEach
    void clearAuditContext() {
        McpAuditContext.clear();
    }

    @Test
    void fiveStagedImagesShouldOnlyCreateFiveFilesAndResolveThroughInternalHandles() {
        McpServerProperties properties = new McpServerProperties();
        properties.setGatewayUsername("ai-gateway");
        properties.setPlaygroundMediaDir(tempDir.toString());
        properties.setAllowedMediaDirs(List.of(tempDir.toString()));
        properties.setMaxMediaBytes(1024L);
        for (int index = 1; index <= 5; index++) {
            String fileName = "delivery-" + index + ".jpg";
            when(fileService.createFile(any(byte[].class), eq(fileName), eq("ai-agent"), eq("image/jpeg")))
                    .thenReturn("https://example.com/ai-agent/" + index + "/" + fileName);
        }

        AiUploadImageStager stager = new AiUploadImageStager(properties, fileService);
        List<MultipartFile> files = new ArrayList<>();
        for (int index = 1; index <= 5; index++) {
            files.add(new MockMultipartFile(
                    "files",
                    "delivery-" + index + ".jpg",
                    "image/jpeg",
                    new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) index}));
        }
        List<StagedUploadImage> staged = stager.stage(files, "ai-agent");
        Map<String, String> handleToFileUrl = new LinkedHashMap<>();
        for (int index = 0; index < staged.size(); index++) {
            handleToFileUrl.put("IMG_" + (index + 1), staged.get(index).fileUrl());
        }

        McpMediaIngestService mediaIngestService =
                new McpMediaIngestService(properties, fileService, fileMapper);
        when(erpGatewayTool.erpSchema(List.of("PURCHASE_ORDER"))).thenAnswer(invocation -> {
            List<IngestedMedia> ingested = mediaIngestService.ingestBatch(
                    List.of("IMG_1", "IMG_2", "IMG_3", "IMG_4", "IMG_5"), "PURCHASE_ORDER");
            return McpToolResult.ok(
                    "ok",
                    Map.of("mediaUrls", ingested.stream().map(IngestedMedia::getFileUrl).toList()));
        });

        McpGatewayIdentityExecutor identityExecutor = gatewayIdentityExecutor(properties);
        ErpAgentToolBridge bridge = new ErpAgentToolBridge(
                erpGatewayTool, identityExecutor, new ObjectMapper(),
                "trace-images", 2L, 88L, "ag_session_5_images", handleToFileUrl);

        String result = bridge.erpSchema(List.of("PURCHASE_ORDER"));

        assertTrue(result.contains("https://example.com/ai-agent/1/delivery-1.jpg"));
        assertTrue(result.contains("https://example.com/ai-agent/5/delivery-5.jpg"));
        verify(fileService, times(5)).createFile(any(byte[].class), anyString(), anyString(), anyString());
        assertEquals(5, staged.size());
    }

    @Test
    void fiveDeliveryNoteWriteShouldUseHandlesOnceWithoutRawPathsOrDuplicateFiles() {
        McpServerProperties properties = new McpServerProperties();
        properties.setGatewayUsername("ai-gateway");
        properties.setPlaygroundMediaDir(tempDir.toString());
        properties.setAllowedMediaDirs(List.of(tempDir.toString()));
        properties.setMaxMediaBytes(1024L);
        for (int index = 1; index <= 5; index++) {
            String fileName = "delivery-" + index + ".jpg";
            when(fileService.createFile(any(byte[].class), eq(fileName), eq("ai-agent"), eq("image/jpeg")))
                    .thenReturn("https://example.com/ai-agent/" + index + "/" + fileName);
        }

        AiUploadImageStager stager = new AiUploadImageStager(properties, fileService);
        List<MultipartFile> files = new ArrayList<>();
        for (int index = 1; index <= 5; index++) {
            files.add(new MockMultipartFile(
                    "files",
                    "delivery-" + index + ".jpg",
                    "image/jpeg",
                    new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) index}));
        }
        List<StagedUploadImage> staged = stager.stage(files, "ai-agent");
        Map<String, String> handleToFileUrl = new LinkedHashMap<>();
        List<FileDO> storedFiles = new ArrayList<>();
        for (int index = 0; index < staged.size(); index++) {
            String handle = "IMG_" + (index + 1);
            handleToFileUrl.put(handle, staged.get(index).fileUrl());
            FileDO stored = new FileDO();
            stored.setId(9000L + index);
            stored.setName(staged.get(index).fileName());
            stored.setUrl(staged.get(index).fileUrl());
            stored.setType("image/jpeg");
            stored.setSize(4L);
            storedFiles.add(stored);
        }
        AtomicInteger fileLookups = new AtomicInteger();
        when(fileMapper.selectList(any())).thenAnswer(invocation -> {
            int index = fileLookups.getAndIncrement();
            if (index >= storedFiles.size()) {
                throw new AssertionError("内部 IMG_n 句柄不得在重试中重复或额外解析文件");
            }
            return List.of(storedFiles.get(index));
        });

        McpMediaIngestService mediaIngestService =
                new McpMediaIngestService(properties, fileService, fileMapper);
        List<Map<String, Object>> records = new ArrayList<>();
        for (int index = 1; index <= 5; index++) {
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("supplierId", 2L + index);
            record.put("listImagePaths", List.of("IMG_" + index));
            records.add(record);
        }
        AtomicInteger writeAttempts = new AtomicInteger();
        AtomicReference<JsonNode> writtenRecords = new AtomicReference<>();
        when(erpGatewayTool.erpWrite(
                eq("PURCHASE_ORDER"), eq("CREATE"), eq(2L),
                any(JsonNode.class), eq("idem-five-delivery-notes"), eq(true)))
                .thenAnswer(invocation -> {
                    writeAttempts.incrementAndGet();
                    JsonNode recordsNode = invocation.getArgument(3, JsonNode.class);
                    writtenRecords.set(recordsNode.deepCopy());
                    List<String> resolvedUrls = new ArrayList<>();
                    for (JsonNode record : recordsNode) {
                        List<String> handles = new ArrayList<>();
                        record.path("listImagePaths").forEach(node -> handles.add(node.asText()));
                        resolvedUrls.addAll(mediaIngestService.ingestBatch(handles, "PURCHASE_ORDER")
                                .stream()
                                .map(IngestedMedia::getFileUrl)
                                .toList());
                    }
                    return McpToolResult.ok("已创建五张送货单对应的待审核采购订单",
                            Map.of("mediaUrls", resolvedUrls));
                });

        McpGatewayIdentityExecutor identityExecutor = gatewayIdentityExecutor(properties);
        ErpAgentToolBridge bridge = new ErpAgentToolBridge(
                erpGatewayTool, identityExecutor, new ObjectMapper(),
                "trace-five-write", 2L, 88L, "ag_session_5_write", handleToFileUrl);

        String result = bridge.erpWrite(
                "PURCHASE_ORDER", "CREATE", 2L, records, "idem-five-delivery-notes");

        assertEquals(1, writeAttempts.get(), "五图单轮应一次写入完成，不得因路径错误重试");
        assertEquals(5, fileLookups.get(), "五个 IMG_n 句柄各应只解析一次");
        verify(fileService, times(5))
                .createFile(any(byte[].class), anyString(), anyString(), anyString());
        assertTrue(result.contains("已创建五张送货单对应的待审核采购订单"));
        assertEquals(5, writtenRecords.get().size());
        String traceArguments = bridge.getTraces().get(0).getArgumentsJson();
        for (int index = 1; index <= 5; index++) {
            assertTrue(traceArguments.contains("IMG_" + index));
        }
        assertTrue(traceArguments.indexOf("IMG_5") > traceArguments.indexOf("IMG_1"));
        assertFalse(traceArguments.contains("/data/ai-playground-media/"));
        assertFalse(traceArguments.contains("https://example.com/ai-agent/"));
    }

    private McpGatewayIdentityExecutor gatewayIdentityExecutor(McpServerProperties properties) {
        AdminUserDO gatewayUser = new AdminUserDO();
        gatewayUser.setId(999L);
        gatewayUser.setUsername("ai-gateway");
        gatewayUser.setNickname("AI网关机器人");
        gatewayUser.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(adminUserService.getUserByUsername("ai-gateway")).thenReturn(gatewayUser);
        when(permissionService.getUserRoleIdListByUserIdFromCache(999L)).thenReturn(Set.of(301L));
        when(roleService.hasAnySuperAdmin(Set.of(301L))).thenReturn(false);
        return new McpGatewayIdentityExecutor(
                properties, adminUserService, permissionService, roleService);
    }

}
