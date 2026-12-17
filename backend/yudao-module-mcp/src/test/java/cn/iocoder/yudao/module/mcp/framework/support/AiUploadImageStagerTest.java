package cn.iocoder.yudao.module.mcp.framework.support;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiUploadImageStagerTest {

    @TempDir
    Path tempDir;

    @Mock
    private FileService fileService;

    private AiUploadImageStager stager;

    @BeforeEach
    void setUp() {
        McpServerProperties props = new McpServerProperties();
        props.setPlaygroundMediaDir(tempDir.resolve("media").toString());
        stager = new AiUploadImageStager(props, fileService);
    }

    @Test
    void validate_rejectsEmptyOversizedBadMimeAndTraversal() {
        MockMultipartFile empty = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);
        assertThatThrownBy(() -> stager.validate(empty))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_IMAGE_INVALID.getCode());

        MockMultipartFile oversized = new MockMultipartFile("file", "big.png", "image/png",
                new byte[(int) AiUploadImageStager.MAX_IMAGE_BYTES + 1]);
        assertThatThrownBy(() -> stager.validate(oversized))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_IMAGE_INVALID.getCode());

        MockMultipartFile pdf = new MockMultipartFile("file", "invoice.pdf", "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> stager.validate(pdf))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_IMAGE_INVALID.getCode());

        MockMultipartFile traversal = new MockMultipartFile("file", "..evil.png", "image/png", new byte[]{1, 2});
        assertThatThrownBy(() -> stager.validate(traversal))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_VISION_IMAGE_INVALID.getCode());
    }

    @Test
    void stage_writesLocalFileUploadsToFileServiceAndEncodesBase64() {
        byte[] bytes = new byte[]{10, 20, 30};
        when(fileService.createFile(bytes, "receipt.png", "ai-playground", "image/png"))
                .thenReturn("/admin-api/infra/file/36/get/ai-playground/receipt.png");

        MockMultipartFile file = new MockMultipartFile("files", "receipt.png", "image/png", bytes);
        List<AiUploadImageStager.StagedUploadImage> staged = stager.stage(List.of(file), "ai-playground");

        assertThat(staged).hasSize(1);
        AiUploadImageStager.StagedUploadImage img = staged.get(0);
        assertThat(img.fileName()).isEqualTo("receipt.png");
        assertThat(img.mimeType()).isEqualTo("image/png");
        assertThat(img.fileUrl()).isEqualTo("/admin-api/infra/file/36/get/ai-playground/receipt.png");
        assertThat(img.base64()).isEqualTo("ChQe");
        assertThat(Files.exists(Path.of(img.localPath()))).isTrue();
    }

}
