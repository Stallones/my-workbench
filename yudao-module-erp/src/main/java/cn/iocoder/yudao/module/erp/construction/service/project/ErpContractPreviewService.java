package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 合同 PDF 附件预览：下载 PDF，按页渲染为 PNG 并缓存。
 *
 * <p>使用本机 python + pypdfium2 + Pillow 渲染，避免浏览器直接打开 PDF 时触发下载。
 */
@Slf4j
@Service
public class ErpContractPreviewService {

    private static final String PREVIEW_ROOT_DIR = "yudao-contract-preview";
    private static final long MAX_PDF_BYTES = 300L * 1024 * 1024;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(120);
    private static final Duration PYTHON_TIMEOUT = Duration.ofSeconds(120);
    private static final double DEFAULT_PAGE_SCALE = 2.0;
    private static final List<String> PYTHON_EXECUTABLES = List.of("python3", "python");

    private static final String COUNT_PAGES_SCRIPT = """
            import sys
            import pypdfium2 as pdfium
            doc = pdfium.PdfDocument(sys.argv[1])
            print(len(doc))
            doc.close()
            """;
    private static final String RENDER_PAGE_SCRIPT = """
            import sys
            import pypdfium2 as pdfium
            doc = pdfium.PdfDocument(sys.argv[1])
            page = doc[int(sys.argv[2]) - 1]
            image = page.render(scale=float(sys.argv[3])).to_pil()
            image.save(sys.argv[4], format='PNG', optimize=True)
            doc.close()
            """;

    /** 按缓存目录加锁，避免同一合同并发下载、统计页数或渲染同一页 */
    private final Map<String, Object> cacheLocks = new ConcurrentHashMap<>();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Resource
    private ErpContractService contractService;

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
        PythonResult result = executePython(cacheDir, COUNT_PAGES_SCRIPT, source.toString());
        int pages;
        try {
            pages = Integer.parseInt(result.output().trim());
        } catch (NumberFormatException e) {
            throw new IllegalStateException("解析 PDF 页数失败，Python 输出：" + result.output(), e);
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
                result.elapsedMillis());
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
        HttpRequest request = HttpRequest.newBuilder(URI.create(fileUrl))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        Path temp = null;
        try {
            HttpResponse<InputStream> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream inputStream = response.body()) {
                if (response.statusCode() != 200) {
                    throw new IllegalStateException("合同附件下载失败：HTTP " + response.statusCode());
                }
                long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                if (contentLength > MAX_PDF_BYTES) {
                    throw new IllegalStateException("合同附件超过 300MB 限制");
                }
                temp = Files.createTempFile(source.getParent(), "source-", ".pdf.tmp");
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
            }
            Files.move(temp, source, StandardCopyOption.REPLACE_EXISTING);
            temp = null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("下载合同附件被中断：" + fileUrl, e);
        } catch (IOException e) {
            throw new IllegalStateException("下载合同附件失败：" + fileUrl, e);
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
        try {
            executePython(cacheDir, RENDER_PAGE_SCRIPT,
                    cacheDir.resolve("source.pdf").toString(),
                    String.valueOf(page), String.valueOf(scale), png.toString());
        } catch (RuntimeException e) {
            try {
                Files.deleteIfExists(png);
            } catch (IOException ignored) {
                // 清理可能生成一半的图片
            }
            throw e;
        }
        if (!Files.isRegularFile(png)) {
            throw new IllegalStateException("渲染合同预览页失败，未生成文件：" + png);
        }
        try {
            byte[] content = Files.readAllBytes(png);
            log.info("[renderPage][page({}) scale({}) 耗时 {}ms]", page, scaleText,
                    System.currentTimeMillis() - start);
            return content;
        } catch (IOException e) {
            throw new IllegalStateException("读取合同预览页失败：" + png, e);
        }
    }

    private PythonResult executePython(Path cacheDir, String script, String... args) {
        RuntimeException lastError = null;
        for (String executable : PYTHON_EXECUTABLES) {
            try {
                return executePython(executable, cacheDir, script, args);
            } catch (RuntimeException e) {
                lastError = e;
                log.warn("[executePython][{} 执行失败：{}]", executable, e.getMessage());
            }
        }
        throw new IllegalStateException("执行 Python 失败："
                + (lastError == null ? "未找到 python3/python" : lastError.getMessage()), lastError);
    }

    private PythonResult executePython(String executable, Path cacheDir, String script, String... args) {
        long start = System.currentTimeMillis();
        List<String> command = new ArrayList<>();
        command.add(executable);
        command.add("-c");
        command.add(script);
        command.addAll(Arrays.asList(args));
        Process process = null;
        Path logFile = null;
        try {
            logFile = Files.createTempFile(cacheDir, ".python-", ".log");
            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.redirectErrorStream(true);
            processBuilder.redirectOutput(logFile.toFile());
            process = processBuilder.start();
            boolean finished = process.waitFor(PYTHON_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                throw new IllegalStateException(executable + " 执行超时（120s）：" + readLog(logFile));
            }
            String output = readLog(logFile);
            if (process.exitValue() != 0) {
                throw new IllegalStateException(executable + " 执行失败（exit="
                        + process.exitValue() + "）：" + output);
            }
            return new PythonResult(output, System.currentTimeMillis() - start);
        } catch (IOException e) {
            throw new IllegalStateException(executable + " 启动失败：" + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) {
                process.destroyForcibly();
            }
            throw new IllegalStateException(executable + " 执行被中断", e);
        } finally {
            if (logFile != null) {
                try {
                    Files.deleteIfExists(logFile);
                } catch (IOException ignored) {
                    // 日志临时文件清理失败不影响主流程
                }
            }
        }
    }

    private String readLog(Path logFile) {
        try {
            return Files.readString(logFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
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

    private record PythonResult(String output, long elapsedMillis) {
    }

}
