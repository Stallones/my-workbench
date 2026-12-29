package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAudit;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIsoToolCallResultConverter;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * ERP MCP 统一三工具网关（唯一向外部与 LLM 暴露的 @Tool 入口）：
 * 1. erp_schema：按需查阅操作手册与可读写字段白名单
 * 2. erp_query：统一只读查询入口（通过 {@link McpResourceHandlerRegistry} 分发）
 * 3. erp_write：统一单条/批量直接写入入口（通过 {@link McpWritePipeline} 执行校验、幂等与逐行分发）
 */
@Component
@RequiredArgsConstructor
public class ErpGatewayTool {

    public static final int MAX_WRITE_ROWS = 100;

    private final ErpResourceCatalog catalog;
    private final SecurityFrameworkService securityFrameworkService;
    private final ObjectMapper objectMapper;
    private final McpResourceHandlerRegistry handlerRegistry;
    private final McpWritePipeline writePipeline;

    @Tool(name = "erp_schema",
            resultConverter = McpIsoToolCallResultConverter.class,
            description = "查阅 ERP MCP 操作手册与可读写字段白名单。不传参或传 ['INDEX'] 返回全部资源索引目录（含服务端当前日期 serverDate、可用过滤参数、可写字段与全局契约）；传入具体资源名（如 ['WORKER','REIMBURSE']）返回精确字段、statusEnum 字典、业务约束与 JSON 示例。")
    @McpAudit(toolName = "erp_schema", module = "GENERAL", actionType = "READ", bizType = "SCHEMA")
    public McpToolResult erpSchema(
            @ToolParam(required = false, description = "待查询的资源代码列表，如 ['WORKER','REIMBURSE','PURCHASE_IN']；留空返回全部资源目录")
            List<String> resources) {
        McpAuditContext.setModule("GENERAL");
        McpAuditContext.setActionType("READ");

        boolean wantIndex = CollUtil.isEmpty(resources) || resources.stream()
                .filter(StrUtil::isNotBlank)
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .anyMatch(s -> "ALL".equals(s) || "INDEX".equals(s));

        if (wantIndex) {
            List<ErpResourceSpec> all = catalog.listAll();
            List<Map<String, Object>> summaryList = new ArrayList<>(all.size());
            for (ErpResourceSpec spec : all) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("code", spec.getCode());
                item.put("label", spec.getLabel());
                item.put("module", spec.getModule());
                item.put("readable", spec.isReadable());
                item.put("writable", spec.isWritable());
                item.put("financialReadOnly", spec.isFinancialReadOnly());
                item.put("defaultStatusHint", StrUtil.nullToEmpty(spec.getDefaultStatusHint()));
                if (CollUtil.isNotEmpty(spec.getStatusEnum())) {
                    item.put("statusEnum", spec.getStatusEnum());
                }
                if (spec.isReadable()) {
                    item.put("readFilters", spec.getReadFilters().stream()
                            .map(ErpResourceSpec.FieldSpec::getName)
                            .toList());
                }
                if (spec.isWritable()) {
                    item.put("writeActions", spec.getWriteActions());
                    item.put("writeFields", spec.getWriteFields().stream()
                            .map(f -> f.getName() + (f.isRequired() ? "*" : ("CREATE_REQUIRED".equals(f.getRequiredMode()) || "CONDITIONAL".equals(f.getRequiredMode()) ? "+" : "")))
                            .toList());
                }
                summaryList.add(item);
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("total", all.size());
            data.put("serverDate", LocalDate.now().toString());
            data.put("conventions", catalog.buildConventionsMap());
            data.put("resources", summaryList);
            data.put("markdown", catalog.renderIndexMarkdown());
            return McpToolResult.ok(
                    "已返回全部 " + all.size() + " 个 ERP 资源目录（含过滤字段、状态字典与写入契约）；写入前可传 resources=['资源名'] 获取完整细节",
                    new McpToolResult.BizRef("SCHEMA", null, "INDEX"),
                    data);
        }

        List<ErpResourceSpec> matched = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        List<String> missing = new ArrayList<>();
        for (String raw : resources) {
            if (StrUtil.isBlank(raw)) {
                continue;
            }
            String code = raw.trim().toUpperCase(Locale.ROOT);
            if (!seen.add(code)) {
                continue;
            }
            ErpResourceSpec spec = catalog.get(code);
            if (spec != null) {
                matched.add(spec);
            } else {
                missing.add(code);
            }
        }

        if (matched.isEmpty()) {
            return McpToolResult.validationError(
                    "未找到指定资源定义：" + String.join(", ", missing) + "；请不传参调用 erp_schema 查看完整目录");
        }

        ErpResourceSpec primary = matched.get(0);
        McpAuditContext.setModule(primary.getModule());
        McpAuditContext.setBizRef(primary.getCode(), null, null);

        Map<String, Object> specsMap = new LinkedHashMap<>();
        for (ErpResourceSpec spec : matched) {
            specsMap.put(spec.getCode(), spec);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("serverDate", LocalDate.now().toString());
        data.put("resources", specsMap);
        data.put("markdown", catalog.renderDetailMarkdown(matched));

        List<String> warnings = missing.isEmpty()
                ? Collections.emptyList()
                : List.of("以下资源未在目录中定义：" + String.join(", ", missing));
        return McpToolResult.ok(
                "已返回 " + matched.size() + " 个资源的操作手册与字段白名单",
                new McpToolResult.BizRef(primary.getCode(), null, null),
                data,
                warnings);
    }

    @Tool(name = "erp_query",
            resultConverter = McpIsoToolCallResultConverter.class,
            description = "统一只读查询 ERP 业务数据、主数据（空过滤默认 LIST 分页浏览；带关键字按别名消歧）、工种字典 WORK_TYPE、每日打卡候选人与财务只读台账。所有列表统一返回 data.items/total/pageNo/pageSize，日期统一 yyyy-MM-dd。")
    @McpAudit(toolName = "erp_query", module = "GENERAL", actionType = "READ", bizType = "QUERY")
    public McpToolResult erpQuery(
            @ToolParam(description = "资源名称，如 MEMORY/PROJECT/PRICING_ITEM/WAREHOUSE/WORKER/TEAM/WORK_TYPE/SUPPLIER/CATALOG/MACHINE/CHECKIN_CANDIDATE/WORK_LOG/MEAL_RECORD/MEAL_SETTLEMENT/ATTENDANCE_MEAL_MATRIX/REIMBURSE/STOCK/PURCHASE_ORDER/PURCHASE_IN/OWNER_SUPPLIED_IN/OWNER_RETURN/MACHINE_SHIFT/DAILY_MEASURE/CHANGE_ORDER/MEASUREMENT/CONSTRUCTION_LOG/FINANCE_OVERVIEW/PAYABLE/RECEIVABLE/OVERVIEW_TODO")
            String resource,
            @ToolParam(required = false, description = "项目编号（多项目按项目筛选）")
            Long projectId,
            @ToolParam(required = false, description = "过滤条件，同时支持 JSON 对象或 JSON 字符串，如 {\"keyword\":\"老王\"} 或 {\"status\":10,\"startDate\":\"2026-11-01\"}")
            JsonNode filtersJson,
            @ToolParam(required = false, description = "页码，默认 1")
            Integer pageNo,
            @ToolParam(required = false, description = "每页条数，默认 20，最大 100")
            Integer pageSize) {
        if (StrUtil.isBlank(resource)) {
            return McpToolResult.validationError("查询资源 resource 不能为空，请先调用 erp_schema 查看目录");
        }
        String res = resource.trim().toUpperCase(Locale.ROOT);
        ErpResourceSpec spec = catalog.get(res);
        if (spec == null) {
            return McpToolResult.validationError("不支持的查询资源：" + resource + "，请先调用 erp_schema 查看目录");
        }

        McpAuditContext.setModule(spec.getModule());
        McpAuditContext.setActionType("READ");
        McpAuditContext.setBizRef(spec.getCode(), null, null);
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }

        if (!spec.isReadable()) {
            return McpToolResult.validationError("资源 " + res + " 仅支持写入，不支持 erp_query 只读查询");
        }

        Map<String, Object> filters;
        try {
            filters = McpGatewayPayloadSupport.parseJsonObject(objectMapper, filtersJson, "filtersJson");
        } catch (IllegalArgumentException ex) {
            return McpToolResult.validationError(ex.getMessage());
        }

        // 先校验权限，确保越权拦截 100% 触发 FORBIDDEN 并记入审计日志
        requireAllPermissions(spec.getReadPermissions());
        if ("STOCK".equals(res) && "ALL".equalsIgnoreCase(McpToolSupport.toStr(filters.get("queryType")))) {
            McpToolSupport.requirePermission(securityFrameworkService, "erp:purchase-in:query");
        }

        List<String> filterErrors = catalog.validateFilterKeys(spec, filters);
        if (!filterErrors.isEmpty()) {
            return McpToolResult.validationError(String.join("；", filterErrors));
        }

        McpResourceHandler handler = handlerRegistry.findReadHandler(res);
        if (handler == null) {
            return McpToolResult.validationError("未实现的查询资源：" + res);
        }
        return handler.query(res, projectId, filters, pageNo, pageSize);
    }

    @Tool(name = "erp_write",
            resultConverter = McpIsoToolCallResultConverter.class,
            description = "统一写入 ERP 业务单据/草稿/停用态主数据与项目记忆（单条或 1~100 条数组，逐行独立直写无批次事务回滚；支持 action=VALIDATE 做 dry-run 预校验）。严禁任何财务写入、审批、作废与资金过账；调用前请先用 erp_schema 查询字段白名单。")
    @McpAudit(toolName = "erp_write", module = "GENERAL", actionType = "WRITE", bizType = "WRITE")
    public McpToolResult erpWrite(
            @ToolParam(description = "资源名称，如 MEMORY/WORKER/TEAM/SUPPLIER/CATALOG/MACHINE/WORK_LOG/MEAL_RECORD/REIMBURSE/PURCHASE_ORDER（PURCHASE_IN 为 deprecated 兼容别名）/OWNER_SUPPLIED_IN/OWNER_RETURN/MACHINE_SHIFT/DAILY_MEASURE/CHANGE_ORDER/CONSTRUCTION_LOG")
            String resource,
            @ToolParam(required = false, description = "写动作：CREATE（默认）/ UPDATE / UPSERT / VALIDATE（dry-run 预校验不落库）")
            String action,
            @ToolParam(required = false, description = "默认项目编号（自动补齐记录内缺省的 projectId / scope）")
            Long projectId,
            @ToolParam(description = "待写入记录，同时支持 JSON 对象、JSON 对象数组或 JSON 字符串（1~100 条）")
            JsonNode recordsJson,
            @ToolParam(required = false, description = "幂等键（非 VALIDATE 写操作必填，最长 128 字符且不得包含控制字符；同工具同键绑定请求参数，重复提交返回原单结果，同键改参数或并发重复会被拒绝）")
            String idempotencyKey) {
        return erpWrite(resource, action, projectId, recordsJson, idempotencyKey, false);
    }

    /**
     * 供进程内 Agent 调用的写入入口；compactReceipt=true 时采购写入仅返回瘦身回执。
     */
    public McpToolResult erpWrite(String resource,
                                  String action,
                                  Long projectId,
                                  JsonNode recordsJson,
                                  String idempotencyKey,
                                  boolean compactReceipt) {
        return writePipeline.execute(resource, action, projectId, recordsJson,
                idempotencyKey, compactReceipt);
    }

    private void requireAllPermissions(List<String> permissions) {
        if (CollUtil.isEmpty(permissions)) {
            return;
        }
        for (String perm : permissions) {
            if (StrUtil.isNotBlank(perm)) {
                McpToolSupport.requirePermission(securityFrameworkService, perm);
            }
        }
    }

}
