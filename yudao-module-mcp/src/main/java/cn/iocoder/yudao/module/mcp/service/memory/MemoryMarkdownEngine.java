package cn.iocoder.yudao.module.mcp.service.memory;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants.*;

/**
 * 项目记忆结构化 Markdown 读写与版本快照引擎
 *
 * 线程安全：按 scope 维护 ReentrantReadWriteLock；
 * 文件原子性：先备份至 .history/{scope}/，再写 .tmp 并执行 ATOMIC_MOVE。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class MemoryMarkdownEngine {

    public static final String SCOPE_GLOBAL = "global";
    private static final Pattern SCOPE_PATTERN = Pattern.compile("^(global|project-[1-9]\\d*)$");
    private static final Pattern SNAPSHOT_NAME_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]+\\.md$");
    private static final Pattern CATEGORY_ONLY_PATTERN = Pattern.compile("^\\[[^\\]]+]$");
    private static final DateTimeFormatter HEADER_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter SNAPSHOT_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private static final List<String> SECTION_1_HEADERS = List.of("口语/别名", "类型", "目标ID", "标准名称", "备注/习惯口径", "更新日期");
    private static final List<String> SECTION_2_HEADERS = List.of("常见叫法/单据写法", "类型", "目标ID", "标准名称/规格", "换算/备注", "更新日期");
    private static final List<String> SECTION_3_HEADERS = List.of("现场简称", "目标类型", "目标ID", "清单编码与名称", "单位/计价说明", "更新日期");

    private final McpServerProperties properties;
    private final ConcurrentHashMap<String, ReentrantReadWriteLock> scopeLocks = new ConcurrentHashMap<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemoryTableRow {
        private String key;
        private String type;
        private String targetId;
        private String standardName;
        private String remark;
        private String updateDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemoryDocument {
        private String scope;
        private String title;
        private String lastUpdated;
        private String updatedBy;
        private boolean exists;
        private String rawContent;
        private List<MemoryTableRow> section1Rows;
        private List<MemoryTableRow> section2Rows;
        private List<MemoryTableRow> section3Rows;
        private List<String> section4Rules;

        public int totalItemCount() {
            return (section1Rows != null ? section1Rows.size() : 0)
                    + (section2Rows != null ? section2Rows.size() : 0)
                    + (section3Rows != null ? section3Rows.size() : 0)
                    + (section4Rules != null ? section4Rules.size() : 0);
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SnapshotInfo {
        private String fileName;
        private long sizeBytes;
        private LocalDateTime createTime;
    }

    public void validateScope(String scope) {
        if (StrUtil.isBlank(scope) || !SCOPE_PATTERN.matcher(scope.trim()).matches()) {
            throw exception(AI_MEMORY_SCOPE_INVALID, scope);
        }
    }

    public MemoryDocument read(String scope, String defaultTitle) {
        validateScope(scope);
        String normalizedScope = scope.trim();
        ReentrantReadWriteLock lock = getLock(normalizedScope);
        lock.readLock().lock();
        try {
            Path target = resolveTargetPath(normalizedScope);
            if (!Files.exists(target)) {
                String template = renderTemplate(normalizedScope, defaultTitle, "", "",
                        Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
                return parseMarkdown(normalizedScope, template, false);
            }
            String raw = Files.readString(target, StandardCharsets.UTF_8);
            return parseMarkdown(normalizedScope, raw, true);
        } catch (IOException e) {
            throw exception(AI_MEMORY_IO_ERROR, e.getMessage());
        } finally {
            lock.readLock().unlock();
        }
    }

    public MemoryDocument upsert(String scope, String defaultTitle, int section, String key,
                                 Map<String, String> fields, String actor) {
        validateScope(scope);
        if (section < 1 || section > 4) {
            throw exception(AI_MEMORY_SECTION_INVALID, section);
        }
        if (StrUtil.isBlank(key)) {
            throw exception(AI_MEMORY_KEY_REQUIRED);
        }
        String normalizedScope = scope.trim();
        String safeActor = sanitizeActor(actor);
        Map<String, String> safeFields = fields != null ? fields : Collections.emptyMap();

        ReentrantReadWriteLock lock = getLock(normalizedScope);
        lock.writeLock().lock();
        try {
            Path target = resolveTargetPath(normalizedScope);
            MemoryDocument doc;
            if (Files.exists(target)) {
                String existingRaw = Files.readString(target, StandardCharsets.UTF_8);
                backupCurrentFile(normalizedScope, target, safeActor);
                doc = parseMarkdown(normalizedScope, existingRaw, true);
            } else {
                String template = renderTemplate(normalizedScope, defaultTitle, "", "",
                        Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
                doc = parseMarkdown(normalizedScope, template, false);
            }

            if (StrUtil.isNotBlank(defaultTitle) && StrUtil.isBlank(doc.getTitle())) {
                doc.setTitle(defaultTitle);
            }
            String nowStr = HEADER_TIME_FMT.format(LocalDateTime.now());
            String today = LocalDate.now().toString();
            String cleanKey = cleanCell(key);

            if (section <= 3) {
                List<MemoryTableRow> rows = switch (section) {
                    case 1 -> doc.getSection1Rows();
                    case 2 -> doc.getSection2Rows();
                    default -> doc.getSection3Rows();
                };
                MemoryTableRow newRow = MemoryTableRow.builder()
                        .key(cleanKey)
                        .type(cleanCell(firstNonBlank(safeFields, "type", "targetType", "类型", "目标类型")))
                        .targetId(cleanCell(firstNonBlank(safeFields, "targetId", "id", "目标ID")))
                        .standardName(cleanCell(firstNonBlank(safeFields, "standardName", "name", "标准名称", "标准名称/规格", "清单编码与名称")))
                        .remark(cleanCell(firstNonBlank(safeFields, "remark", "note", "description", "备注", "备注/习惯口径", "换算/备注", "单位/计价说明")))
                        .updateDate(cleanCell(StrUtil.blankToDefault(firstNonBlank(safeFields, "updateDate", "更新日期"), today)))
                        .build();
                upsertTableRow(rows, newRow);
            } else {
                String category = cleanInline(firstNonBlank(safeFields, "category", "分类"));
                String ruleContent = cleanInline(firstNonBlank(safeFields, "rule", "content", "规则", "remark"));
                if (StrUtil.isBlank(ruleContent)) {
                    ruleContent = cleanInline(key);
                }
                String formattedRule = (StrUtil.isNotBlank(category) && !ruleContent.startsWith("["))
                        ? "[" + category + "] " + ruleContent
                        : ruleContent;
                upsertSection4Rule(doc.getSection4Rules(), cleanInline(key), formattedRule);
            }

            String rendered = renderTemplate(
                    normalizedScope,
                    StrUtil.blankToDefault(doc.getTitle(), defaultTitle),
                    nowStr,
                    safeActor,
                    doc.getSection1Rows(),
                    doc.getSection2Rows(),
                    doc.getSection3Rows(),
                    doc.getSection4Rules()
            );
            atomicWrite(target, rendered);
            return parseMarkdown(normalizedScope, rendered, true);
        } catch (IOException e) {
            throw exception(AI_MEMORY_IO_ERROR, e.getMessage());
        } finally {
            lock.writeLock().unlock();
        }
    }

    public MemoryDocument saveRaw(String scope, String rawContent, String actor) {
        validateScope(scope);
        String normalizedScope = scope.trim();
        String safeActor = sanitizeActor(actor);
        ReentrantReadWriteLock lock = getLock(normalizedScope);
        lock.writeLock().lock();
        try {
            Path target = resolveTargetPath(normalizedScope);
            if (Files.exists(target)) {
                backupCurrentFile(normalizedScope, target, safeActor);
            }
            String contentToWrite = rawContent != null ? rawContent : "";
            atomicWrite(target, contentToWrite);
            return parseMarkdown(normalizedScope, contentToWrite, true);
        } catch (IOException e) {
            throw exception(AI_MEMORY_IO_ERROR, e.getMessage());
        } finally {
            lock.writeLock().unlock();
        }
    }

    public List<SnapshotInfo> listHistory(String scope) {
        validateScope(scope);
        String normalizedScope = scope.trim();
        Path historyDir = resolveHistoryDir(normalizedScope);
        if (!Files.exists(historyDir) || !Files.isDirectory(historyDir)) {
            return Collections.emptyList();
        }
        try (var stream = Files.list(historyDir)) {
            return stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".md"))
                    .sorted(snapshotComparator().reversed())
                    .map(p -> {
                        try {
                            Instant mtime = Files.getLastModifiedTime(p).toInstant();
                            return SnapshotInfo.builder()
                                    .fileName(p.getFileName().toString())
                                    .sizeBytes(Files.size(p))
                                    .createTime(LocalDateTime.ofInstant(mtime, ZoneId.systemDefault()))
                                    .build();
                        } catch (IOException e) {
                            return SnapshotInfo.builder()
                                    .fileName(p.getFileName().toString())
                                    .sizeBytes(0L)
                                    .build();
                        }
                    })
                    .toList();
        } catch (IOException e) {
            throw exception(AI_MEMORY_IO_ERROR, e.getMessage());
        }
    }

    public String readHistoryContent(String scope, String snapshotFile) {
        validateScope(scope);
        Path snapshotPath = resolveSnapshotPath(scope.trim(), snapshotFile);
        if (!Files.exists(snapshotPath) || !Files.isRegularFile(snapshotPath)) {
            throw exception(AI_MEMORY_SNAPSHOT_NOT_EXISTS, snapshotFile);
        }
        try {
            return Files.readString(snapshotPath, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw exception(AI_MEMORY_IO_ERROR, e.getMessage());
        }
    }

    public MemoryDocument rollback(String scope, String snapshotFile, String actor) {
        String snapshotContent = readHistoryContent(scope, snapshotFile);
        return saveRaw(scope, snapshotContent, actor);
    }

    public MemoryStats probeStats(String scope) {
        validateScope(scope);
        Path target = resolveTargetPath(scope.trim());
        if (!Files.exists(target)) {
            return new MemoryStats(false, null, 0);
        }
        try {
            String raw = Files.readString(target, StandardCharsets.UTF_8);
            MemoryDocument doc = parseMarkdown(scope.trim(), raw, true);
            LocalDateTime mtime = LocalDateTime.ofInstant(
                    Files.getLastModifiedTime(target).toInstant(), ZoneId.systemDefault());
            return new MemoryStats(true, mtime, doc.totalItemCount());
        } catch (IOException e) {
            return new MemoryStats(false, null, 0);
        }
    }

    public record MemoryStats(boolean exists, LocalDateTime lastModifiedTime, int itemCount) {}

    public MemoryDocument parseMarkdown(String scope, String rawContent, boolean exists) {
        List<MemoryTableRow> s1 = new ArrayList<>();
        List<MemoryTableRow> s2 = new ArrayList<>();
        List<MemoryTableRow> s3 = new ArrayList<>();
        List<String> s4 = new ArrayList<>();

        String title = "";
        String lastUpdated = "";
        String updatedBy = "";

        int currentSection = 0;
        String[] lines = StrUtil.emptyToDefault(rawContent, "").split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("# ") && StrUtil.isBlank(title)) {
                title = parseTitleFromHeading(trimmed);
                continue;
            }
            if (trimmed.startsWith("> 最后更新：")) {
                String meta = trimmed.substring("> 最后更新：".length());
                String[] parts = meta.split("\\|");
                if (parts.length >= 1) {
                    lastUpdated = parts[0].trim();
                }
                if (parts.length >= 2 && parts[1].contains("更新人：")) {
                    updatedBy = parts[1].substring(parts[1].indexOf("更新人：") + 4).trim();
                }
                continue;
            }
            if (trimmed.startsWith("## 1.")) {
                currentSection = 1;
                continue;
            }
            if (trimmed.startsWith("## 2.")) {
                currentSection = 2;
                continue;
            }
            if (trimmed.startsWith("## 3.")) {
                currentSection = 3;
                continue;
            }
            if (trimmed.startsWith("## 4.")) {
                currentSection = 4;
                continue;
            }
            if (trimmed.startsWith("## ")) {
                currentSection = 0;
                continue;
            }

            if (currentSection >= 1 && currentSection <= 3) {
                if (trimmed.startsWith("|") && !isTableHeaderOrSeparator(trimmed)) {
                    MemoryTableRow row = parseTableRow(trimmed);
                    if (row != null && StrUtil.isNotBlank(row.getKey())) {
                        switch (currentSection) {
                            case 1 -> s1.add(row);
                            case 2 -> s2.add(row);
                            case 3 -> s3.add(row);
                        }
                    }
                }
            } else if (currentSection == 4) {
                if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                    String rule = trimmed.substring(2).trim();
                    if (StrUtil.isNotBlank(rule)) {
                        s4.add(rule);
                    }
                }
            }
        }

        return MemoryDocument.builder()
                .scope(scope)
                .title(title)
                .lastUpdated(lastUpdated)
                .updatedBy(updatedBy)
                .exists(exists)
                .rawContent(rawContent)
                .section1Rows(s1)
                .section2Rows(s2)
                .section3Rows(s3)
                .section4Rules(s4)
                .build();
    }

    private void upsertTableRow(List<MemoryTableRow> rows, MemoryTableRow newRow) {
        for (int i = 0; i < rows.size(); i++) {
            if (Objects.equals(rows.get(i).getKey(), newRow.getKey())) {
                rows.set(i, newRow);
                return;
            }
        }
        rows.add(newRow);
    }

    private void upsertSection4Rule(List<String> rules, String key, String formattedRule) {
        boolean bareCategory = CATEGORY_ONLY_PATTERN.matcher(key).matches();
        for (int i = 0; i < rules.size(); i++) {
            String existing = rules.get(i);
            if (Objects.equals(existing, formattedRule)
                    || (!bareCategory && (Objects.equals(existing, key) || existing.startsWith(key + " ")))) {
                rules.set(i, formattedRule);
                return;
            }
        }
        rules.add(formattedRule);
    }

    private String renderTemplate(String scope, String title, String lastUpdated, String updatedBy,
                                  List<MemoryTableRow> s1, List<MemoryTableRow> s2,
                                  List<MemoryTableRow> s3, List<String> s4) {
        StringBuilder sb = new StringBuilder();
        String headingLabel = SCOPE_GLOBAL.equals(scope)
                ? "全局记忆（scope: global）"
                : "项目记忆：" + StrUtil.blankToDefault(title, scope) + "（scope: " + scope + "）";
        sb.append("# ").append(headingLabel).append("\n\n");
        sb.append("> 最后更新：").append(StrUtil.blankToDefault(lastUpdated, "-"))
                .append(" | 更新人：").append(StrUtil.blankToDefault(updatedBy, "-")).append("\n\n");

        appendTableSection(sb, "## 1. 人员与班组映射", SECTION_1_HEADERS, s1);
        appendTableSection(sb, "## 2. 供应商与物料目录映射", SECTION_2_HEADERS, s2);
        appendTableSection(sb, "## 3. 计价清单与合同清单映射", SECTION_3_HEADERS, s3);

        sb.append("## 4. 业务规则与习惯\n");
        if (s4 != null) {
            for (String rule : s4) {
                sb.append("- ").append(rule).append("\n");
            }
        }
        return sb.toString();
    }

    private void appendTableSection(StringBuilder sb, String title, List<String> headers, List<MemoryTableRow> rows) {
        sb.append(title).append("\n");
        sb.append("| ").append(String.join(" | ", headers)).append(" |\n");
        sb.append("|---|---|---|---|---|---|\n");
        if (rows != null) {
            for (MemoryTableRow r : rows) {
                sb.append("| ")
                        .append(cleanCell(r.getKey())).append(" | ")
                        .append(cleanCell(r.getType())).append(" | ")
                        .append(cleanCell(r.getTargetId())).append(" | ")
                        .append(cleanCell(r.getStandardName())).append(" | ")
                        .append(cleanCell(r.getRemark())).append(" | ")
                        .append(cleanCell(r.getUpdateDate())).append(" |\n");
            }
        }
        sb.append("\n");
    }

    private MemoryTableRow parseTableRow(String line) {
        String inner = line;
        if (inner.startsWith("|")) {
            inner = inner.substring(1);
        }
        if (inner.endsWith("|")) {
            inner = inner.substring(0, inner.length() - 1);
        }
        String[] cells = inner.split("\\|", -1);
        if (cells.length == 0) {
            return null;
        }
        return MemoryTableRow.builder()
                .key(cellAt(cells, 0))
                .type(cellAt(cells, 1))
                .targetId(cellAt(cells, 2))
                .standardName(cellAt(cells, 3))
                .remark(cellAt(cells, 4))
                .updateDate(cellAt(cells, 5))
                .build();
    }

    private boolean isTableHeaderOrSeparator(String trimmed) {
        if (trimmed.matches("^\\|[\\s\\-:|]+\\|$")) {
            return true;
        }
        return trimmed.contains("口语/别名") || trimmed.contains("常见叫法/单据写法") || trimmed.contains("现场简称");
    }

    private String parseTitleFromHeading(String heading) {
        String text = heading.substring(2).trim();
        if (text.startsWith("项目记忆：")) {
            text = text.substring("项目记忆：".length());
        }
        int idx = text.indexOf("（scope:");
        if (idx > 0) {
            text = text.substring(0, idx);
        }
        return text.trim();
    }

    private String cellAt(String[] cells, int idx) {
        return idx < cells.length ? cells[idx].trim() : "";
    }

    private String cleanCell(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("|", "/").replace("\r", " ").replace("\n", " ").trim();
    }

    private String cleanInline(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\r", " ").replace("\n", " ").trim();
    }

    private String firstNonBlank(Map<String, String> map, String... keys) {
        for (String k : keys) {
            String v = map.get(k);
            if (StrUtil.isNotBlank(v)) {
                return v;
            }
        }
        return "";
    }

    private void backupCurrentFile(String scope, Path currentFile, String safeActor) throws IOException {
        Path historyDir = resolveHistoryDir(scope);
        Files.createDirectories(historyDir);
        String baseName = SNAPSHOT_TIME_FMT.format(LocalDateTime.now()) + "-" + safeActor;
        Path backupPath = historyDir.resolve(baseName + ".md");
        int seq = 1;
        while (Files.exists(backupPath)) {
            backupPath = historyDir.resolve(String.format("%s_%04d.md", baseName, seq));
            seq++;
        }
        Files.copy(currentFile, backupPath);
        pruneOldSnapshots(historyDir);
    }

    private void pruneOldSnapshots(Path historyDir) throws IOException {
        int maxHistory = Math.max(1, properties.getMemoryMaxHistory());
        try (var stream = Files.list(historyDir)) {
            List<Path> files = stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".md"))
                    .sorted(snapshotComparator())
                    .toList();
            int excess = files.size() - maxHistory;
            for (int i = 0; i < excess; i++) {
                Files.deleteIfExists(files.get(i));
            }
        }
    }

    private Comparator<Path> snapshotComparator() {
        return Comparator
                .comparing((Path p) -> {
                    try {
                        return Files.getLastModifiedTime(p).toInstant();
                    } catch (IOException e) {
                        return Instant.EPOCH;
                    }
                })
                .thenComparing(p -> p.getFileName().toString());
    }

    private void atomicWrite(Path target, String content) throws IOException {
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tmpFile = parent.resolve(target.getFileName() + "." + IdUtil.fastSimpleUUID().substring(0, 8) + ".tmp");
        Files.writeString(tmpFile, content, StandardCharsets.UTF_8);
        try {
            Files.move(tmpFile, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmpFile, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Path getBaseDir() {
        return Path.of(StrUtil.blankToDefault(properties.getMemoryDir(), "./data/ai-memory"))
                .toAbsolutePath().normalize();
    }

    private Path resolveTargetPath(String scope) {
        Path base = getBaseDir();
        if (SCOPE_GLOBAL.equals(scope)) {
            return base.resolve("global.md");
        }
        return base.resolve("projects").resolve(scope + ".md");
    }

    private Path resolveHistoryDir(String scope) {
        return getBaseDir().resolve(".history").resolve(scope);
    }

    private Path resolveSnapshotPath(String scope, String snapshotFile) {
        if (StrUtil.isBlank(snapshotFile) || snapshotFile.contains("..")
                || !SNAPSHOT_NAME_PATTERN.matcher(snapshotFile.trim()).matches()) {
            throw exception(AI_MEMORY_SNAPSHOT_NOT_EXISTS, snapshotFile);
        }
        Path historyDir = resolveHistoryDir(scope).normalize();
        Path resolved = historyDir.resolve(snapshotFile.trim()).normalize();
        if (!resolved.startsWith(historyDir)) {
            throw exception(AI_MEMORY_SNAPSHOT_NOT_EXISTS, snapshotFile);
        }
        return resolved;
    }

    private String sanitizeActor(String actor) {
        if (StrUtil.isBlank(actor)) {
            return "system";
        }
        String cleaned = FileUtil.cleanInvalid(actor.trim()).replaceAll("[^a-zA-Z0-9_-]", "_");
        return StrUtil.blankToDefault(cleaned, "system");
    }

    private ReentrantReadWriteLock getLock(String scope) {
        return scopeLocks.computeIfAbsent(scope, k -> new ReentrantReadWriteLock());
    }

}
