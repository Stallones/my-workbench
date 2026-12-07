package cn.iocoder.yudao.module.mcp.framework.support;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class McpMediaIngestServiceTest {

    @TempDir
    Path tempDir;

    @Mock
    private FileService fileService;
    @Mock
    private FileMapper fileMapper;

    private Path allowedDir;
    private Path outsideDir;
    private McpMediaIngestService ingestService;

    @BeforeEach
    void setUp() throws Exception {
        allowedDir = tempDir.resolve("hermes-media");
        outsideDir = tempDir.resolve("outside-secret");
        Files.createDirectories(allowedDir);
        Files.createDirectories(outsideDir);

        McpServerProperties props = new McpServerProperties();
        props.setAllowedMediaDirs(List.of(allowedDir.toString()));
        props.setMaxMediaBytes(1024L);
        ingestService = new McpMediaIngestService(props, fileService, fileMapper);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void ingest_rejectsPathTraversalAndOutsideFiles() throws Exception {
        Path outsideFile = outsideDir.resolve("secret.jpg");
        Files.write(outsideFile, new byte[]{1, 2, 3});

        // 1. 路径穿越 ../
        String traversal = allowedDir + "/../outside-secret/secret.jpg";
        assertThatThrownBy(() -> ingestService.ingest(traversal, "WORK_LOG"))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_MEDIA_PATH_FORBIDDEN.getCode());

        // 2. 白名单外路径
        assertThatThrownBy(() -> ingestService.ingest(outsideFile.toString(), "WORK_LOG"))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_MEDIA_PATH_FORBIDDEN.getCode());

        // 3. 符号链接逃逸（若系统允许建符号链接）
        Path symlinkPath = allowedDir.resolve("escape.jpg");
        try {
            Files.createSymbolicLink(symlinkPath, outsideFile);
            assertThatThrownBy(() -> ingestService.ingest(symlinkPath.toString(), "WORK_LOG"))
                    .isInstanceOf(ServiceException.class)
                    .extracting("code")
                    .isEqualTo(McpErrorCodeConstants.MCP_MEDIA_PATH_FORBIDDEN.getCode());
        } catch (UnsupportedOperationException | SecurityException ignored) {
            // 某些环境无创建 symlink 权限时跳过 symlink 断言
        }
    }

    @Test
    void ingest_rejectsInvalidExtensionAndOversizedFile() throws Exception {
        Path badExt = allowedDir.resolve("script.sh");
        Files.write(badExt, "echo hi".getBytes());
        assertThatThrownBy(() -> ingestService.ingest(badExt.toString(), "WORK_LOG"))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_MEDIA_TYPE_NOT_ALLOWED.getCode());

        Path tooBig = allowedDir.resolve("big.png");
        Files.write(tooBig, new byte[2048]);
        assertThatThrownBy(() -> ingestService.ingest(tooBig.toString(), "WORK_LOG"))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.MCP_MEDIA_SIZE_EXCEEDED.getCode());
    }

    @Test
    void ingest_validImage_storesViaFileServiceAndRecordsAuditContext() throws Exception {
        Path validImg = allowedDir.resolve("checkin.jpg");
        byte[] content = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
        Files.write(validImg, content);

        String expectedUrl = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/WORK_LOG/20261127/checkin.jpg";
        when(fileService.createFile(eq(content), eq("checkin.jpg"), eq("ai-mcp/WORK_LOG"), eq("image/jpeg")))
                .thenReturn(expectedUrl);
        FileDO fileDO = new FileDO();
        fileDO.setId(9001L);
        fileDO.setUrl(expectedUrl);
        when(fileMapper.selectList(any())).thenReturn(List.of(fileDO));

        McpMediaIngestService.IngestedMedia media = ingestService.ingest(validImg.toString(), "WORK_LOG");

        assertThat(media.getFileId()).isEqualTo(9001L);
        assertThat(media.getFileUrl()).isEqualTo(expectedUrl);
        assertThat(media.getFileName()).isEqualTo("checkin.jpg");
        assertThat(media.getFileSize()).isEqualTo(4L);
        assertThat(McpAuditContext.get().getMediaFileIds()).containsExactly(9001L);
        assertThat(McpAuditContext.get().getMediaUrls()).containsExactly(expectedUrl);
    }

}
