package cn.iocoder.yudao.module.mcp.tool.gateway;

import lombok.Data;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 统一 MCP 资源契约描述（从 classpath:mcp/erp-resources.yml 加载）
 */
@Data
public class ErpResourceSpec {

    private String code;
    private String label;
    private String module;
    private String summary;
    private boolean readable;
    private boolean writable;
    private boolean financialReadOnly;

    private List<String> readPermissions = Collections.emptyList();
    private List<String> writeActions = Collections.emptyList();
    private List<String> createPermissions = Collections.emptyList();
    private List<String> updatePermissions = Collections.emptyList();

    private String defaultStatusHint;
    private Map<String, String> statusEnum = Collections.emptyMap();
    private List<String> rules = Collections.emptyList();
    private List<FieldSpec> readFilters = Collections.emptyList();
    private List<FieldSpec> writeFields = Collections.emptyList();
    private List<FieldSpec> itemFields = Collections.emptyList();
    private String writeExample;

    @Data
    public static class FieldSpec {
        private String name;
        private String type;
        private boolean required;
        private boolean createOnly;
        private boolean updateOnly;
        /**
         * 约束模式：REQUIRED / CREATE_REQUIRED / CONDITIONAL / UPDATE_ONLY / OPTIONAL
         */
        private String requiredMode;
        private List<String> enumValues = Collections.emptyList();
        private String desc;
    }

}
