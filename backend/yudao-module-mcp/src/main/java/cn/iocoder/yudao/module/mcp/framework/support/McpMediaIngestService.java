package cn.iocoder.yudao.module.mcp.framework.support;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.*;

/**
 * MCP 本地媒体安全入库服务：防目录穿越 / 符号链接逃逸，通过 FileService 零拷贝落盘 infra_file
 */
@Service
@RequiredArgsConstructor
public class McpMediaIngestService {

    private static final Pattern INTERNAL_IMAGE_HANDLE =
            Pattern.compile("IMG_([1-9][0-9]*)", Pattern.CASE_INSENSITIVE);
    private static final ThreadLocal<InternalImageHandleBinding> INTERNAL_IMAGE_HANDLE_BINDING =
            new ThreadLocal<>();

    private static final Map<String, String> ALLOWED_EXT_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp",
            "pdf", "application/pdf"
    );

    private final McpServerProperties properties;
    private final FileService fileService;
    private final FileMapper fileMapper;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IngestedMedia {
        private Long fileId;
        private String fileUrl;
        private String fileName;
        private Long fileSize;
        private String mimeType;
    }

    /**
     * 批量读取本地媒体入库，并自动将 fileId / fileUrl 登记到 {@link McpAuditContext}
     */
    public List<IngestedMedia> ingestBatch(List<String> rawPaths, String bizType) {
        if (CollUtil.isEmpty(rawPaths)) {
            return Collections.emptyList();
        }
        List<IngestedMedia> results = new ArrayList<>(rawPaths.size());
        for (String rawPath : rawPaths) {
            if (StrUtil.isBlank(rawPath)) {
                continue;
            }
            results.add(ingest(rawPath, bizType));
        }
        return results;
    }

    /**
     * 校验本地文件路径并写入 FileService
     */
    public IngestedMedia ingest(String rawPath, String bizType) {
        if (StrUtil.isBlank(rawPath)) {
            throw exception(MCP_MEDIA_PATH_FORBIDDEN, rawPath);
        }
        String normalizedPath = rawPath.trim();
        if (INTERNAL_IMAGE_HANDLE.matcher(normalizedPath).matches()) {
            return ingestInternalImageHandle(normalizedPath);
        }
        if (rawPath.contains("..")) {
            throw exception(MCP_MEDIA_PATH_FORBIDDEN, rawPath);
        }
        List<Path> allowedRoots = resolveAllowedRoots();
        if (allowedRoots.isEmpty()) {
            throw exception(MCP_MEDIA_PATH_FORBIDDEN, rawPath);
        }

        Path candidate = Path.of(rawPath.trim()).toAbsolutePath();
        // 拒绝任何 .. 路径段，再通过 toRealPath 跟随符号链接校验真实物理路径，阻止符号链接逃逸
        for (Path part : candidate) {
            if ("..".equals(part.toString())) {
                throw exception(MCP_MEDIA_PATH_FORBIDDEN, rawPath);
            }
        }

        Path realPath;
        try {
            realPath = candidate.toRealPath();
        } catch (NoSuchFileException e) {
            throw exception(MCP_MEDIA_NOT_FOUND, rawPath);
        } catch (IOException e) {
            throw exception(MCP_MEDIA_PATH_FORBIDDEN, rawPath);
        }

        if (!isUnderAnyRoot(realPath, allowedRoots) || !Files.isRegularFile(realPath) || !Files.isReadable(realPath)) {
            throw exception(MCP_MEDIA_PATH_FORBIDDEN, rawPath);
        }

        String fileName = realPath.getFileName().toString();
        String ext = StrUtil.emptyToDefault(FileUtil.extName(fileName), "").toLowerCase(Locale.ROOT);
        String mimeType = ALLOWED_EXT_MIME.get(ext);
        if (mimeType == null) {
            throw exception(MCP_MEDIA_TYPE_NOT_ALLOWED, ext);
        }

        long size;
        byte[] content;
        try {
            size = Files.size(realPath);
            if (size <= 0 || size > properties.getMaxMediaBytes()) {
                throw exception(MCP_MEDIA_SIZE_EXCEEDED, properties.getMaxMediaBytes());
            }
            content = Files.readAllBytes(realPath);
        } catch (IOException e) {
            throw exception(MCP_MEDIA_NOT_FOUND, rawPath);
        }

        String safeBizType = StrUtil.isBlank(bizType) ? "common" : bizType.trim().replaceAll("[^a-zA-Z0-9_-]", "_");
        String fileUrl = fileService.createFile(content, fileName, "ai-mcp/" + safeBizType, mimeType);
        Long fileId = findInsertedFileId(fileUrl);
        McpAuditContext.addMedia(fileId, fileUrl);

        return IngestedMedia.builder()
                .fileId(fileId)
                .fileUrl(fileUrl)
                .fileName(fileName)
                .fileSize(size)
                .mimeType(mimeType)
                .build();
    }

    /**
     * 为单次内部 Agent 工具调用打开会话级短图片句柄映射。
     *
     * <p>外部 /mcp 请求不会打开该作用域；即使客户端提交 IMG_n，也只会按非法本地路径拒绝。
     */
    public static InternalImageHandleScope openInternalImageHandleScope(
            Long userId, String sessionKey, Map<String, String> handleToFileUrl) {
        if (userId == null || StrUtil.isBlank(sessionKey)) {
            throw new IllegalArgumentException("内部图片句柄必须绑定 userId 与 sessionKey");
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        if (handleToFileUrl != null) {
            for (Map.Entry<String, String> entry : handleToFileUrl.entrySet()) {
                String handle = normalizeInternalImageHandle(entry.getKey());
                if (handle == null || StrUtil.isBlank(entry.getValue())) {
                    throw new IllegalArgumentException("内部图片句柄映射不合法");
                }
                normalized.put(handle, entry.getValue().trim());
            }
        }
        InternalImageHandleBinding previous = INTERNAL_IMAGE_HANDLE_BINDING.get();
        INTERNAL_IMAGE_HANDLE_BINDING.set(new InternalImageHandleBinding(
                userId, sessionKey.trim(), Collections.unmodifiableMap(normalized)));
        return new InternalImageHandleScope(previous);
    }

    private IngestedMedia ingestInternalImageHandle(String rawHandle) {
        InternalImageHandleBinding binding = INTERNAL_IMAGE_HANDLE_BINDING.get();
        if (binding == null) {
            throw exception(MCP_MEDIA_PATH_FORBIDDEN, rawHandle);
        }
        String fileUrl = binding.handleToFileUrl().get(normalizeInternalImageHandle(rawHandle));
        if (StrUtil.isBlank(fileUrl)) {
            throw exception(MCP_MEDIA_NOT_FOUND, rawHandle);
        }
        FileDO file = findInsertedFile(fileUrl);
        Long fileId = file != null ? file.getId() : null;
        String fileName = file != null && StrUtil.isNotBlank(file.getName())
                ? file.getName()
                : fallbackFileName(fileUrl);
        String ext = StrUtil.emptyToDefault(FileUtil.extName(fileName), "").toLowerCase(Locale.ROOT);
        String mimeType = file != null && StrUtil.isNotBlank(file.getType())
                ? file.getType()
                : ALLOWED_EXT_MIME.get(ext);
        McpAuditContext.addMedia(fileId, fileUrl);
        return IngestedMedia.builder()
                .fileId(fileId)
                .fileUrl(fileUrl)
                .fileName(fileName)
                .fileSize(file != null ? file.getSize() : null)
                .mimeType(mimeType)
                .build();
    }

    private FileDO findInsertedFile(String fileUrl) {
        if (StrUtil.isBlank(fileUrl) || fileMapper == null) {
            return null;
        }
        List<FileDO> list = fileMapper.selectList(new LambdaQueryWrapperX<FileDO>()
                .eq(FileDO::getUrl, fileUrl)
                .orderByDesc(FileDO::getId));
        return CollUtil.isNotEmpty(list) ? list.get(0) : null;
    }

    private static String normalizeInternalImageHandle(String rawHandle) {
        if (StrUtil.isBlank(rawHandle)) {
            return null;
        }
        String handle = rawHandle.trim().toUpperCase(Locale.ROOT);
        return INTERNAL_IMAGE_HANDLE.matcher(handle).matches() ? handle : null;
    }

    private static String fallbackFileName(String fileUrl) {
        String path = StrUtil.subBefore(fileUrl, "?", false);
        int slash = path.lastIndexOf('/');
        String fileName = slash >= 0 ? path.substring(slash + 1) : path;
        return StrUtil.blankToDefault(fileName, "image");
    }

    private Long findInsertedFileId(String fileUrl) {
        FileDO file = findInsertedFile(fileUrl);
        return file != null ? file.getId() : null;
    }

    private List<Path> resolveAllowedRoots() {
        List<String> dirs = new ArrayList<>();
        if (CollUtil.isNotEmpty(properties.getAllowedMediaDirs())) {
            dirs.addAll(properties.getAllowedMediaDirs());
        }
        if (StrUtil.isNotBlank(properties.getPlaygroundMediaDir())) {
            dirs.add(properties.getPlaygroundMediaDir());
        }
        if (dirs.isEmpty()) {
            return Collections.emptyList();
        }
        List<Path> roots = new ArrayList<>();
        for (String dir : dirs) {
            if (StrUtil.isBlank(dir)) {
                continue;
            }
            Path p = Path.of(dir.trim()).toAbsolutePath().normalize();
            if (Files.exists(p)) {
                try {
                    roots.add(p.toRealPath());
                } catch (IOException ignored) {
                    roots.add(p);
                }
            } else {
                roots.add(p);
            }
        }
        return roots;
    }

    private boolean isUnderAnyRoot(Path path, List<Path> roots) {
        for (Path root : roots) {
            if (path.startsWith(root)) {
                return true;
            }
        }
        return false;
    }

    private record InternalImageHandleBinding(
            Long userId,
            String sessionKey,
            Map<String, String> handleToFileUrl
    ) {
    }

    public static final class InternalImageHandleScope implements AutoCloseable {

        private final InternalImageHandleBinding previous;
        private boolean closed;

        private InternalImageHandleScope(InternalImageHandleBinding previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (previous == null) {
                INTERNAL_IMAGE_HANDLE_BINDING.remove();
            } else {
                INTERNAL_IMAGE_HANDLE_BINDING.set(previous);
            }
        }
    }

}
