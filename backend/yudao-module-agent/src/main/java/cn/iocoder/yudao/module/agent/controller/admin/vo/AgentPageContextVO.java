package cn.iocoder.yudao.module.agent.controller.admin.vo;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Schema(description = "管理后台 - Agent 对话页面上下文（仅作只读参考）")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = false)
public class AgentPageContextVO {

    public static final int MAX_RAW_JSON_LENGTH = 500;
    public static final int MAX_ROUTE_PATH_LENGTH = 120;
    public static final int MAX_ROUTE_TITLE_LENGTH = 80;
    public static final int MAX_DOC_TYPE_LENGTH = 40;
    public static final int MAX_DOC_NO_LENGTH = 64;

    private static final Pattern ROUTE_PATH_PATTERN = Pattern.compile("^[A-Za-z0-9/_-]+$");
    private static final Pattern DOC_TYPE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]+$");
    private static final Pattern CONTROL_CHAR_PATTERN = Pattern.compile("[\\r\\n\\t\\x00-\\x1F\\x7F]");

    private static final String PREFIX_HEADER = "[当前页面上下文（仅作只读参考，不替代 RBAC 权限与工具实查结果）]";

    @Schema(description = "前端路由路径")
    private String routePath;

    @Schema(description = "页面标题")
    private String routeTitle;

    @Schema(description = "当前单据类型")
    private String docType;

    @Schema(description = "当前单据 ID")
    private Long docId;

    @Schema(description = "当前单据编号")
    private String docNo;

    /**
     * 严格解析并校验前端传入的 pageContext JSON 字符串。
     * <ul>
     *   <li>rawJson 为 null 或全空白时返回 null（保持向后兼容）。</li>
     *   <li>总长度超过 500 字符、含未知字段、格式非法或字段越界时抛出参数异常。</li>
     * </ul>
     */
    public static AgentPageContextVO parseAndValidate(String rawJson, ObjectMapper objectMapper) {
        if (StrUtil.isBlank(rawJson)) {
            return null;
        }
        if (rawJson.length() > MAX_RAW_JSON_LENGTH) {
            throw invalidParamException("pageContext 长度不能超过 {} 个字符", MAX_RAW_JSON_LENGTH);
        }
        ObjectMapper mapper = objectMapper != null ? objectMapper : new ObjectMapper();
        AgentPageContextVO ctx;
        try {
            ctx = mapper.readerFor(AgentPageContextVO.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .without(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                    .readValue(rawJson);
        } catch (JsonProcessingException ex) {
            throw invalidParamException("pageContext 格式无效或包含未允许字段");
        }
        if (ctx == null) {
            return null;
        }
        ctx.validate();
        return ctx;
    }

    public void validate() {
        if (routePath != null && !routePath.isEmpty()) {
            if (routePath.length() > MAX_ROUTE_PATH_LENGTH
                    || !routePath.startsWith("/")
                    || !ROUTE_PATH_PATTERN.matcher(routePath).matches()) {
                throw invalidParamException("pageContext.routePath 格式无效");
            }
        }
        if (routeTitle != null && !routeTitle.isEmpty()) {
            if (routeTitle.length() > MAX_ROUTE_TITLE_LENGTH
                    || CONTROL_CHAR_PATTERN.matcher(routeTitle).find()) {
                throw invalidParamException("pageContext.routeTitle 格式无效");
            }
        }
        if (docType != null && !docType.isEmpty()) {
            if (docType.length() > MAX_DOC_TYPE_LENGTH
                    || !DOC_TYPE_PATTERN.matcher(docType).matches()) {
                throw invalidParamException("pageContext.docType 格式无效");
            }
        }
        if (docId != null && docId <= 0) {
            throw invalidParamException("pageContext.docId 必须大于 0");
        }
        if (docNo != null && !docNo.isEmpty()) {
            if (docNo.length() > MAX_DOC_NO_LENGTH
                    || CONTROL_CHAR_PATTERN.matcher(docNo).find()) {
                throw invalidParamException("pageContext.docNo 格式无效");
            }
        }
    }

    public boolean isEmpty() {
        return StrUtil.isBlank(routePath)
                && StrUtil.isBlank(routeTitle)
                && StrUtil.isBlank(docType)
                && docId == null
                && StrUtil.isBlank(docNo);
    }

    /**
     * 生成只读页面上下文前缀块，仅在送入 LLM 的用户消息前拼接，不写入数据库历史与系统提示词。
     */
    public String formatReadOnlyPrefixBlock() {
        if (isEmpty()) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        lines.add(PREFIX_HEADER);
        if (StrUtil.isNotBlank(routePath)) {
            lines.add("- 页面路径: " + routePath);
        }
        if (StrUtil.isNotBlank(routeTitle)) {
            lines.add("- 页面名称: " + routeTitle);
        }
        List<String> docParts = new ArrayList<>();
        if (StrUtil.isNotBlank(docType)) {
            docParts.add(docType);
        }
        if (StrUtil.isNotBlank(docNo)) {
            docParts.add(docNo);
        }
        if (docId != null) {
            docParts.add("(#" + docId + ")");
        }
        if (!docParts.isEmpty()) {
            lines.add("- 当前单据: " + String.join(" ", docParts));
        }
        return String.join("\n", lines);
    }

}
