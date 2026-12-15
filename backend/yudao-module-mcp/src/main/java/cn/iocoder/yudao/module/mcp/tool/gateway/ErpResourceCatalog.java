package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * ERP MCP 统一资源注册表（Single Source of Truth）：
 * 同时驱动 `erp_schema` 操作文档渲染、可读过滤校验、可写字段白名单与财务红线硬拦截。
 */
@Component
public class ErpResourceCatalog {

    private static final String CONFIG_PATH = "mcp/erp-resources.yml";

    /**
     * 财务红线物理硬拦截关键词集合（任何匹配且非显式非财务白名单的写入均直接 403）
     */
    private static final List<String> FORBIDDEN_FINANCE_KEYWORDS = List.of(
            "FIN_PAYMENT",
            "OWNER_RECEIPT",
            "FUND_TRANSFER",
            "ACCOUNT_TRANSFER",
            "OTHER_ENTRY",
            "FIN_INVOICE",
            "FINANCE_OVERVIEW",
            "PAYABLE",
            "RECEIVABLE",
            "PAYMENT",
            "RETENTION",
            "PAYROLL",
            "APPROVE",
            "SETTLE",
            "UNSETTLE",
            "VOID",
            "CONFIRM",
            "PAY",
            "RECEIPT",
            "INVOICE",
            "SALARY",
            "LOAN"
    );

    private final Map<String, ErpResourceSpec> specsByCode;
    private final List<ErpResourceSpec> orderedSpecs;

    public ErpResourceCatalog() {
        List<ErpResourceSpec> loaded = loadFromYaml();
        Map<String, ErpResourceSpec> map = new LinkedHashMap<>();
        for (ErpResourceSpec spec : loaded) {
            if (spec == null || StrUtil.isBlank(spec.getCode())) {
                throw new IllegalStateException("erp-resources.yml 存在缺少 code 的资源定义");
            }
            String code = spec.getCode().trim().toUpperCase(Locale.ROOT);
            spec.setCode(code);
            if (map.containsKey(code)) {
                throw new IllegalStateException("erp-resources.yml 存在重复资源 code：" + code);
            }
            if (spec.isFinancialReadOnly() && spec.isWritable()) {
                throw new IllegalStateException("安全红线违例：财务只读资源 " + code + " 不允许配置为 writable=true");
            }
            if (spec.isWritable() && matchesForbiddenKeyword(code)) {
                throw new IllegalStateException("安全红线违例：资源 " + code + " 命中财务禁止关键词，不允许配置为 writable=true");
            }
            map.put(code, spec);
        }
        this.specsByCode = Collections.unmodifiableMap(map);
        this.orderedSpecs = Collections.unmodifiableList(new ArrayList<>(map.values()));
    }

    public List<ErpResourceSpec> listAll() {
        return orderedSpecs;
    }

    public ErpResourceSpec get(String resourceCode) {
        if (StrUtil.isBlank(resourceCode)) {
            return null;
        }
        return specsByCode.get(resourceCode.trim().toUpperCase(Locale.ROOT));
    }

    public boolean isForbiddenFinancialResource(String rawResourceCode) {
        if (StrUtil.isBlank(rawResourceCode)) {
            return false;
        }
        String code = rawResourceCode.trim().toUpperCase(Locale.ROOT);
        ErpResourceSpec spec = specsByCode.get(code);
        if (spec != null) {
            if (spec.isFinancialReadOnly()) {
                return true;
            }
            if (spec.isWritable()) {
                return false;
            }
        }
        return matchesForbiddenKeyword(code);
    }

    private boolean matchesForbiddenKeyword(String code) {
        for (String kw : FORBIDDEN_FINANCE_KEYWORDS) {
            if (code.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    public List<String> validateFilterKeys(ErpResourceSpec spec, Map<String, Object> filters) {
        if (spec == null || filters == null || filters.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> allowed = new HashSet<>();
        if (CollUtil.isNotEmpty(spec.getReadFilters())) {
            for (ErpResourceSpec.FieldSpec f : spec.getReadFilters()) {
                if (f != null && StrUtil.isNotBlank(f.getName())) {
                    allowed.add(f.getName());
                }
            }
        }
        List<String> errors = new ArrayList<>();
        for (String key : filters.keySet()) {
            if (!allowed.contains(key)) {
                errors.add(String.format("资源 %s 不支持过滤参数 `%s`（允许过滤字段：%s）",
                        spec.getCode(), key, allowed.isEmpty() ? "无" : String.join(", ", allowed)));
            }
        }
        return errors;
    }

    public List<String> validateWriteFieldWhitelist(ErpResourceSpec spec, String action, Map<String, Object> row) {
        if (spec == null || row == null) {
            return Collections.emptyList();
        }
        String act = StrUtil.blankToDefault(action, "CREATE").trim().toUpperCase(Locale.ROOT);
        Map<String, ErpResourceSpec.FieldSpec> allowedTop = new LinkedHashMap<>();
        if (CollUtil.isNotEmpty(spec.getWriteFields())) {
            for (ErpResourceSpec.FieldSpec f : spec.getWriteFields()) {
                if (f != null && StrUtil.isNotBlank(f.getName())) {
                    allowedTop.put(f.getName(), f);
                }
            }
        }

        List<String> errors = new ArrayList<>();
        for (String key : row.keySet()) {
            ErpResourceSpec.FieldSpec fieldSpec = allowedTop.get(key);
            if (fieldSpec == null) {
                errors.add(String.format("字段 `%s` 不在资源 %s 可写白名单内（请调用 erp_schema 查看允许字段）",
                        key, spec.getCode()));
                continue;
            }
            Object rawVal = row.get(key);
            if ("CREATE".equals(act) && fieldSpec.isUpdateOnly() && rawVal != null) {
                errors.add(String.format("字段 `%s` 仅允许在 UPDATE 操作时传入", key));
            }
            if ("UPDATE".equals(act) && fieldSpec.isCreateOnly() && rawVal != null) {
                errors.add(String.format("字段 `%s` 仅允许在 CREATE 操作时传入", key));
            }
            if (isPresent(rawVal) && CollUtil.isNotEmpty(fieldSpec.getEnumValues()) && !matchesEnum(fieldSpec.getEnumValues(), rawVal)) {
                errors.add(String.format("字段 `%s` 取值 `%s` 不在枚举范围内（允许：%s）",
                        key, rawVal, String.join(", ", fieldSpec.getEnumValues())));
            }
        }

        if ("CREATE".equals(act) && CollUtil.isNotEmpty(spec.getWriteFields())) {
            for (ErpResourceSpec.FieldSpec f : spec.getWriteFields()) {
                if (f == null || StrUtil.isBlank(f.getName())) {
                    continue;
                }
                String mode = resolveRequiredMode(f);
                if (("REQUIRED".equals(mode) || "CREATE_REQUIRED".equals(mode)) && !isPresent(row.get(f.getName()))) {
                    errors.add(String.format("缺少必填字段 `%s`（%s）", f.getName(), StrUtil.nullToEmpty(f.getDesc())));
                }
            }
        }

        if (CollUtil.isNotEmpty(spec.getItemFields())) {
            String nestedKey = "WORK_LOG".equals(spec.getCode()) ? "overrides" : "items";
            Object nestedObj = row.get(nestedKey);
            if (nestedObj instanceof List<?> items) {
                Map<String, ErpResourceSpec.FieldSpec> allowedNested = new LinkedHashMap<>();
                for (ErpResourceSpec.FieldSpec f : spec.getItemFields()) {
                    if (f != null && StrUtil.isNotBlank(f.getName())) {
                        allowedNested.put(f.getName(), f);
                    }
                }
                for (int i = 0; i < items.size(); i++) {
                    Object item = items.get(i);
                    if (item instanceof Map<?, ?> itemMap) {
                        for (Object k : itemMap.keySet()) {
                            String fieldName = String.valueOf(k);
                            ErpResourceSpec.FieldSpec childSpec = allowedNested.get(fieldName);
                            if (childSpec == null) {
                                errors.add(String.format("%s[%d].%s 不在资源 %s 子表可写白名单内（允许字段：%s）",
                                        nestedKey, i, fieldName, spec.getCode(), String.join(", ", allowedNested.keySet())));
                                continue;
                            }
                            Object childVal = itemMap.get(k);
                            if ("CREATE".equals(act) && childSpec.isUpdateOnly() && childVal != null) {
                                errors.add(String.format("%s[%d].%s 仅允许在 UPDATE 操作时传入", nestedKey, i, fieldName));
                            }
                            if ("UPDATE".equals(act) && childSpec.isCreateOnly() && childVal != null) {
                                errors.add(String.format("%s[%d].%s 仅允许在 CREATE 操作时传入", nestedKey, i, fieldName));
                            }
                            if (isPresent(childVal) && CollUtil.isNotEmpty(childSpec.getEnumValues())
                                    && !matchesEnum(childSpec.getEnumValues(), childVal)) {
                                errors.add(String.format("%s[%d].%s 取值 `%s` 不在枚举范围内（允许：%s）",
                                        nestedKey, i, fieldName, childVal, String.join(", ", childSpec.getEnumValues())));
                            }
                        }
                        if ("CREATE".equals(act)) {
                            for (ErpResourceSpec.FieldSpec cf : allowedNested.values()) {
                                String mode = resolveRequiredMode(cf);
                                if (("REQUIRED".equals(mode) || "CREATE_REQUIRED".equals(mode))
                                        && !isPresent(itemMap.get(cf.getName()))) {
                                    errors.add(String.format("%s[%d] 缺少必填字段 `%s`", nestedKey, i, cf.getName()));
                                }
                            }
                        }
                    }
                }
            }
        }
        return errors;
    }

    public Map<String, Object> buildConventionsMap() {
        Map<String, Object> conv = new LinkedHashMap<>();
        conv.put("dateFormat", "yyyy-MM-dd（读写统一 ISO 日期字符串，LocalDateTime 为 yyyy-MM-ddTHH:mm:ss）");
        conv.put("queryFilters", "filtersJson 同时支持 JSON 对象与 JSON 字符串；空过滤主数据默认进入 LIST 分页浏览模式，不会误报 AMBIGUOUS；传 mode='SEARCH' 可强制消歧");
        conv.put("pagination", "所有列表资源统一使用 data.items + data.total + data.pageNo + data.pageSize；pageSize 默认 20，最大 100");
        conv.put("validateAction", "erp_write 传 action='VALIDATE' 可执行 dry-run 字段/必填/枚举/算术校验，不落库");
        conv.put("idempotency", "CREATE / UPDATE / UPSERT / MEMORY 写操作必须传入 idempotencyKey（最长 128 字符、不得含控制字符），并绑定调用者、资源、动作、项目与完整记录参数；同一请求在 7 天内重复提交直接返回首次成功结果（status='IDEMPOTENT_HIT'，保留原 bizRef 与 ISO 日期 data，刷新当前 traceId）；同键改参数返回冲突错误，处理中并发重复请求会被拒绝；明确未写入的校验失败会释放幂等键；执行异常且可能已落库的行返回 AMBIGUOUS，严禁换新键直接重试；VALIDATE 可传可不传且不占用幂等键");
        conv.put("errorHandling", "失败响应统一返回 status、errorCode（如 VALIDATION_ERROR / FORBIDDEN / ERP_<code>）、summary（不含内部异常类名）、bizRef、traceId 与 serverDate");
        conv.put("batchWrite", "多行数组按行独立直写，无跨行事务回滚；部分行失败时保留已成功行，并返回 data.successCount / failedCount / createdIds / rowResults / rowErrors");
        conv.put("cancelPolicy", "安全红线禁止 AI 删除或作废单据；如草稿需撤销请在 UI 页面人工处理");
        return conv;
    }

    public String renderIndexMarkdown() {
        StringBuilder sb = new StringBuilder();
        sb.append("### ERP MCP 资源目录（先查再写）\n");
        sb.append("| resource | 名称 | 权限 | 模块 | 可读过滤参数 (readFilters) | 写动作 / 可写字段概要 | 说明与落库状态 |\n");
        sb.append("| --- | --- | --- | --- | --- | --- | --- |\n");
        for (ErpResourceSpec spec : orderedSpecs) {
            String perm = (spec.isReadable() ? "R" : "") + (spec.isWritable() ? "W" : "");
            if (spec.isFinancialReadOnly()) {
                perm = "R(财务只读)";
            }
            String filtersText = formatFilterNames(spec.getReadFilters());
            String writeText = spec.isWritable()
                    ? String.join("/", spec.getWriteActions()) + ": " + formatCompactWriteFields(spec.getWriteFields())
                    : "-";
            String desc = StrUtil.nullToEmpty(spec.getSummary());
            if (StrUtil.isNotBlank(spec.getDefaultStatusHint())) {
                desc = desc + "；" + spec.getDefaultStatusHint();
            }
            sb.append("| ").append(spec.getCode())
                    .append(" | ").append(StrUtil.nullToEmpty(spec.getLabel()))
                    .append(" | ").append(perm)
                    .append(" | ").append(StrUtil.nullToEmpty(spec.getModule()))
                    .append(" | ").append(filtersText.replace("|", "/"))
                    .append(" | ").append(writeText.replace("|", "/"))
                    .append(" | ").append(desc.replace("|", "/"))
                    .append(" |\n");
        }
        sb.append("\n> 提示：写入前可用 `erp_schema(resources=[...])` 查看完整字段、子表与 statusEnum 字典，并用 `erp_write(action='VALIDATE')` 做预校验。日期统一 `yyyy-MM-dd`；财务写操作物理禁止。\n");
        return sb.toString();
    }

    public String renderDetailMarkdown(List<ErpResourceSpec> specs) {
        if (CollUtil.isEmpty(specs)) {
            return renderIndexMarkdown();
        }
        StringBuilder sb = new StringBuilder();
        for (int idx = 0; idx < specs.size(); idx++) {
            ErpResourceSpec spec = specs.get(idx);
            if (idx > 0) {
                sb.append("\n---\n\n");
            }
            String rw = (spec.isReadable() ? "可读" : "")
                    + (spec.isReadable() && spec.isWritable() ? " / " : "")
                    + (spec.isWritable() ? "可写(" + String.join(",", spec.getWriteActions()) + ",VALIDATE)" : "只读");
            sb.append("## ").append(spec.getCode()).append("（").append(spec.getLabel()).append(" · ").append(rw).append("）\n");
            sb.append("- **摘要**：").append(StrUtil.nullToEmpty(spec.getSummary())).append("\n");
            if (StrUtil.isNotBlank(spec.getDefaultStatusHint())) {
                sb.append("- **落库状态与确认机制**：").append(spec.getDefaultStatusHint()).append("\n");
            }
            if (CollUtil.isNotEmpty(spec.getStatusEnum())) {
                sb.append("- **状态字典 (`statusEnum`)**：")
                        .append(spec.getStatusEnum().entrySet().stream()
                                .map(e -> "`" + e.getKey() + "`=" + e.getValue())
                                .collect(java.util.stream.Collectors.joining("，")))
                        .append("\n");
            }
            if (CollUtil.isNotEmpty(spec.getRules())) {
                sb.append("- **业务约束**：\n");
                for (String rule : spec.getRules()) {
                    sb.append("  - ").append(rule).append("\n");
                }
            }
            if (spec.isReadable()) {
                sb.append("\n### `erp_query` 可用过滤条件 (`filtersJson`)\n");
                if (CollUtil.isEmpty(spec.getReadFilters())) {
                    sb.append("- 无需额外 filters，仅通过顶层 `projectId` 筛选。\n");
                } else {
                    appendFieldTable(sb, spec.getReadFilters(), false);
                }
            }
            if (spec.isWritable()) {
                sb.append("\n### `erp_write` 可写字段白名单 (`recordsJson`)\n");
                appendFieldTable(sb, spec.getWriteFields(), true);
                if (CollUtil.isNotEmpty(spec.getItemFields())) {
                    String nestedKey = "WORK_LOG".equals(spec.getCode()) ? "overrides[]" : "items[]";
                    sb.append("\n### 子表明细字段 (`").append(nestedKey).append("`)\n");
                    appendFieldTable(sb, spec.getItemFields(), true);
                }
                if (StrUtil.isNotBlank(spec.getWriteExample())) {
                    sb.append("\n- **单行示例**：`").append(spec.getWriteExample()).append("`\n");
                }
            }
        }
        return sb.toString();
    }

    private void appendFieldTable(StringBuilder sb, List<ErpResourceSpec.FieldSpec> fields, boolean includeFlags) {
        if (CollUtil.isEmpty(fields)) {
            return;
        }
        if (includeFlags) {
            sb.append("| 字段名 | 类型 | 约束 | 枚举 | 说明 |\n");
            sb.append("| --- | --- | --- | --- | --- |\n");
        } else {
            sb.append("| 参数名 | 类型 | 枚举 | 说明 |\n");
            sb.append("| --- | --- | --- | --- |\n");
        }
        for (ErpResourceSpec.FieldSpec f : fields) {
            String enumText = CollUtil.isNotEmpty(f.getEnumValues()) ? String.join("/", f.getEnumValues()) : "-";
            if (includeFlags) {
                String constraint = formatRequiredConstraint(f);
                sb.append("| `").append(f.getName()).append("` | ")
                        .append(StrUtil.blankToDefault(f.getType(), "string")).append(" | ")
                        .append(constraint).append(" | ")
                        .append(enumText).append(" | ")
                        .append(StrUtil.nullToEmpty(f.getDesc()).replace("|", "/")).append(" |\n");
            } else {
                sb.append("| `").append(f.getName()).append("` | ")
                        .append(StrUtil.blankToDefault(f.getType(), "string")).append(" | ")
                        .append(enumText).append(" | ")
                        .append(StrUtil.nullToEmpty(f.getDesc()).replace("|", "/")).append(" |\n");
            }
        }
    }

    @SuppressWarnings("unchecked")
    private List<ErpResourceSpec> loadFromYaml() {
        ClassPathResource resource = new ClassPathResource(CONFIG_PATH);
        try (InputStream in = resource.getInputStream()) {
            Yaml yaml = new Yaml();
            Map<String, Object> root = yaml.load(in);
            if (root == null || !(root.get("resources") instanceof List<?> rawList)) {
                throw new IllegalStateException(CONFIG_PATH + " 缺少顶层 resources 列表");
            }
            List<ErpResourceSpec> list = new ArrayList<>(rawList.size());
            for (Object item : rawList) {
                if (item instanceof Map<?, ?> m) {
                    list.add(toResourceSpec((Map<String, Object>) m));
                }
            }
            return list;
        } catch (IOException ex) {
            throw new IllegalStateException("读取 " + CONFIG_PATH + " 失败：" + ex.getMessage(), ex);
        }
    }

    @SuppressWarnings("unchecked")
    private ErpResourceSpec toResourceSpec(Map<String, Object> m) {
        ErpResourceSpec spec = new ErpResourceSpec();
        spec.setCode(asString(m.get("code")));
        spec.setLabel(asString(m.get("label")));
        spec.setModule(asString(m.get("module")));
        spec.setSummary(asString(m.get("summary")));
        spec.setReadable(asBoolean(m.get("readable")));
        spec.setWritable(asBoolean(m.get("writable")));
        spec.setFinancialReadOnly(asBoolean(m.get("financialReadOnly")));
        spec.setReadPermissions(asStringList(m.get("readPermissions")));
        spec.setWriteActions(asStringList(m.get("writeActions")));
        spec.setCreatePermissions(asStringList(m.get("createPermissions")));
        spec.setUpdatePermissions(asStringList(m.get("updatePermissions")));
        spec.setDefaultStatusHint(asString(m.get("defaultStatusHint")));
        spec.setStatusEnum(asStringMap(m.get("statusEnum")));
        spec.setRules(asStringList(m.get("rules")));
        spec.setReadFilters(asFieldSpecs(m.get("readFilters")));
        spec.setWriteFields(asFieldSpecs(m.get("writeFields")));
        spec.setItemFields(asFieldSpecs(m.get("itemFields")));
        spec.setWriteExample(asString(m.get("writeExample")));
        return spec;
    }

    @SuppressWarnings("unchecked")
    private List<ErpResourceSpec.FieldSpec> asFieldSpecs(Object raw) {
        if (!(raw instanceof List<?> list)) {
            return Collections.emptyList();
        }
        List<ErpResourceSpec.FieldSpec> result = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item instanceof Map<?, ?> fm) {
                Map<String, Object> map = (Map<String, Object>) fm;
                ErpResourceSpec.FieldSpec fs = new ErpResourceSpec.FieldSpec();
                fs.setName(asString(map.get("name")));
                fs.setType(asString(map.get("type")));
                fs.setRequired(asBoolean(map.get("required")));
                fs.setCreateOnly(asBoolean(map.get("createOnly")));
                fs.setUpdateOnly(asBoolean(map.get("updateOnly")));
                String mode = asString(map.get("requiredMode"));
                if (StrUtil.isBlank(mode)) {
                    if (fs.isRequired()) {
                        mode = "REQUIRED";
                    } else if (fs.isUpdateOnly()) {
                        mode = "UPDATE_ONLY";
                    } else if (fs.isCreateOnly()) {
                        mode = "CREATE_ONLY";
                    } else {
                        mode = "OPTIONAL";
                    }
                } else {
                    mode = mode.trim().toUpperCase(Locale.ROOT);
                }
                fs.setRequiredMode(mode);
                fs.setEnumValues(asStringList(map.get("enumValues")));
                fs.setDesc(asString(map.get("desc")));
                result.add(fs);
            }
        }
        return result;
    }

    private String resolveRequiredMode(ErpResourceSpec.FieldSpec f) {
        if (StrUtil.isNotBlank(f.getRequiredMode())) {
            return f.getRequiredMode().trim().toUpperCase(Locale.ROOT);
        }
        if (f.isRequired()) {
            return "REQUIRED";
        }
        if (f.isUpdateOnly()) {
            return "UPDATE_ONLY";
        }
        return "OPTIONAL";
    }

    private String formatRequiredConstraint(ErpResourceSpec.FieldSpec f) {
        String mode = resolveRequiredMode(f);
        String constraint = switch (mode) {
            case "REQUIRED" -> "必填";
            case "CREATE_REQUIRED" -> "CREATE必填";
            case "CONDITIONAL" -> "条件必填";
            case "CREATE_ONLY" -> "仅CREATE";
            case "UPDATE_ONLY" -> "仅UPDATE";
            default -> "可选";
        };
        if (f.isCreateOnly() && !"CREATE_ONLY".equals(mode)) {
            constraint = constraint + "（仅CREATE）";
        }
        return constraint;
    }

    private boolean isPresent(Object rawVal) {
        if (rawVal == null) {
            return false;
        }
        if (rawVal instanceof String s) {
            return StrUtil.isNotBlank(s);
        }
        if (rawVal instanceof Collection<?> col) {
            return !col.isEmpty();
        }
        return true;
    }

    private boolean matchesEnum(List<String> enumValues, Object rawVal) {
        if (rawVal instanceof Collection<?> col) {
            for (Object item : col) {
                if (item == null || !matchesSingleEnum(enumValues, item)) {
                    return false;
                }
            }
            return true;
        }
        return matchesSingleEnum(enumValues, rawVal);
    }

    private boolean matchesSingleEnum(List<String> enumValues, Object item) {
        String text = String.valueOf(item).trim();
        for (String allowed : enumValues) {
            if (allowed != null && allowed.equalsIgnoreCase(text)) {
                return true;
            }
        }
        return false;
    }

    private String formatFilterNames(List<ErpResourceSpec.FieldSpec> filters) {
        if (CollUtil.isEmpty(filters)) {
            return "仅 projectId";
        }
        return filters.stream()
                .map(ErpResourceSpec.FieldSpec::getName)
                .filter(StrUtil::isNotBlank)
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private String formatCompactWriteFields(List<ErpResourceSpec.FieldSpec> fields) {
        if (CollUtil.isEmpty(fields)) {
            return "-";
        }
        return fields.stream()
                .filter(f -> f != null && StrUtil.isNotBlank(f.getName()))
                .map(f -> {
                    String mode = resolveRequiredMode(f);
                    if ("REQUIRED".equals(mode)) {
                        return f.getName() + "*";
                    }
                    if ("CREATE_REQUIRED".equals(mode) || "CONDITIONAL".equals(mode)) {
                        return f.getName() + "+";
                    }
                    return f.getName();
                })
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private Map<String, String> asStringMap(Object raw) {
        if (!(raw instanceof Map<?, ?> map)) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                result.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            }
        }
        return result;
    }

    private List<String> asStringList(Object raw) {
        if (!(raw instanceof List<?> list)) {
            return Collections.emptyList();
        }
        List<String> res = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item != null) {
                res.add(String.valueOf(item));
            }
        }
        return res;
    }

    private String asString(Object val) {
        return val == null ? null : String.valueOf(val);
    }

    private boolean asBoolean(Object val) {
        if (val instanceof Boolean b) {
            return b;
        }
        return val != null && Boolean.parseBoolean(String.valueOf(val));
    }

}
