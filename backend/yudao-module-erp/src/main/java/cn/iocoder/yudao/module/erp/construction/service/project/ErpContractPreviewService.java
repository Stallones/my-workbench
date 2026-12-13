package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileConfigDO;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig;
import cn.iocoder.yudao.module.infra.service.file.FileConfigService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 合同 PDF 附件预览：内部直读或下载 PDF，使用纯 Java Apache PDFBox 按页渲染为 PNG 并缓存。
 *
 * <p>不依赖宿主机 python/pypdfium2 等外部进程，确保 Docker 容器独立部署可用。
 */
@Slf4j
@Service
public class ErpContractPreviewService {

    private static final String PREVIEW_ROOT_DIR = "yudao-contract-preview";
    private static final long MAX_PDF_BYTES = 300L * 1024 * 1024;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(120);
    private static final double DEFAULT_PAGE_SCALE = 2.0;
    private static final float BASE_PDF_DPI = 72.0F;
    private static final Pattern INTERNAL_PROXY_PATTERN = Pattern.compile(
            "^(?:https?://[^/]+)?(?:/admin-api)?/infra/file/(\\d+)/get/(.+?)(?:[?#].*)?$");

    /** 按缓存目录加锁，避免同一合同并发下载、统计页数或渲染同一页 */
    private final Map<String, Object> cacheLocks = new ConcurrentHashMap<>();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Resource
    private ErpContractService contractService;
    @Resource
    private FileService fileService;
    @Resource
    private FileConfigService fileConfigService;

    /**
     * 获得合同附件 PDF 页数；无附件返回 0
     */
    public int getPreviewPageCount(Long contractId) {
        ErpContractDO contract = contractService.validateContractExists(contractId);
        String fileUrl = contract.getFileUrl();
        if (StrUtil.isBlank(fileUrl)) {
            return 0;
        }
        Path cacheDir = getCacheDir(fileUrl);
        return withLock(cacheDir, () -> getPageCount(fileUrl, cacheDir));
    }

    /**
     * 渲染指定页为 PNG；页码从 1 开始
     */
    public byte[] getPreviewPage(Long contractId, int page, Double scale) {
        if (page < 1) {
            throw new IllegalArgumentException("page 必须从 1 开始");
        }
        double pageScale = scale == null ? DEFAULT_PAGE_SCALE : scale;
        if (!Double.isFinite(pageScale) || pageScale <= 0 || pageScale > 5) {
            throw new IllegalArgumentException("scale 必须在 0 到 5 之间");
        }
        ErpContractDO contract = contractService.validateContractExists(contractId);
        String fileUrl = contract.getFileUrl();
        if (StrUtil.isBlank(fileUrl)) {
            throw new IllegalArgumentException("合同未上传附件");
        }
        Path cacheDir = getCacheDir(fileUrl);
        return withLock(cacheDir, () -> {
            int pages = getPageCount(fileUrl, cacheDir);
            if (page > pages) {
                throw new IllegalArgumentException("页码超出范围：page=" + page + "，共 " + pages + " 页");
            }
            return renderPage(cacheDir, page, pageScale);
        });
    }

    private <T> T withLock(Path cacheDir, Supplier<T> action) {
        Object lock = cacheLocks.computeIfAbsent(cacheDir.toString(), key -> new Object());
        synchronized (lock) {
            return action.get();
        }
    }

    private Path getCacheDir(String fileUrl) {
        String hash = sha256Hex(fileUrl).substring(0, 16);
        Path cacheDir = Paths.get(System.getProperty("java.io.tmpdir"), PREVIEW_ROOT_DIR, hash);
        try {
            Files.createDirectories(cacheDir);
        } catch (IOException e) {
            throw new IllegalStateException("创建合同预览缓存目录失败：" + cacheDir, e);
        }
        return cacheDir;
    }

    private int getPageCount(String fileUrl, Path cacheDir) {
        Path source = cacheDir.resolve("source.pdf");
        ensureSourcePdf(fileUrl, source);
        Path pagesFile = cacheDir.resolve("pages.txt");
        if (Files.isRegularFile(pagesFile)) {
            try {
                int cachedPages = Integer.parseInt(Files.readString(pagesFile, StandardCharsets.UTF_8).trim());
                if (cachedPages >= 0) {
                    return cachedPages;
                }
            } catch (IOException | NumberFormatException e) {
                log.warn("[getPageCount][缓存页数不可用，将重新计算：{}]", pagesFile, e);
            }
        }
        long start = System.currentTimeMillis();
        int pages;
        try (PDDocument document = Loader.loadPDF(source.toFile())) {
            pages = document.getNumberOfPages();
        } catch (IOException e) {
            throw new IllegalStateException("解析合同 PDF 页数失败：" + source, e);
        }
        if (pages < 0) {
            throw new IllegalStateException("解析 PDF 页数失败，页数为 " + pages);
        }
        try {
            Files.writeString(pagesFile, String.valueOf(pages), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("写入 PDF 页数缓存失败：" + pagesFile, e);
        }
        log.info("[getPageCount][url({}) pages({}) 耗时 {}ms]", fileUrl, pages,
                System.currentTimeMillis() - start);
        return pages;
    }

    private void ensureSourcePdf(String fileUrl, Path source) {
        if (Files.isRegularFile(source)) {
            try {
                if (Files.size(source) > 0) {
                    return;
                }
            } catch (IOException e) {
                throw new IllegalStateException("读取合同附件缓存失败：" + source, e);
            }
        }
        long start = System.currentTimeMillis();
        downloadSourcePdf(fileUrl, source);
        log.info("[ensureSourcePdf][url({}) 耗时 {}ms]", fileUrl, System.currentTimeMillis() - start);
    }

    private void downloadSourcePdf(String fileUrl, Path source) {
        String trimmedUrl = fileUrl.trim();
        if (tryDownloadFromInternalProxy(trimmedUrl, source)) {
            return;
        }
        if (tryDownloadFromMasterBucketUrl(trimmedUrl, source)) {
            return;
        }
        if (!StrUtil.startWithAnyIgnoreCase(trimmedUrl, "http://", "https://")) {
            throw new IllegalStateException("合同附件不存在或地址不可读取：" + fileUrl);
        }
        downloadViaHttpClient(trimmedUrl, source);
    }

    private boolean tryDownloadFromInternalProxy(String fileUrl, Path source) {
        if (fileService == null) {
            return false;
        }
        Matcher matcher = INTERNAL_PROXY_PATTERN.matcher(fileUrl);
        if (!matcher.matches()) {
            return false;
        }
        Long configId = Long.parseLong(matcher.group(1));
        String objectPath = HttpUtils.decodeUrlPath(matcher.group(2));
        return readFromFileService(configId, objectPath, fileUrl, source, true);
    }

    /**
     * 兼容历史存量 MinIO 绝对地址（如 http://127.0.0.1:29000/my-workbench/...）：
     * 在容器内部通过 FileService 直连存储客户端读取，避免容器内访问宿主机环回端口或私有桶 403。
     */
    private boolean tryDownloadFromMasterBucketUrl(String fileUrl, Path source) {
        if (fileService == null || fileConfigService == null
                || !StrUtil.startWithAnyIgnoreCase(fileUrl, "http://", "https://")) {
            return false;
        }
        try {
            FileClient masterClient = fileConfigService.getMasterFileClient();
            if (masterClient == null) {
                return false;
            }
            FileConfigDO configDO = fileConfigService.getFileConfig(masterClient.getId());
            if (configDO == null || !(configDO.getConfig() instanceof S3FileClientConfig s3Config)
                    || StrUtil.isBlank(s3Config.getBucket())) {
                return false;
            }
            String rawPath = URI.create(fileUrl).getRawPath();
            if (StrUtil.isBlank(rawPath)) {
                return false;
            }
            String normalizedPath = StrUtil.removePrefix(rawPath, "/");
            String bucketPrefix = s3Config.getBucket() + "/";
            if (!normalizedPath.startsWith(bucketPrefix)) {
                return false;
            }
            String objectPath = HttpUtils.decodeUrlPath(normalizedPath.substring(bucketPrefix.length()));
            return readFromFileService(masterClient.getId(), objectPath, fileUrl, source, false);
        } catch (Exception e) {
            log.warn("[tryDownloadFromMasterBucketUrl][内部直读失败，将降级 HTTP 下载：{}]", fileUrl, e);
            return false;
        }
    }

    private boolean readFromFileService(Long configId, String objectPath, String fileUrl,
                                        Path source, boolean strict) {
        try {
            byte[] content = fileService.getFileContent(configId, objectPath);
            if (content == null || content.length == 0) {
                if (strict) {
                    throw new IllegalStateException("合同附件不存在：" + fileUrl);
                }
                return false;
            }
            try (InputStream inputStream = new ByteArrayInputStream(content)) {
                writeAndValidatePdf(inputStream, content.length, source);
            }
            return true;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            if (strict) {
                throw new IllegalStateException("读取合同附件失败：" + fileUrl, e);
            }
            log.warn("[readFromFileService][configId({}) path({}) 读取失败：{}]",
                    configId, objectPath, e.getMessage());
            return false;
        }
    }

    private void downloadViaHttpClient(String fileUrl, Path source) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(fileUrl))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        try {
            HttpResponse<InputStream> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream inputStream = response.body()) {
                if (response.statusCode() != 200) {
                    throw new IllegalStateException("合同附件下载失败：HTTP " + response.statusCode());
                }
                long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                writeAndValidatePdf(inputStream, contentLength, source);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("下载合同附件被中断：" + fileUrl, e);
        } catch (IOException e) {
            throw new IllegalStateException("下载合同附件失败：" + fileUrl, e);
        }
    }

    private void writeAndValidatePdf(InputStream inputStream, long contentLength, Path source) throws IOException {
        if (contentLength > MAX_PDF_BYTES) {
            throw new IllegalStateException("合同附件超过 300MB 限制");
        }
        Path temp = Files.createTempFile(source.getParent(), "source-", ".pdf.tmp");
        try {
            byte[] header = new byte[5];
            int headerRead = 0;
            long total = 0;
            byte[] buffer = new byte[64 * 1024];
            try (OutputStream outputStream = Files.newOutputStream(temp,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE)) {
                int length;
                while ((length = inputStream.read(buffer)) != -1) {
                    if (headerRead < header.length) {
                        int copyLength = Math.min(length, header.length - headerRead);
                        System.arraycopy(buffer, 0, header, headerRead, copyLength);
                        headerRead += copyLength;
                    }
                    total += length;
                    if (total > MAX_PDF_BYTES) {
                        throw new IllegalStateException("合同附件超过 300MB 限制");
                    }
                    outputStream.write(buffer, 0, length);
                }
            }
            if (headerRead < header.length
                    || !new String(header, StandardCharsets.US_ASCII).startsWith("%PDF")) {
                throw new IllegalStateException("合同附件不是有效的 PDF 文件");
            }
            Files.move(temp, source, StandardCopyOption.REPLACE_EXISTING);
            temp = null;
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // 临时文件清理失败不影响主流程
                }
            }
        }
    }

    private byte[] renderPage(Path cacheDir, int page, double scale) {
        String scaleText = formatScale(scale);
        Path png = cacheDir.resolve("page-" + page + "@" + scaleText + ".png");
        if (Files.isRegularFile(png)) {
            try {
                return Files.readAllBytes(png);
            } catch (IOException e) {
                throw new IllegalStateException("读取合同预览页缓存失败：" + png, e);
            }
        }
        long start = System.currentTimeMillis();
        Path source = cacheDir.resolve("source.pdf");
        Path tempPng = null;
        try (PDDocument document = Loader.loadPDF(source.toFile())) {
            PDFRenderer renderer = new PDFRenderer(document);
            float dpi = (float) (BASE_PDF_DPI * scale);
            BufferedImage image = renderer.renderImageWithDPI(page - 1, dpi, ImageType.RGB);
            tempPng = Files.createTempFile(cacheDir, "page-" + page + "-", ".png.tmp");
            if (!ImageIO.write(image, "PNG", tempPng.toFile())) {
                throw new IllegalStateException("当前运行环境不支持 PNG 编码");
            }
            Files.move(tempPng, png, StandardCopyOption.REPLACE_EXISTING);
            tempPng = null;
            byte[] content = Files.readAllBytes(png);
            log.info("[renderPage][page({}) scale({}) 耗时 {}ms]", page, scaleText,
                    System.currentTimeMillis() - start);
            return content;
        } catch (IOException e) {
            throw new IllegalStateException("渲染合同预览页失败：" + png, e);
        } finally {
            if (tempPng != null) {
                try {
                    Files.deleteIfExists(tempPng);
                } catch (IOException ignored) {
                    // 临时图片清理失败不影响主流程
                }
            }
        }
    }

    private String formatScale(double scale) {
        String text = BigDecimal.valueOf(scale).stripTrailingZeros().toPlainString();
        return text.contains(".") ? text : text + ".0";
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 算法不可用", e);
        }
    }

}
