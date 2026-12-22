package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * ERP MCP 网关参数解析与转换辅助工具（供网关入口、写入流水线与资源处理器复用）
 */
public final class McpGatewayPayloadSupport {

    private McpGatewayPayloadSupport() {
    }

    public static Map<String, Object> parseJsonObject(ObjectMapper objectMapper, Object raw, String fieldName) {
        if (raw == null) {
            return Collections.emptyMap();
        }
        if (raw instanceof Map<?, ?> rawMap) {
            Map<String, Object> res = new LinkedHashMap<>(rawMap.size());
            for (Map.Entry<?, ?> e : rawMap.entrySet()) {
                if (e.getKey() != null) {
                    res.put(String.valueOf(e.getKey()), e.getValue());
                }
            }
            return res;
        }
        try {
            JsonNode node;
            if (raw instanceof JsonNode jn) {
                node = jn.isTextual() ? (StrUtil.isBlank(jn.asText()) ? null : objectMapper.readTree(jn.asText())) : jn;
            } else if (raw instanceof String s) {
                if (StrUtil.isBlank(s)) {
                    return Collections.emptyMap();
                }
                node = objectMapper.readTree(s);
            } else {
                node = objectMapper.valueToTree(raw);
            }
            if (node == null || node.isNull()) {
                return Collections.emptyMap();
            }
            if (!node.isObject()) {
                throw new IllegalArgumentException(fieldName + " 必须是 JSON 对象或 JSON 对象字符串");
            }
            Map<String, Object> parsed = objectMapper.convertValue(node, new TypeReference<LinkedHashMap<String, Object>>() {});
            return parsed != null ? parsed : Collections.emptyMap();
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException(fieldName + " 不是合法的 JSON 对象：" + ex.getMessage());
        }
    }

    public static List<Map<String, Object>> parseRecordsJson(ObjectMapper objectMapper, Object raw, int maxRows) {
        if (raw == null) {
            throw new IllegalArgumentException("recordsJson 不能为空");
        }
        JsonNode root;
        try {
            if (raw instanceof JsonNode jn) {
                root = jn.isTextual() ? (StrUtil.isBlank(jn.asText()) ? null : objectMapper.readTree(jn.asText())) : jn;
            } else if (raw instanceof String s) {
                if (StrUtil.isBlank(s)) {
                    throw new IllegalArgumentException("recordsJson 不能为空");
                }
                root = objectMapper.readTree(s);
            } else {
                root = objectMapper.valueToTree(raw);
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("recordsJson 不是合法的 JSON 格式：" + ex.getMessage());
        }
        if (root == null || root.isNull()) {
            throw new IllegalArgumentException("recordsJson 不能为空");
        }
        if (root.isObject()) {
            Map<String, Object> single = objectMapper.convertValue(root, new TypeReference<LinkedHashMap<String, Object>>() {});
            return List.of(single != null ? single : new LinkedHashMap<>());
        }
        if (!root.isArray()) {
            throw new IllegalArgumentException("recordsJson 必须是 JSON 对象或 JSON 数组");
        }
        if (root.isEmpty()) {
            throw new IllegalArgumentException("recordsJson 至少需要包含 1 条记录");
        }
        if (root.size() > maxRows) {
            throw new IllegalArgumentException("单次最多支持写入 " + maxRows + " 条记录，当前传入 " + root.size() + " 条");
        }
        List<Map<String, Object>> rows = new ArrayList<>(root.size());
        for (int i = 0; i < root.size(); i++) {
            JsonNode itemNode = root.get(i);
            if (itemNode == null || !itemNode.isObject()) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 条记录必须是 JSON 对象");
            }
            Map<String, Object> row = objectMapper.convertValue(itemNode, new TypeReference<LinkedHashMap<String, Object>>() {});
            rows.add(row != null ? row : new LinkedHashMap<>());
        }
        return rows;
    }

    public static List<String> toStringList(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof List<?> list) {
            List<String> res = new ArrayList<>(list.size());
            for (Object item : list) {
                if (item != null) {
                    res.add(String.valueOf(item));
                }
            }
            return res;
        }
        return null;
    }

    public static <T> List<T> convertList(ObjectMapper objectMapper, Object raw, TypeReference<List<T>> typeRef) {
        if (raw == null) {
            return null;
        }
        return objectMapper.convertValue(raw, typeRef);
    }

    public static String writeJsonSafe(ObjectMapper objectMapper, Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            throw new IllegalArgumentException("JSON 序列化失败：" + ex.getMessage(), ex);
        }
    }

    public static List<String> parseFieldsFilter(Object raw) {
        if (raw == null) {
            return Collections.emptyList();
        }
        if (raw instanceof List<?> list) {
            return list.stream()
                    .filter(Objects::nonNull)
                    .map(String::valueOf)
                    .map(String::trim)
                    .filter(StrUtil::isNotBlank)
                    .toList();
        }
        String text = String.valueOf(raw).trim();
        if (StrUtil.isBlank(text)) {
            return Collections.emptyList();
        }
        return Arrays.stream(text.split(","))
                .map(String::trim)
                .filter(StrUtil::isNotBlank)
                .toList();
    }

}
