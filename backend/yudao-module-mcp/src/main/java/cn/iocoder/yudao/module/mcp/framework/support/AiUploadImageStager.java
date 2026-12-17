package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_VISION_EXTRACT_FAILED;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.AI_VISION_IMAGE_INVALID;

/**
 * 上传图片校验与多通道暂存模块（AI 识图 / 测试台 / 智能体对话共用）
 */
@Component
@RequiredArgsConstructor
public class AiUploadImageStager {

    public static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;

    private static final Map<String, String> EXT_TO_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );

    private static final Map<String, String> MIME_TO_EXT = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final McpServerProperties mcpServerProperties;
    private final FileService fileService;

    public ValidatedUploadImage validate(MultipartFile file) {
        return validate(file, "image");
    }

    public ValidatedUploadImage validate(MultipartFile file, String defaultBaseName) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_IMAGE_BYTES) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }
        if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }

        String rawName = StrUtil.blankToDefault(file.getOriginalFilename(), "").trim().replace('\\', '/');
        String baseName = rawName.contains("/") ? rawName.substring(rawName.lastIndexOf('/') + 1) : rawName;
        if (baseName.contains("..")) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }
        String ext = StrUtil.emptyToDefault(FileUtil.extName(baseName), "").toLowerCase(Locale.ROOT);
        String rawMime = normalizeMimeType(file.getContentType());

        String mimeType = EXT_TO_MIME.get(ext);
        if (mimeType == null && rawMime != null && MIME_TO_EXT.containsKey(rawMime)) {
            mimeType = "image/jpg".equals(rawMime) ? "image/jpeg" : rawMime;
        }
        if (mimeType == null) {
            throw exception(AI_VISION_IMAGE_INVALID);
        }

        String resolvedExt = EXT_TO_MIME.containsKey(ext) ? ext : MIME_TO_EXT.get(mimeType);
        String safeBase = StrUtil.blankToDefault(defaultBaseName, "image");
        String fileName = StrUtil.isNotBlank(baseName)
                ? baseName
                : safeBase + "." + resolvedExt;
        return new ValidatedUploadImage(bytes, fileName, mimeType);
    }

    public List<StagedUploadImage> stage(List<MultipartFile> files, String fileBizDirectory) {
        if (CollUtil.isEmpty(files)) {
            return Collections.emptyList();
        }
        String baseDirProp = StrUtil.blankToDefault(
                mcpServerProperties.getPlaygroundMediaDir(), "./data/ai-playground-media");
        Path rootDir = Path.of(baseDirProp.trim()).toAbsolutePath().normalize();
        List<StagedUploadImage> results = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            ValidatedUploadImage validated = validate(file, "image");
            try {
                Path batchDir = rootDir.resolve(UUID.randomUUID().toString());
                Files.createDirectories(batchDir);
                Path target = batchDir.resolve(validated.fileName()).normalize();
                if (!target.startsWith(batchDir)) {
                    throw exception(AI_VISION_IMAGE_INVALID);
                }
                Files.write(target, validated.bytes());
                String realPath = target.toRealPath().toString();
                String fileUrl = fileService.createFile(
                        validated.bytes(), validated.fileName(), fileBizDirectory, validated.mimeType());
                String base64 = Base64.getEncoder().encodeToString(validated.bytes());
                results.add(new StagedUploadImage(
                        validated.fileName(), realPath, fileUrl, validated.mimeType(), base64));
            } catch (IOException ex) {
                throw exception(AI_VISION_EXTRACT_FAILED, "保存附件图片失败：" + ex.getMessage());
            }
        }
        return results;
    }

    private static String normalizeMimeType(String contentType) {
        if (StrUtil.isBlank(contentType)) {
            return null;
        }
        int semicolonIdx = contentType.indexOf(';');
        String main = semicolonIdx >= 0 ? contentType.substring(0, semicolonIdx) : contentType;
        return main.trim().toLowerCase(Locale.ROOT);
    }

    public record ValidatedUploadImage(byte[] bytes, String fileName, String mimeType) {
    }

    public record StagedUploadImage(
            String fileName,
            String localPath,
            String fileUrl,
            String mimeType,
            String base64
    ) {
    }

}
