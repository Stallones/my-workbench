package cn.iocoder.yudao.module.erp.architecture;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Parses Flyway SQL migrations into an in-memory registry of {@code erp_*} tables
 * and columns, used to catch DO/Service/test drift against PostgreSQL constraints
 * without requiring a live database during unit tests.
 *
 * <p>Parity with real PostgreSQL {@code information_schema.columns} is verified by
 * {@code ErpP0PostgresIntegrationTest#flywaySchemaRegistry_matchesRealPostgresInformationSchema}.
 */
public final class FlywaySchemaRegistry {

    private static final Pattern MIGRATION_FILE_PATTERN =
            Pattern.compile("^V([1-9][0-9]*)__([a-z0-9_]+)\\.sql$");

    private static final Pattern DO_BLOCK_PATTERN = Pattern.compile(
            "^DO\\s+(?:LANGUAGE\\s+\\w+\\s+)?(\\$[a-zA-Z0-9_]*\\$)(.*)\\1\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern FOREACH_ARRAY_PATTERN = Pattern.compile(
            "FOREACH\\s+(\\w+)\\s+IN\\s+ARRAY\\s+ARRAY\\s*\\[(.*?)]\\s*LOOP\\s*(.*?)END\\s+LOOP\\s*;",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern EXECUTE_FORMAT_PATTERN = Pattern.compile(
            "EXECUTE\\s+format\\s*\\(\\s*'((?:''|[^'])*)'\\s*,\\s*([^)]+)\\)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern QUOTED_LITERAL_PATTERN = Pattern.compile("'([^']+)'");

    private static final Pattern CREATE_TABLE_PATTERN = Pattern.compile(
            "^CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?([\\w.\"]+)\\s*\\((.*)\\)\\s*$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern DROP_TABLE_PATTERN = Pattern.compile(
            "^DROP\\s+TABLE\\s+(?:IF\\s+EXISTS\\s+)?([\\w.\"]+)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern ALTER_TABLE_PATTERN = Pattern.compile(
            "^ALTER\\s+TABLE\\s+(?:IF\\s+EXISTS\\s+)?(?:ONLY\\s+)?([\\w.\"]+)\\s+(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern RENAME_TABLE_PATTERN = Pattern.compile(
            "^RENAME\\s+TO\\s+([\\w.\"]+)$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern ADD_COLUMN_PATTERN = Pattern.compile(
            "^ADD\\s+(?:COLUMN\\s+)?(IF\\s+NOT\\s+EXISTS\\s+)?\"?([a-zA-Z_][a-zA-Z0-9_]*)\"?\\s+(.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern ALTER_COLUMN_PATTERN = Pattern.compile(
            "^ALTER\\s+(?:COLUMN\\s+)?\"?([a-zA-Z_][a-zA-Z0-9_]*)\"?\\s+"
                    + "(DROP\\s+NOT\\s+NULL|SET\\s+NOT\\s+NULL|SET\\s+DEFAULT|DROP\\s+DEFAULT)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern DROP_COLUMN_PATTERN = Pattern.compile(
            "^DROP\\s+(?:COLUMN\\s+)?(?:IF\\s+EXISTS\\s+)?\"?([a-zA-Z_][a-zA-Z0-9_]*)\"?\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern RENAME_COLUMN_PATTERN = Pattern.compile(
            "^RENAME\\s+(?:COLUMN\\s+)?\"?([a-zA-Z_][a-zA-Z0-9_]*)\"?\\s+TO\\s+\"?([a-zA-Z_][a-zA-Z0-9_]*)\"?$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern TABLE_CONSTRAINT_PREFIX_PATTERN = Pattern.compile(
            "^(?:CONSTRAINT|PRIMARY|UNIQUE|FOREIGN|CHECK|EXCLUDE|LIKE)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern NOT_NULL_PATTERN = Pattern.compile("\\bNOT\\s+NULL\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern INLINE_PRIMARY_KEY_PATTERN = Pattern.compile("\\bPRIMARY\\s+KEY\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ALTER_CONSTRAINT_CLAUSE_PATTERN = Pattern.compile(
            "^(?:ADD|DROP)\\s+(?:CONSTRAINT|PRIMARY|UNIQUE|FOREIGN|CHECK|EXCLUDE)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GENERATED_PATTERN = Pattern.compile(
            "\\bGENERATED\\s+(?:ALWAYS|BY\\s+DEFAULT)\\s+AS\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEFAULT_OR_SERIAL_PATTERN = Pattern.compile(
            "\\b(?:DEFAULT|SERIAL|BIGSERIAL|SMALLSERIAL|SERIAL2|SERIAL4|SERIAL8)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern LEADING_PLPGSQL_DDL_PATTERN = Pattern.compile(
            "(CREATE\\s+TABLE|ALTER\\s+TABLE|DROP\\s+TABLE)\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CAMEL_BOUNDARY_1 = Pattern.compile("([a-z0-9])([A-Z])");
    private static final Pattern CAMEL_BOUNDARY_2 = Pattern.compile("([A-Z]+)([A-Z][a-z])");

    /**
     * Auto-filled by MyBatis-Plus (@KeySequence / DefaultDBFieldHandler) or DB defaults on INSERT.
     */
    private static final Set<String> AUTO_FILLED_BASE_COLUMNS = Set.of(
            "id", "creator", "create_time", "updater", "update_time", "deleted", "deleted_time");

    private static final Map<Integer, FlywaySchemaRegistry> CACHE = new ConcurrentHashMap<>();

    private final Map<String, Map<String, ColumnSpec>> erpTables;

    private FlywaySchemaRegistry(Map<String, Map<String, ColumnSpec>> erpTables) {
        this.erpTables = erpTables;
    }

    public static FlywaySchemaRegistry current() {
        return loadThrough(Integer.MAX_VALUE);
    }

    public static FlywaySchemaRegistry loadThrough(int maxVersion) {
        return CACHE.computeIfAbsent(maxVersion, FlywaySchemaRegistry::parseMigrationsThrough);
    }

    public Map<String, Map<String, ColumnSpec>> getErpTables() {
        Map<String, Map<String, ColumnSpec>> copy = new LinkedHashMap<>();
        erpTables.forEach((table, cols) -> copy.put(table, Collections.unmodifiableMap(cols)));
        return Collections.unmodifiableMap(copy);
    }

    public List<String> validateInsert(Object entity, String callLocation) {
        if (entity == null) {
            return Collections.emptyList();
        }
        Class<?> entityClass = entity.getClass();
        String tableName = resolveErpTableName(entityClass);
        if (tableName == null) {
            return Collections.emptyList();
        }
        Map<String, ColumnSpec> columns = erpTables.get(tableName);
        if (columns == null) {
            return List.of(String.format(
                    "Entity %s maps to table '%s', which does not exist in Flyway migrations (%s). "
                            + "Add a Flyway migration creating '%s' or fix @TableName.",
                    entityClass.getSimpleName(), tableName, callLocation, tableName));
        }

        Map<String, Field> columnToField = collectColumnFields(entityClass);
        List<String> violations = new ArrayList<>();
        for (ColumnSpec col : columns.values()) {
            if (!col.notNull() || col.hasDefault() || col.generated()
                    || AUTO_FILLED_BASE_COLUMNS.contains(col.name())) {
                continue;
            }
            Field field = columnToField.get(col.name());
            if (field == null) {
                violations.add(String.format(
                        "DB-4 violation at %s: %s has no persistent field for required NOT NULL column "
                                + "%s.%s (defined in %s). Either add the field and populate it before insert(), "
                                + "or add a Flyway migration: ALTER TABLE %s ALTER COLUMN %s DROP NOT NULL; "
                                + "(or add a DEFAULT).",
                        callLocation, entityClass.getSimpleName(), tableName, col.name(),
                        col.sourceMigration(), tableName, col.name()));
                continue;
            }
            Object value = readFieldValue(entity, field);
            if (value == null) {
                violations.add(String.format(
                        "DB-4 violation at %s: %s.%s is null on insert, but PostgreSQL column %s.%s "
                                + "is NOT NULL with no DEFAULT (defined in %s). Either populate %s before insert() "
                                + "or add a Flyway migration: ALTER TABLE %s ALTER COLUMN %s DROP NOT NULL; "
                                + "(or add a DEFAULT).",
                        callLocation, entityClass.getSimpleName(), field.getName(), tableName, col.name(),
                        col.sourceMigration(), field.getName(), tableName, col.name()));
            }
        }
        return violations;
    }

    public List<String> validateEntityColumns(Class<?> entityClass) {
        String tableName = resolveErpTableName(entityClass);
        if (tableName == null) {
            return Collections.emptyList();
        }
        Map<String, ColumnSpec> columns = erpTables.get(tableName);
        if (columns == null) {
            return List.of(String.format(
                    "Entity %s maps to table '%s', which does not exist in Flyway migrations.",
                    entityClass.getSimpleName(), tableName));
        }
        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, Field> entry : collectColumnFields(entityClass).entrySet()) {
            String colName = entry.getKey();
            Field field = entry.getValue();
            if (!columns.containsKey(colName) && !AUTO_FILLED_BASE_COLUMNS.contains(colName)) {
                violations.add(String.format(
                        "DB-4 violation: %s.%s maps to column %s.%s, which does not exist in Flyway migrations. "
                                + "Add a Flyway migration with ALTER TABLE %s ADD COLUMN %s ..., "
                                + "or mark the field @TableField(exist = false).",
                        entityClass.getSimpleName(), field.getName(), tableName, colName, tableName, colName));
            }
        }
        return violations;
    }

    public static String resolveErpTableName(Class<?> entityClass) {
        TableName annotation = entityClass.getAnnotation(TableName.class);
        if (annotation == null) {
            return null;
        }
        String table = annotation.value();
        if (table == null || table.isBlank()) {
            return null;
        }
        table = table.trim().toLowerCase(Locale.ROOT);
        return table.startsWith("erp_") ? table : null;
    }

    public static String camelToSnake(String name) {
        String s = CAMEL_BOUNDARY_1.matcher(name).replaceAll("$1_$2");
        s = CAMEL_BOUNDARY_2.matcher(s).replaceAll("$1_$2");
        return s.toLowerCase(Locale.ROOT);
    }

    // ==================== Parsing ====================

    private static FlywaySchemaRegistry parseMigrationsThrough(int maxVersion) {
        Path migrationDir = resolveRepoRoot()
                .resolve("backend/yudao-server/src/main/resources/db/migration");
        List<Path> migrations;
        try (Stream<Path> stream = Files.list(migrationDir)) {
            migrations = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        Matcher m = MIGRATION_FILE_PATTERN.matcher(p.getFileName().toString());
                        return m.matches() && Integer.parseInt(m.group(1)) <= maxVersion;
                    })
                    .sorted(Comparator.comparingInt(FlywaySchemaRegistry::extractVersion))
                    .toList();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to list Flyway migrations in " + migrationDir, ex);
        }

        Map<String, Map<String, ColumnSpec>> tables = new LinkedHashMap<>();
        for (Path migration : migrations) {
            String fileName = migration.getFileName().toString();
            String sql;
            try {
                sql = Files.readString(migration, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to read migration " + fileName, ex);
            }
            applySql(stripSqlComments(sql), fileName, tables);
        }

        Map<String, Map<String, ColumnSpec>> erpOnly = new LinkedHashMap<>();
        tables.forEach((table, cols) -> {
            if (table.startsWith("erp_")) {
                erpOnly.put(table, cols);
            }
        });
        return new FlywaySchemaRegistry(erpOnly);
    }

    private static void applySql(String sql, String sourceMigration,
                                 Map<String, Map<String, ColumnSpec>> tables) {
        for (String rawStatement : splitStatements(sql)) {
            String stmt = rawStatement.trim();
            if (stmt.isEmpty()) {
                continue;
            }
            Matcher doMatcher = DO_BLOCK_PATTERN.matcher(stmt);
            if (doMatcher.matches()) {
                applyDoBlock(doMatcher.group(2), sourceMigration, tables);
                continue;
            }
            applyDdlStatement(stmt, sourceMigration, tables);
        }
    }

    private static void applyDoBlock(String body, String sourceMigration,
                                     Map<String, Map<String, ColumnSpec>> tables) {
        // 1. Parse FOREACH <var> IN ARRAY ARRAY[...] LOOP ... EXECUTE format('...', <var>); ... END LOOP;
        StringBuilder remainder = new StringBuilder();
        int lastEnd = 0;
        Matcher foreachMatcher = FOREACH_ARRAY_PATTERN.matcher(body);
        while (foreachMatcher.find()) {
            remainder.append(body, lastEnd, foreachMatcher.start()).append(";\n");
            lastEnd = foreachMatcher.end();
            String loopVar = foreachMatcher.group(1);
            String arrayExpr = foreachMatcher.group(2);
            String loopBody = foreachMatcher.group(3);
            List<String> tableNames = new ArrayList<>();
            Matcher qm = QUOTED_LITERAL_PATTERN.matcher(arrayExpr);
            while (qm.find()) {
                tableNames.add(qm.group(1));
            }
            Matcher execMatcher = EXECUTE_FORMAT_PATTERN.matcher(loopBody);
            while (execMatcher.find()) {
                String template = execMatcher.group(1).replace("''", "'");
                String args = execMatcher.group(2).trim();
                if (args.equalsIgnoreCase(loopVar)) {
                    for (String tbl : tableNames) {
                        String expanded = template.replace("%I", tbl);
                        applySql(expanded, sourceMigration, tables);
                    }
                }
            }
        }
        remainder.append(body.substring(lastEnd));

        // 2. Parse plain DDL statements inside IF/BEGIN/END blocks.
        for (String rawInner : splitStatements(remainder.toString())) {
            String inner = rawInner.trim();
            if (inner.isEmpty()) {
                continue;
            }
            String upper = inner.toUpperCase(Locale.ROOT);
            if (upper.startsWith("EXECUTE ")) {
                continue;
            }
            // Skip PL/pgSQL control prefixes (e.g. IF ... THEN ALTER TABLE ...)
            if (upper.startsWith("CREATE TABLE") || upper.startsWith("ALTER TABLE")
                    || upper.startsWith("DROP TABLE")) {
                applyDdlStatement(inner, sourceMigration, tables);
            } else {
                Matcher ddlStart = LEADING_PLPGSQL_DDL_PATTERN.matcher(inner);
                if (ddlStart.find() && !upper.contains("SELECT ") && !upper.startsWith("RAISE ")) {
                    String candidate = inner.substring(ddlStart.start()).trim();
                    applyDdlStatement(candidate, sourceMigration, tables);
                } else if (upper.contains("THEN")) {
                    int thenIdx = upper.indexOf("THEN");
                    String afterThen = inner.substring(thenIdx + 4).trim();
                    Matcher nested = LEADING_PLPGSQL_DDL_PATTERN.matcher(afterThen);
                    if (nested.find()) {
                        applyDdlStatement(afterThen.substring(nested.start()).trim(), sourceMigration, tables);
                    }
                }
            }
        }
    }

    private static void applyDdlStatement(String stmt, String sourceMigration,
                                          Map<String, Map<String, ColumnSpec>> tables) {
        Matcher createMatcher = CREATE_TABLE_PATTERN.matcher(stmt);
        if (createMatcher.matches()) {
            String tableName = normalizeTableName(createMatcher.group(1));
            Map<String, ColumnSpec> cols = tables.computeIfAbsent(tableName, k -> new LinkedHashMap<>());
            for (String item : splitTopLevelCommas(createMatcher.group(2))) {
                String trimmed = item.trim();
                if (trimmed.isEmpty() || TABLE_CONSTRAINT_PREFIX_PATTERN.matcher(trimmed).find()) {
                    continue;
                }
                int spaceIdx = findFirstWhitespace(trimmed);
                if (spaceIdx <= 0) {
                    continue;
                }
                String colName = trimmed.substring(0, spaceIdx).replace("\"", "").toLowerCase(Locale.ROOT);
                if (!colName.matches("[a-z_][a-z0-9_]*")) {
                    continue;
                }
                String colDef = trimmed.substring(spaceIdx + 1);
                boolean generated = GENERATED_PATTERN.matcher(colDef).find();
                boolean hasDefault = generated || DEFAULT_OR_SERIAL_PATTERN.matcher(colDef).find();
                boolean notNull = NOT_NULL_PATTERN.matcher(colDef).find()
                        || INLINE_PRIMARY_KEY_PATTERN.matcher(colDef).find()
                        || colDef.toUpperCase(Locale.ROOT).matches(".*\\b(?:BIGSERIAL|SERIAL|SMALLSERIAL|SERIAL2|SERIAL4|SERIAL8)\\b.*");
                cols.put(colName, new ColumnSpec(colName, notNull, hasDefault, generated, sourceMigration));
            }
            return;
        }

        Matcher dropTableMatcher = DROP_TABLE_PATTERN.matcher(stmt);
        if (dropTableMatcher.find()) {
            tables.remove(normalizeTableName(dropTableMatcher.group(1)));
            return;
        }

        Matcher alterMatcher = ALTER_TABLE_PATTERN.matcher(stmt);
        if (alterMatcher.matches()) {
            String tableName = normalizeTableName(alterMatcher.group(1));
            String clausesStr = alterMatcher.group(2).trim();
            Matcher renameTableMatcher = RENAME_TABLE_PATTERN.matcher(clausesStr);
            if (renameTableMatcher.matches()) {
                Map<String, ColumnSpec> moved = tables.remove(tableName);
                if (moved != null) {
                    tables.put(normalizeTableName(renameTableMatcher.group(1)), moved);
                }
                return;
            }
            Map<String, ColumnSpec> cols = tables.computeIfAbsent(tableName, k -> new LinkedHashMap<>());
            for (String rawClause : splitTopLevelCommas(clausesStr)) {
                String clause = rawClause.trim();
                if (clause.isEmpty() || ALTER_CONSTRAINT_CLAUSE_PATTERN.matcher(clause).find()) {
                    continue;
                }
                Matcher addMatcher = ADD_COLUMN_PATTERN.matcher(clause);
                if (addMatcher.matches()) {
                    boolean ifNotExists = addMatcher.group(1) != null;
                    String colName = addMatcher.group(2).toLowerCase(Locale.ROOT);
                    if (ifNotExists && cols.containsKey(colName)) {
                        continue;
                    }
                    String colDef = addMatcher.group(3);
                    boolean generated = GENERATED_PATTERN.matcher(colDef).find();
                    boolean hasDefault = generated || DEFAULT_OR_SERIAL_PATTERN.matcher(colDef).find();
                    boolean notNull = NOT_NULL_PATTERN.matcher(colDef).find();
                    cols.put(colName, new ColumnSpec(colName, notNull, hasDefault, generated, sourceMigration));
                    continue;
                }
                Matcher altMatcher = ALTER_COLUMN_PATTERN.matcher(clause);
                if (altMatcher.find()) {
                    String colName = altMatcher.group(1).toLowerCase(Locale.ROOT);
                    String op = altMatcher.group(2).replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
                    ColumnSpec existing = cols.get(colName);
                    if (existing != null) {
                        ColumnSpec updated = switch (op) {
                            case "DROP NOT NULL" -> new ColumnSpec(
                                    colName, false, existing.hasDefault(), existing.generated(), sourceMigration);
                            case "SET NOT NULL" -> new ColumnSpec(
                                    colName, true, existing.hasDefault(), existing.generated(), sourceMigration);
                            case "SET DEFAULT" -> new ColumnSpec(
                                    colName, existing.notNull(), true, existing.generated(), existing.sourceMigration());
                            case "DROP DEFAULT" -> new ColumnSpec(
                                    colName, existing.notNull(), existing.generated(), existing.generated(), existing.sourceMigration());
                            default -> existing;
                        };
                        cols.put(colName, updated);
                    }
                    continue;
                }
                Matcher dropMatcher = DROP_COLUMN_PATTERN.matcher(clause);
                if (dropMatcher.find()) {
                    cols.remove(dropMatcher.group(1).toLowerCase(Locale.ROOT));
                    continue;
                }
                Matcher renameColMatcher = RENAME_COLUMN_PATTERN.matcher(clause);
                if (renameColMatcher.matches()) {
                    String oldName = renameColMatcher.group(1).toLowerCase(Locale.ROOT);
                    String newName = renameColMatcher.group(2).toLowerCase(Locale.ROOT);
                    ColumnSpec existing = cols.remove(oldName);
                    if (existing != null) {
                        cols.put(newName, new ColumnSpec(
                                newName, existing.notNull(), existing.hasDefault(), existing.generated(), sourceMigration));
                    }
                }
            }
        }
    }

    private static String normalizeTableName(String raw) {
        String cleaned = raw.replace("\"", "").trim().toLowerCase(Locale.ROOT);
        int dot = cleaned.lastIndexOf('.');
        return dot >= 0 ? cleaned.substring(dot + 1) : cleaned;
    }

    private static String stripSqlComments(String sql) {
        StringBuilder out = new StringBuilder(sql.length());
        int n = sql.length();
        int i = 0;
        while (i < n) {
            char c = sql.charAt(i);
            // Dollar-quoted block
            if (c == '$') {
                String tag = matchDollarTag(sql, i);
                if (tag != null) {
                    int end = sql.indexOf(tag, i + tag.length());
                    if (end >= 0) {
                        out.append(sql, i, end + tag.length());
                        i = end + tag.length();
                        continue;
                    }
                }
            }
            // Single-quoted string
            if (c == '\'') {
                out.append(c);
                i++;
                while (i < n) {
                    char sc = sql.charAt(i);
                    out.append(sc);
                    if (sc == '\'') {
                        if (i + 1 < n && sql.charAt(i + 1) == '\'') {
                            out.append('\'');
                            i += 2;
                            continue;
                        }
                        i++;
                        break;
                    }
                    i++;
                }
                continue;
            }
            // Line comment
            if (c == '-' && i + 1 < n && sql.charAt(i + 1) == '-') {
                i += 2;
                while (i < n && sql.charAt(i) != '\n') {
                    i++;
                }
                continue;
            }
            // Block comment
            if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
                int end = sql.indexOf("*/", i + 2);
                i = end >= 0 ? end + 2 : n;
                out.append(' ');
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static List<String> splitStatements(String sql) {
        List<String> statements = new ArrayList<>();
        int start = 0;
        int n = sql.length();
        int i = 0;
        while (i < n) {
            char c = sql.charAt(i);
            if (c == '$') {
                String tag = matchDollarTag(sql, i);
                if (tag != null) {
                    int end = sql.indexOf(tag, i + tag.length());
                    if (end >= 0) {
                        i = end + tag.length();
                        continue;
                    }
                }
            }
            if (c == '\'') {
                i++;
                while (i < n) {
                    if (sql.charAt(i) == '\'') {
                        if (i + 1 < n && sql.charAt(i + 1) == '\'') {
                            i += 2;
                            continue;
                        }
                        i++;
                        break;
                    }
                    i++;
                }
                continue;
            }
            if (c == ';') {
                statements.add(sql.substring(start, i));
                start = i + 1;
            }
            i++;
        }
        if (start < n) {
            statements.add(sql.substring(start));
        }
        return statements;
    }

    private static List<String> splitTopLevelCommas(String body) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int start = 0;
        int n = body.length();
        int i = 0;
        while (i < n) {
            char c = body.charAt(i);
            if (c == '\'') {
                i++;
                while (i < n) {
                    if (body.charAt(i) == '\'') {
                        if (i + 1 < n && body.charAt(i + 1) == '\'') {
                            i += 2;
                            continue;
                        }
                        i++;
                        break;
                    }
                    i++;
                }
                continue;
            }
            if (c == '(') {
                depth++;
            } else if (c == ')' && depth > 0) {
                depth--;
            } else if (c == ',' && depth == 0) {
                parts.add(body.substring(start, i));
                start = i + 1;
            }
            i++;
        }
        if (start < n) {
            parts.add(body.substring(start));
        }
        return parts;
    }

    private static String matchDollarTag(String text, int start) {
        if (start + 1 >= text.length()) {
            return null;
        }
        if (text.charAt(start + 1) == '$') {
            return "$$";
        }
        if (!Character.isLetter(text.charAt(start + 1)) && text.charAt(start + 1) != '_') {
            return null;
        }
        int i = start + 2;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '$') {
                return text.substring(start, i + 1);
            }
            if (!Character.isLetterOrDigit(c) && c != '_') {
                return null;
            }
            i++;
        }
        return null;
    }

    private static int findFirstWhitespace(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static int extractVersion(Path path) {
        Matcher m = MIGRATION_FILE_PATTERN.matcher(path.getFileName().toString());
        if (!m.matches()) {
            throw new IllegalArgumentException("Invalid migration filename: " + path.getFileName());
        }
        return Integer.parseInt(m.group(1));
    }

    private static Map<String, Field> collectColumnFields(Class<?> entityClass) {
        Map<String, Field> map = new LinkedHashMap<>();
        Class<?> current = entityClass;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                int mods = field.getModifiers();
                if (Modifier.isStatic(mods) || Modifier.isTransient(mods)) {
                    continue;
                }
                if (field.isAnnotationPresent(TableId.class)) {
                    continue;
                }
                TableField tableField = field.getAnnotation(TableField.class);
                if (tableField != null && !tableField.exist()) {
                    continue;
                }
                String colName = (tableField != null && !tableField.value().isBlank())
                        ? tableField.value().replace("`", "").replace("\"", "").trim().toLowerCase(Locale.ROOT)
                        : camelToSnake(field.getName());
                map.putIfAbsent(colName, field);
            }
            current = current.getSuperclass();
        }
        return map;
    }

    private static Object readFieldValue(Object target, Field field) {
        try {
            field.setAccessible(true);
            return field.get(target);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Cannot read field " + field + " on " + target.getClass(), ex);
        }
    }

    private static Path resolveRepoRoot() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("AGENTS.md"))
                    && Files.exists(current.resolve("backend/yudao-server/src/main/resources/db/migration"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot resolve repo root from " + System.getProperty("user.dir"));
    }

    public record ColumnSpec(String name, boolean notNull, boolean hasDefault, boolean generated,
                             String sourceMigration) {
    }
}
