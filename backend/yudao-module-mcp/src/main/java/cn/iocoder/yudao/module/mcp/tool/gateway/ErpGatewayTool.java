package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAudit;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIsoToolCallResultConverter;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.FinanceQueryTool;
import cn.iocoder.yudao.module.mcp.tool.LaborCheckInTool;
import cn.iocoder.yudao.module.mcp.tool.MachineAndEngineeringTool;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.MemoryAndMasterTool;
import cn.iocoder.yudao.module.mcp.tool.OwnerSuppliedTool;
import cn.iocoder.yudao.module.mcp.tool.PurchaseAndStockTool;
import cn.iocoder.yudao.module.mcp.tool.ReimburseTool;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * ERP MCP 统一三工具网关（唯一向外部与 LLM 暴露的 @Tool 入口）：
 * 1. erp_schema：按需查阅操作手册与可读写字段白名单
 * 2. erp_query：统一只读查询入口
 * 3. erp_write：统一单条/批量直接写入入口（逐行独立直写、无批次事务回滚、默认停用/草稿态由页面人工确认）
 */
@Component
@RequiredArgsConstructor
public class ErpGatewayTool {

    public static final int MAX_WRITE_ROWS = 100;

    private final ErpResourceCatalog catalog;
    private final SecurityFrameworkService securityFrameworkService;
    private final McpIdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;
    private final MemoryAndMasterTool memoryAndMasterTool;
    private final LaborCheckInTool laborCheckInTool;
    private final ReimburseTool reimburseTool;
    private final PurchaseAndStockTool purchaseAndStockTool;
    private final OwnerSuppliedTool ownerSuppliedTool;
    private final MachineAndEngineeringTool machineAndEngineeringTool;
    private final FinanceQueryTool financeQueryTool;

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
            @ToolParam(description = "资源名称，如 MEMORY/PROJECT/WORKER/TEAM/WORK_TYPE/SUPPLIER/CATALOG/MACHINE/CHECKIN_CANDIDATE/WORK_LOG/REIMBURSE/STOCK/PURCHASE_ORDER/PURCHASE_IN/CONSTRUCTION_LOG/FINANCE_OVERVIEW/PAYABLE/RECEIVABLE")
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
            filters = parseJsonObject(filtersJson, "filtersJson");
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

        return switch (res) {
            case "MEMORY" -> {
                String scope = StrUtil.trimToNull(McpToolSupport.toStr(filters.get("scope")));
                if (scope == null && projectId != null) {
                    scope = "project-" + projectId;
                }
                yield memoryAndMasterTool.erpMemoryRead(scope);
            }
            case "PROJECT", "PRICING_ITEM", "WAREHOUSE", "WORK_TYPE", "WORKER", "TEAM", "SUPPLIER", "CATALOG", "MACHINE" ->
                    memoryAndMasterTool.erpSearchEntities(res, filters, projectId, pageNo, pageSize);
            case "CHECKIN_CANDIDATE" ->
                    laborCheckInTool.erpGetCheckinCandidates(
                            projectId,
                            McpToolSupport.toStr(filters.get("workDate")),
                            pageNo,
                            pageSize);
            case "WORK_LOG" -> laborCheckInTool.erpQueryWorkLogs(
                    projectId,
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    McpToolSupport.toLong(filters.get("workerId")),
                    McpToolSupport.toInteger(filters.get("status")),
                    pageNo,
                    pageSize);
            case "REIMBURSE" -> reimburseTool.erpQueryReimburses(
                    projectId,
                    McpToolSupport.toStr(filters.get("claimantName")),
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toStr(filters.get("expenseCategory")),
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    pageNo,
                    pageSize);
            case "STOCK" -> purchaseAndStockTool.erpQueryStockAndPurchases(
                    projectId,
                    filters,
                    StrUtil.blankToDefault(McpToolSupport.toStr(filters.get("queryType")), "STOCK"),
                    pageNo,
                    pageSize);
            case "PURCHASE_ORDER" -> purchaseAndStockTool.erpQueryStockAndPurchases(
                    projectId,
                    filters,
                    "PURCHASE_ORDER",
                    pageNo,
                    pageSize);
            case "PURCHASE_IN" -> purchaseAndStockTool.erpQueryStockAndPurchases(
                    projectId,
                    filters,
                    "PURCHASE_IN",
                    pageNo,
                    pageSize);
            case "CONSTRUCTION_LOG" -> machineAndEngineeringTool.erpQueryConstructionLogs(
                    projectId,
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    McpToolSupport.toStr(filters.get("logNo")),
                    McpToolSupport.toStr(filters.get("keyword")),
                    pageNo,
                    pageSize);
            case "FINANCE_OVERVIEW" -> financeQueryTool.erpQueryProjectFinanceOverview(
                    projectId,
                    parseFieldsFilter(filters.get("fields")),
                    McpToolSupport.toInteger(filters.get("recentCostLimit")));
            case "PAYABLE" -> financeQueryTool.erpQueryPayablesAndReceivables(
                    projectId,
                    McpToolSupport.toLong(filters.get("supplierId")),
                    "PAYABLE",
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toStr(filters.get("sourceType")),
                    null,
                    null,
                    null,
                    pageNo,
                    pageSize);
            case "RECEIVABLE" -> financeQueryTool.erpQueryPayablesAndReceivables(
                    projectId,
                    null,
                    "RECEIVABLE",
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toStr(filters.get("sourceType")),
                    McpToolSupport.toLong(filters.get("customerId")),
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    pageNo,
                    pageSize);
            default -> McpToolResult.validationError("未实现的查询资源：" + res);
        };
    }

    @Tool(name = "erp_write",
            resultConverter = McpIsoToolCallResultConverter.class,
            description = "统一写入 ERP 业务单据/草稿/停用态主数据与项目记忆（单条或 1~100 条数组，逐行独立直写无批次事务回滚；支持 action=VALIDATE 做 dry-run 预校验）。严禁任何财务写入、审批、作废与资金过账；调用前请先用 erp_schema 查询字段白名单。")
    @McpAudit(toolName = "erp_write", module = "GENERAL", actionType = "WRITE", bizType = "WRITE")
    public McpToolResult erpWrite(
            @ToolParam(description = "资源名称，如 MEMORY/WORKER/TEAM/SUPPLIER/CATALOG/MACHINE/WORK_LOG/REIMBURSE/PURCHASE_IN/OWNER_SUPPLIED_IN/OWNER_RETURN/MACHINE_SHIFT/DAILY_MEASURE/CHANGE_ORDER/CONSTRUCTION_LOG")
            String resource,
            @ToolParam(required = false, description = "写动作：CREATE（默认）/ UPDATE / UPSERT / VALIDATE（dry-run 预校验不落库）")
            String action,
            @ToolParam(required = false, description = "默认项目编号（自动补齐记录内缺省的 projectId / scope）")
            Long projectId,
            @ToolParam(description = "待写入记录，同时支持 JSON 对象、JSON 对象数组或 JSON 字符串（1~100 条）")
            JsonNode recordsJson,
            @ToolParam(required = false, description = "幂等键（非 VALIDATE 写操作必填，最长 128 字符且不得包含控制字符；同工具同键绑定请求参数，重复提交返回原单结果，同键改参数或并发重复会被拒绝）")
            String idempotencyKey) {
        String act = StrUtil.blankToDefault(action, "CREATE").trim().toUpperCase(Locale.ROOT);
        boolean validateOnly = "VALIDATE".equals(act);

        if (StrUtil.isBlank(resource)) {
            return McpToolResult.validationError("写入资源 resource 不能为空，请先调用 erp_schema 查看目录");
        }
        String res = resource.trim().toUpperCase(Locale.ROOT);
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }

        // 1. 财务红线物理硬拦截（优先于一切解析与校验）
        if (catalog.isForbiddenFinancialResource(res)) {
            McpAuditContext.setModule("FINANCE_QUERY");
            McpAuditContext.setActionType("WRITE");
            McpAuditContext.setBizRef(res, null, null);
            throw new AccessDeniedException("财务写入、审批与资金过账操作禁止通过 AI 执行：" + res);
        }

        ErpResourceSpec spec = catalog.get(res);
        if (spec == null) {
            return McpToolResult.validationError("不支持的写入资源：" + resource + "，请先调用 erp_schema 查看允许的资源目录");
        }

        McpAuditContext.setModule(spec.getModule());
        McpAuditContext.setActionType(validateOnly ? "VALIDATE" : ("MEMORY".equals(res) ? "MEMORY" : "WRITE"));
        McpAuditContext.setBizRef(spec.getCode(), null, null);

        if (!spec.isWritable()) {
            if (spec.isFinancialReadOnly()) {
                throw new AccessDeniedException("财务只读资源禁止通过 AI 写入：" + res);
            }
            return McpToolResult.validationError("资源 " + res + " 为只读资源，不支持 erp_write");
        }
        if (!validateOnly && CollUtil.isNotEmpty(spec.getWriteActions()) && !spec.getWriteActions().contains(act)) {
            if ("CREATE".equals(act) && spec.getWriteActions().contains("UPSERT")) {
                act = "UPSERT";
            } else {
                return McpToolResult.validationError(
                        "资源 " + res + " 不支持写动作 " + act + "（支持：" + String.join(", ", spec.getWriteActions()) + "，或 VALIDATE）");
            }
        }

        // 显式 CREATE / UPDATE / MEMORY 前置权限校验
        if (!validateOnly) {
            if ("MEMORY".equals(res)) {
                requireAllPermissions(spec.getUpdatePermissions());
            } else if ("CREATE".equals(act)) {
                requireAllPermissions(spec.getCreatePermissions());
            } else if ("UPDATE".equals(act)) {
                requireAllPermissions(spec.getUpdatePermissions());
            }
        }

        List<Map<String, Object>> rows;
        try {
            rows = parseRecordsJson(recordsJson);
        } catch (IllegalArgumentException ex) {
            return McpToolResult.validationError(ex.getMessage());
        }

        if (validateOnly) {
            return executeValidateDryRun(spec, res, projectId, rows);
        }
        if (StrUtil.isBlank(idempotencyKey)) {
            return McpToolResult.validationError(
                    "非 VALIDATE 写操作必须提供 idempotencyKey，用于防止超时重试或并发请求重复建单");
        }

        // 单条请求透传业务工具的完整语义（包括 NEED_CONFIRM / AMBIGUOUS / VALIDATION_ERROR / bizRef）
        if (rows.size() == 1) {
            Map<String, Object> row = rows.get(0);
            String rowAct = resolveRowAction(spec, act, row);
            enforceRowPermission(spec, res, rowAct);

            List<String> rowErrors = validateRowWithCatalog(spec, rowAct, row);
            if (!rowErrors.isEmpty()) {
                return McpToolResult.validationError(String.join("；", rowErrors));
            }
            WriteReservation reservation = reserveWriteIfRequested(res, act, projectId, rows, idempotencyKey);
            if (reservation != null && reservation.hit()) {
                return reservation.cachedResult();
            }
            McpToolResult singleResult = executeSingleWrite(res, rowAct, projectId, row, null);
            return finishWriteReservation(reservation, singleResult, false);
        }

        WriteReservation reservation = reserveWriteIfRequested(res, act, projectId, rows, idempotencyKey);
        if (reservation != null && reservation.hit()) {
            return reservation.cachedResult();
        }

        // 多条请求逐行独立直接写入（无批次事务回滚，允许部分成功）
        List<Long> createdIds = new ArrayList<>();
        List<Map<String, Object>> rowResults = new ArrayList<>(rows.size());
        List<Map<String, Object>> rowErrors = new ArrayList<>();
        int failedCount = 0;
        int ambiguousCount = 0;
        boolean runtimeFailure = false;
        String firstBizNo = null;
        Long effectiveProjectId = projectId;

        for (int i = 0; i < rows.size(); i++) {
            int rowIndex = i + 1;
            Map<String, Object> row = rows.get(i);
            String rowAct = resolveRowAction(spec, act, row);
            enforceRowPermission(spec, res, rowAct);

            List<String> whitelistErrors = validateRowWithCatalog(spec, rowAct, row);
            if (!whitelistErrors.isEmpty()) {
                failedCount++;
                rowErrors.add(errorEntry(rowIndex, String.join("；", whitelistErrors)));
                rowResults.add(failedRowItem(rowIndex, String.join("；", whitelistErrors)));
                continue;
            }

            try {
                McpToolResult rowRes = executeSingleWrite(res, rowAct, projectId, row, null);
                if (rowRes != null && McpToolResult.STATUS_OK.equals(rowRes.getStatus())) {
                    Long bizId = rowRes.getBizRef() != null ? rowRes.getBizRef().getBizId() : null;
                    if (bizId != null) {
                        createdIds.add(bizId);
                    }
                    if (firstBizNo == null && rowRes.getBizRef() != null && StrUtil.isNotBlank(rowRes.getBizRef().getBizNo())) {
                        firstBizNo = rowRes.getBizRef().getBizNo();
                    }
                    if (effectiveProjectId == null) {
                        effectiveProjectId = McpToolSupport.toLong(row.get("projectId"));
                    }
                    Map<String, Object> okItem = new LinkedHashMap<>();
                    okItem.put("rowIndex", rowIndex);
                    okItem.put("status", "OK");
                    okItem.put("id", bizId);
                    okItem.put("summary", rowRes.getSummary());
                    rowResults.add(okItem);
                } else {
                    failedCount++;
                    String msg = rowRes != null ? StrUtil.blankToDefault(rowRes.getSummary(), rowRes.getStatus()) : "行写入失败";
                    rowErrors.add(errorEntry(rowIndex, msg));
                    rowResults.add(failedRowItem(rowIndex, msg));
                }
            } catch (AccessDeniedException denied) {
                throw denied;
            } catch (RuntimeException ex) {
                failedCount++;
                ambiguousCount++;
                runtimeFailure = true;
                String msg = "执行异常，写入结果不确定："
                        + StrUtil.blankToDefault(ex.getMessage(), "系统异常")
                        + "；严禁换新幂等键直接重试，请先按业务字段人工核对";
                rowErrors.add(errorEntry(rowIndex, msg));
                rowResults.add(ambiguousRowItem(rowIndex, msg));
            }
        }

        if (effectiveProjectId != null) {
            McpAuditContext.setProjectId(effectiveProjectId);
        }

        int successCount = rows.size() - failedCount;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("resource", res);
        data.put("action", act);
        data.put("totalCount", rows.size());
        data.put("successCount", successCount);
        data.put("failedCount", failedCount);
        data.put("ambiguousCount", ambiguousCount);
        data.put("createdIds", createdIds);
        data.put("rowResults", rowResults);
        data.put("rowErrors", rowErrors);

        if (successCount == 0) {
            if (ambiguousCount > 0) {
                McpToolResult ambiguousResult = McpToolResult.builder()
                        .status(McpToolResult.STATUS_AMBIGUOUS)
                        .errorCode("AMBIGUOUS")
                        .summary(String.format("批量写入结果不确定（%s）：共 %d 行，%d 行执行异常且可能已落库；严禁换新幂等键重试，请先人工核对",
                                res, rows.size(), ambiguousCount))
                        .data(data)
                        .build();
                return finishWriteReservation(reservation, ambiguousResult, true);
            }
            McpToolResult failedResult = McpToolResult.builder()
                    .status(McpToolResult.STATUS_VALIDATION_ERROR)
                    .errorCode("VALIDATION_ERROR")
                    .summary(String.format("批量写入失败（%s）：共 %d 行，全部 %d 行未通过校验或写入失败",
                            res, rows.size(), failedCount))
                    .data(data)
                    .build();
            return finishWriteReservation(reservation, failedResult, runtimeFailure);
        }

        Long firstId = createdIds.isEmpty() ? null : createdIds.get(0);
        String bizNo = successCount == 1 && StrUtil.isNotBlank(firstBizNo)
                ? firstBizNo
                : res + "(" + successCount + ")";
        McpAuditContext.setBizRef(spec.getCode(), firstId, bizNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(spec.getCode(), firstId, bizNo);

        List<String> warnings = new ArrayList<>();
        if (ambiguousCount > 0) {
            String warn = String.format("部分行写入后发生异常，结果不确定：成功 %d 条，结果不确定 %d 条。严禁换新幂等键重试，请先人工核对",
                    successCount, ambiguousCount);
            warnings.add(warn);
            McpAuditContext.addWarning(warn);
        } else if (failedCount > 0) {
            String warn = String.format("部分行未写入：成功 %d 条，失败 %d 条", successCount, failedCount);
            warnings.add(warn);
            McpAuditContext.addWarning(warn);
        }

        String statusHint = StrUtil.blankToDefault(spec.getDefaultStatusHint(), "已直接写入数据库");
        McpToolResult result = McpToolResult.ok(
                String.format("已直接写入 %s 共 %d 条记录（%s）", res, successCount, statusHint),
                bizRef,
                data,
                warnings);
        if (ambiguousCount > 0) {
            result.setStatus(McpToolResult.STATUS_AMBIGUOUS);
            result.setErrorCode("AMBIGUOUS");
            result.setSummary(String.format("批量写入部分成功且结果不确定（%s）：成功 %d 条，结果不确定 %d 条；严禁换新幂等键重试，请先人工核对",
                    res, successCount, ambiguousCount));
        }
        return finishWriteReservation(reservation, result, ambiguousCount > 0);
    }

    private WriteReservation reserveWriteIfRequested(String resource,
                                                     String action,
                                                     Long projectId,
                                                     List<Map<String, Object>> rows,
                                                     String rawIdempotencyKey) {
        String idempotencyKey = StrUtil.trimToNull(rawIdempotencyKey);
        if (idempotencyKey == null || idempotencyService == null) {
            return null;
        }
        String fingerprint = buildWriteFingerprint(resource, action, projectId, rows);
        McpIdempotencyService.ReservationClaim claim =
                idempotencyService.claimReservation("erp_write", idempotencyKey, fingerprint);
        if (claim.hit()) {
            McpToolResult cached = claim.cachedResult();
            if (cached != null && cached.getBizRef() != null) {
                McpToolResult.BizRef ref = cached.getBizRef();
                McpAuditContext.setBizRef(ref.getBizType(), ref.getBizId(), ref.getBizNo());
            }
            return new WriteReservation(idempotencyKey, fingerprint, claim);
        }
        return new WriteReservation(idempotencyKey, fingerprint, claim);
    }

    private McpToolResult finishWriteReservation(WriteReservation reservation,
                                                 McpToolResult result,
                                                 boolean ambiguousFailure) {
        if (reservation == null || result == null || reservation.claim() == null) {
            return result;
        }
        if (McpToolResult.STATUS_OK.equals(result.getStatus())
                || McpToolResult.STATUS_NEED_CONFIRM.equals(result.getStatus())) {
            idempotencyService.completeReservation("erp_write", reservation.idempotencyKey(),
                    reservation.fingerprint(), reservation.claim().reservationToken(), result);
        } else if (!ambiguousFailure) {
            idempotencyService.releaseReservation("erp_write", reservation.idempotencyKey(),
                    reservation.fingerprint(), reservation.claim().reservationToken());
        }
        return result;
    }

    private String buildWriteFingerprint(String resource,
                                         String action,
                                         Long projectId,
                                         List<Map<String, Object>> rows) {
        Map<String, Object> payload = new TreeMap<>();
        payload.put("action", action);
        payload.put("projectId", projectId);
        payload.put("records", canonicalizeWriteValue(rows));
        payload.put("resource", resource);
        try {
            return McpIdempotencyService.requestFingerprint(objectMapper.writeValueAsString(payload));
        } catch (Exception ex) {
            throw new IllegalArgumentException("幂等请求指纹序列化失败：" + ex.getMessage(), ex);
        }
    }

    private Object canonicalizeWriteValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() != null) {
                    sorted.put(String.valueOf(entry.getKey()), canonicalizeWriteValue(entry.getValue()));
                }
            }
            return sorted;
        }
        if (value instanceof Collection<?> collection) {
            List<Object> list = new ArrayList<>(collection.size());
            for (Object item : collection) {
                list.add(canonicalizeWriteValue(item));
            }
            return list;
        }
        return value;
    }

    private record WriteReservation(String idempotencyKey,
                                    String fingerprint,
                                    McpIdempotencyService.ReservationClaim claim) {

        boolean hit() {
            return claim != null && claim.hit();
        }

        McpToolResult cachedResult() {
            return claim != null ? claim.cachedResult() : null;
        }
    }

    private McpToolResult executeSingleWrite(String res,
                                             String action,
                                             Long defaultProjectId,
                                             Map<String, Object> row,
                                             String idempotencyKey) {
        Long rowProjectId = McpToolSupport.toLong(row.get("projectId"));
        Long effectiveProjectId = rowProjectId != null ? rowProjectId : defaultProjectId;
        if (effectiveProjectId != null) {
            McpAuditContext.setProjectId(effectiveProjectId);
        }

        return switch (res) {
            case "MEMORY" -> {
                String scope = StrUtil.trimToNull(McpToolSupport.toStr(row.get("scope")));
                if (scope == null && effectiveProjectId != null) {
                    scope = "project-" + effectiveProjectId;
                }
                yield memoryAndMasterTool.erpMemoryUpsert(
                        scope,
                        McpToolSupport.toInteger(row.get("section")),
                        McpToolSupport.toStr(row.get("key")),
                        McpToolSupport.toStr(row.get("type")),
                        McpToolSupport.toStr(row.get("targetId")),
                        McpToolSupport.toStr(row.get("standardName")),
                        McpToolSupport.toStr(row.get("note")));
            }
            case "WORKER", "TEAM", "SUPPLIER", "CATALOG", "MACHINE" -> {
                String name = McpToolSupport.toStr(row.get("name"));
                String code = McpToolSupport.toStr(row.get("code"));
                Map<String, Object> extra = new LinkedHashMap<>(row);
                extra.remove("name");
                extra.remove("code");
                extra.remove("status");
                if ("CREATE".equals(action)) {
                    extra.remove("id");
                }
                if ("TEAM".equals(res) && extra.get("projectId") == null && effectiveProjectId != null) {
                    extra.put("projectId", effectiveProjectId);
                }
                String extraJson = writeJsonSafe(extra);
                yield memoryAndMasterTool.erpUpsertMasterData(res, name, code, extraJson, idempotencyKey);
            }
            case "WORK_LOG" -> laborCheckInTool.erpSubmitDailyCheckin(
                    effectiveProjectId,
                    McpToolSupport.toStr(row.get("workDate")),
                    toStringList(row.get("absentNames")),
                    convertList(row.get("overrides"), new TypeReference<List<LaborCheckInTool.CheckInOverride>>() {}),
                    McpToolSupport.toStr(row.get("weather")),
                    McpToolSupport.toStr(row.get("remark")),
                    toStringList(row.get("photoPaths")),
                    idempotencyKey);
            case "REIMBURSE" -> reimburseTool.erpCreateReimburseDraft(
                    effectiveProjectId,
                    McpToolSupport.toStr(row.get("expenseDate")),
                    McpToolSupport.toStr(row.get("claimantName")),
                    McpToolSupport.toStr(row.get("claimantType")),
                    McpToolSupport.toLong(row.get("claimantId")),
                    McpToolSupport.toStr(row.get("expenseCategory")),
                    McpToolSupport.toBigDecimal(row.get("amount")),
                    McpToolSupport.toBigDecimal(row.get("ocrAmount")),
                    McpToolSupport.toStr(row.get("summary")),
                    null,
                    McpToolSupport.toBoolean(row.get("payWithSalary")),
                    toStringList(row.get("receiptImagePaths")),
                    McpToolSupport.toBoolean(row.get("confirmAmountMismatch")),
                    McpToolSupport.toLong(row.get("machineId")),
                    McpToolSupport.toBoolean(row.get("allowIncludedOverride")),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
            case "PURCHASE_IN" -> purchaseAndStockTool.erpPreparePurchaseAndIn(
                    effectiveProjectId,
                    McpToolSupport.toLong(row.get("supplierId")),
                    McpToolSupport.toLong(row.get("warehouseId")),
                    McpToolSupport.toStr(row.get("orderTime")),
                    McpToolSupport.toStr(row.get("arrivalDate")),
                    McpToolSupport.toStr(row.get("truckNo")),
                    McpToolSupport.toStr(row.get("invoiceType")),
                    convertList(row.get("items"), new TypeReference<List<PurchaseAndStockTool.PurchaseLineItem>>() {}),
                    McpToolSupport.toBigDecimal(row.get("declaredTotal")),
                    toStringList(row.get("listImagePaths")),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
            case "OWNER_SUPPLIED_IN" -> ownerSuppliedTool.erpCreateOwnerSuppliedIn(
                    effectiveProjectId,
                    McpToolSupport.toLong(row.get("contractId")),
                    McpToolSupport.toLong(row.get("warehouseId")),
                    McpToolSupport.toLong(row.get("customerId")),
                    McpToolSupport.toStr(row.get("inTime")),
                    McpToolSupport.toStr(row.get("arrivalDate")),
                    McpToolSupport.toStr(row.get("truckNo")),
                    convertList(row.get("items"), new TypeReference<List<OwnerSuppliedTool.OwnerSuppliedLineItem>>() {}),
                    toStringList(row.get("proofImagePaths")),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
            case "OWNER_RETURN" -> ownerSuppliedTool.erpCreateOwnerReturn(
                    effectiveProjectId,
                    McpToolSupport.toLong(row.get("contractId")),
                    McpToolSupport.toLong(row.get("warehouseId")),
                    McpToolSupport.toLong(row.get("customerId")),
                    McpToolSupport.toStr(row.get("outTime")),
                    convertList(row.get("items"), new TypeReference<List<OwnerSuppliedTool.OwnerReturnLineItem>>() {}),
                    toStringList(row.get("proofImagePaths")),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
            case "MACHINE_SHIFT" -> {
                MachineAndEngineeringTool.MachineShiftLineItem lineItem =
                        objectMapper.convertValue(row, MachineAndEngineeringTool.MachineShiftLineItem.class);
                if (lineItem.getProjectId() == null) {
                    lineItem.setProjectId(effectiveProjectId);
                }
                yield machineAndEngineeringTool.erpBatchRecordMachineShifts(
                        lineItem.getProjectId(), lineItem.getWorkDate(), List.of(lineItem), idempotencyKey);
            }
            case "DAILY_MEASURE" -> machineAndEngineeringTool.erpCreateDailyMeasureDraft(
                    effectiveProjectId,
                    McpToolSupport.toLong(row.get("contractId")),
                    McpToolSupport.toLong(row.get("warehouseId")),
                    McpToolSupport.toStr(row.get("measureDate")),
                    convertList(row.get("items"), new TypeReference<List<MachineAndEngineeringTool.DailyMeasureLineItem>>() {}),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
            case "CHANGE_ORDER" -> machineAndEngineeringTool.erpCreateChangeOrderDraft(
                    effectiveProjectId,
                    McpToolSupport.toLong(row.get("contractId")),
                    McpToolSupport.toStr(row.get("occurDate")),
                    McpToolSupport.toStr(row.get("changeType")),
                    McpToolSupport.toStr(row.get("title")),
                    McpToolSupport.toStr(row.get("workContent")),
                    McpToolSupport.toBigDecimal(row.get("workerCount")),
                    McpToolSupport.toBigDecimal(row.get("workHours")),
                    McpToolSupport.toBigDecimal(row.get("hourlyRate")),
                    McpToolSupport.toBigDecimal(row.get("totalAmount")),
                    McpToolSupport.toStr(row.get("reason")),
                    toStringList(row.get("sitePhotoPaths")),
                    McpToolSupport.toStr(row.get("remark")),
                    idempotencyKey);
            case "CONSTRUCTION_LOG" -> "UPDATE".equals(action)
                    ? machineAndEngineeringTool.erpUpdateConstructionLog(
                            McpToolSupport.toLong(row.get("id")),
                            effectiveProjectId,
                            McpToolSupport.toStr(row.get("logDate")),
                            McpToolSupport.toStr(row.get("logNo")),
                            McpToolSupport.toStr(row.get("engineeringName")),
                            McpToolSupport.toStr(row.get("constructionUnit")),
                            McpToolSupport.toInteger(row.get("workerCount")),
                            McpToolSupport.toInteger(row.get("managerCount")),
                            McpToolSupport.toStr(row.get("machineryDesc")),
                            toStringList(row.get("weatherTypes")),
                            McpToolSupport.toStr(row.get("tempMin")),
                            McpToolSupport.toStr(row.get("tempMax")),
                            McpToolSupport.toStr(row.get("dailyArrivalText")),
                            McpToolSupport.toStr(row.get("overallProgress")),
                            McpToolSupport.toStr(row.get("todayWorkSummary")),
                            McpToolSupport.toStr(row.get("tomorrowWorkPlan")),
                            McpToolSupport.toStr(row.get("coordinationIssues")),
                            McpToolSupport.toStr(row.get("remark")),
                            idempotencyKey)
                    : machineAndEngineeringTool.erpCreateConstructionLog(
                            effectiveProjectId,
                            McpToolSupport.toStr(row.get("logDate")),
                            McpToolSupport.toStr(row.get("logNo")),
                            McpToolSupport.toStr(row.get("engineeringName")),
                            McpToolSupport.toStr(row.get("constructionUnit")),
                            McpToolSupport.toInteger(row.get("workerCount")),
                            McpToolSupport.toInteger(row.get("managerCount")),
                            McpToolSupport.toStr(row.get("machineryDesc")),
                            toStringList(row.get("weatherTypes")),
                            McpToolSupport.toStr(row.get("tempMin")),
                            McpToolSupport.toStr(row.get("tempMax")),
                            McpToolSupport.toStr(row.get("dailyArrivalText")),
                            McpToolSupport.toStr(row.get("overallProgress")),
                            McpToolSupport.toStr(row.get("todayWorkSummary")),
                            McpToolSupport.toStr(row.get("tomorrowWorkPlan")),
                            McpToolSupport.toStr(row.get("coordinationIssues")),
                            McpToolSupport.toStr(row.get("remark")),
                            idempotencyKey);
            default -> McpToolResult.validationError("未实现的写入资源：" + res);
        };
    }

    private McpToolResult executeValidateDryRun(ErpResourceSpec spec, String res, Long defaultProjectId, List<Map<String, Object>> rows) {
        List<Map<String, Object>> rowResults = new ArrayList<>(rows.size());
        List<Map<String, Object>> rowErrors = new ArrayList<>();
        int failedCount = 0;

        for (int i = 0; i < rows.size(); i++) {
            int rowIndex = i + 1;
            Map<String, Object> row = rows.get(i);
            String rowAct = resolveValidateRowAction(spec, row);
            try {
                enforceRowPermission(spec, res, rowAct);
            } catch (AccessDeniedException denied) {
                throw denied;
            }
            List<String> errors = new ArrayList<>(validateRowWithCatalog(spec, rowAct, row));
            if (errors.isEmpty()) {
                errors.addAll(validateDryRunBusinessRules(res, rowAct, defaultProjectId, row));
            }
            if (!errors.isEmpty()) {
                failedCount++;
                String msg = String.join("；", errors);
                rowErrors.add(errorEntry(rowIndex, msg));
                rowResults.add(failedRowItem(rowIndex, msg));
            } else {
                Map<String, Object> okItem = new LinkedHashMap<>();
                okItem.put("rowIndex", rowIndex);
                okItem.put("status", "VALID");
                okItem.put("action", rowAct);
                okItem.put("summary", "预校验通过（未落库）");
                rowResults.add(okItem);
            }
        }

        int successCount = rows.size() - failedCount;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("valid", failedCount == 0);
        data.put("dryRun", true);
        data.put("resource", res);
        data.put("action", "VALIDATE");
        data.put("totalCount", rows.size());
        data.put("successCount", successCount);
        data.put("failedCount", failedCount);
        data.put("rowResults", rowResults);
        data.put("rowErrors", rowErrors);

        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(spec.getCode(), null, "VALIDATE");
        if (failedCount > 0) {
            String firstErr = rowErrors.isEmpty() ? "校验未通过" : String.valueOf(rowErrors.get(0).get("message"));
            return McpToolResult.builder()
                    .status(McpToolResult.STATUS_VALIDATION_ERROR)
                    .errorCode("VALIDATION_ERROR")
                    .bizRef(bizRef)
                    .summary(String.format("预校验未通过（%s，共 %d 行，失败 %d 行）：%s", res, rows.size(), failedCount, firstErr))
                    .data(data)
                    .build();
        }
        return McpToolResult.ok(
                String.format("预校验通过（%s 共 %d 行，未落库），可去掉 VALIDATE 直接正式写入", res, rows.size()),
                bizRef,
                data);
    }

    private String resolveValidateRowAction(ErpResourceSpec spec, Map<String, Object> row) {
        if (CollUtil.isNotEmpty(spec.getWriteActions())) {
            if (spec.getWriteActions().contains("UPDATE") && McpToolSupport.toLong(row.get("id")) != null) {
                return "UPDATE";
            }
            if (spec.getWriteActions().contains("CREATE")) {
                return "CREATE";
            }
            return spec.getWriteActions().get(0);
        }
        return "CREATE";
    }

    private List<String> validateDryRunBusinessRules(String res, String rowAct, Long defaultProjectId, Map<String, Object> row) {
        List<String> errors = new ArrayList<>();
        try {
            for (String dateKey : List.of("entryDate", "leaveDate", "workDate", "expenseDate", "arrivalDate", "measureDate", "occurDate", "logDate")) {
                if (row.get(dateKey) != null) {
                    McpToolSupport.parseDate(McpToolSupport.toStr(row.get(dateKey)), null);
                }
            }
            for (String dtKey : List.of("orderTime", "inTime", "outTime")) {
                if (row.get(dtKey) != null) {
                    McpToolSupport.parseDateTime(McpToolSupport.toStr(row.get(dtKey)), null);
                }
            }
        } catch (IllegalArgumentException ex) {
            errors.add(ex.getMessage());
            return errors;
        }

        switch (res) {
            case "REIMBURSE" -> {
                BigDecimal amount = McpToolSupport.toBigDecimal(row.get("amount"));
                if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
                    errors.add("报销金额 amount 必须大于 0");
                }
                if (StrUtil.isBlank(McpToolSupport.toStr(row.get("claimantName"))) && McpToolSupport.toLong(row.get("claimantId")) == null) {
                    errors.add("claimantName 与 claimantId 不能同时为空");
                }
                String claimantType = StrUtil.trimToNull(McpToolSupport.toStr(row.get("claimantType")));
                if (claimantType != null) {
                    claimantType = claimantType.toUpperCase(Locale.ROOT);
                    if ("OTHER".equals(claimantType)
                            && StrUtil.isBlank(McpToolSupport.toStr(row.get("claimantName")))) {
                        errors.add("第三方人员（claimantType=OTHER）必须手写 claimantName");
                    }
                    if (("TEAM".equals(claimantType) || "EMPLOYEE".equals(claimantType))
                            && McpToolSupport.toLong(row.get("claimantId")) == null) {
                        errors.add(claimantType + " 报销人必须提供档案编号 claimantId");
                    }
                }
                Long machineId = McpToolSupport.toLong(row.get("machineId"));
                if (machineId != null && machineId <= 0) {
                    errors.add("关联机械编号 machineId 必须大于 0");
                }
                Long effectiveProjectId = McpToolSupport.toLong(row.get("projectId"));
                if (effectiveProjectId == null) {
                    effectiveProjectId = defaultProjectId;
                }
                if (Boolean.TRUE.equals(McpToolSupport.toBoolean(row.get("payWithSalary"))) && effectiveProjectId == null) {
                    errors.add("随工资发放（payWithSalary=true）时必须指定项目编号 projectId");
                }
            }
            case "MACHINE" -> {
                // ownershipType / supplierId 仅允许在 CREATE 传入；UPDATE 保留机械原归属，不重复校验
                if ("CREATE".equals(rowAct)) {
                    String ownershipType = StrUtil.blankToDefault(McpToolSupport.toStr(row.get("ownershipType")), "LEASED")
                            .trim().toUpperCase(Locale.ROOT);
                    Long supId = McpToolSupport.toLong(row.get("supplierId"));
                    if ("LEASED".equals(ownershipType) && supId == null) {
                        errors.add("外租机械（ownershipType=LEASED）必须提供出租供应商 supplierId");
                    } else if ("OWNED".equals(ownershipType) && supId != null) {
                        errors.add("自有机械（ownershipType=OWNED）不允许指定供应商 supplierId");
                    }
                }
            }
            case "MACHINE_SHIFT" -> {
                BigDecimal shiftDays = McpToolSupport.toBigDecimal(row.get("shiftDays"));
                if (shiftDays == null || shiftDays.compareTo(BigDecimal.ZERO) <= 0) {
                    errors.add("台班天数 shiftDays 必须大于 0");
                }
            }
            case "PURCHASE_IN" -> {
                List<PurchaseAndStockTool.PurchaseLineItem> items = convertList(
                        row.get("items"), new TypeReference<List<PurchaseAndStockTool.PurchaseLineItem>>() {});
                if (CollUtil.isEmpty(items)) {
                    errors.add("采购明细 items 不能为空");
                    break;
                }
                BigDecimal computed = BigDecimal.ZERO;
                boolean canComputeTotal = true;
                for (int i = 0; i < items.size(); i++) {
                    PurchaseAndStockTool.PurchaseLineItem line = items.get(i);
                    if (line == null || line.getCount() == null || line.getCount().signum() <= 0) {
                        errors.add("第 " + (i + 1) + " 行采购数量 count 必须大于 0");
                        continue;
                    }
                    if (line.getCatalogId() == null) {
                        if (StrUtil.isBlank(line.getItemName())) {
                            errors.add("第 " + (i + 1) + " 行未传 catalogId 时，itemName 不能为空");
                        }
                        if (StrUtil.isBlank(line.getUnit())) {
                            errors.add("第 " + (i + 1) + " 行未传 catalogId 时，unit 不能为空");
                        }
                    }
                    BigDecimal price = line.getPurchasePrice() != null ? line.getPurchasePrice() : line.getProductPrice();
                    if (price == null) {
                        canComputeTotal = false;
                        continue;
                    }
                    BigDecimal taxPct = line.getTaxPercent() != null ? line.getTaxPercent() : BigDecimal.ZERO;
                    BigDecimal sub = price.multiply(line.getCount());
                    BigDecimal gross = sub.add(sub.multiply(taxPct).divide(BigDecimal.valueOf(100)));
                    if (line.getDeclaredLineTotal() != null
                            && gross.subtract(line.getDeclaredLineTotal()).abs().compareTo(new BigDecimal("0.01")) > 0) {
                        errors.add("第 " + (i + 1) + " 行算术核算与 declaredLineTotal 偏差超过 0.01 元");
                    }
                    computed = computed.add(gross);
                }
                BigDecimal declaredTotal = McpToolSupport.toBigDecimal(row.get("declaredTotal"));
                if (canComputeTotal && declaredTotal != null
                        && computed.subtract(declaredTotal).abs().compareTo(new BigDecimal("0.01")) > 0) {
                    errors.add("服务端核算总额与 declaredTotal 偏差超过 0.01 元");
                }
            }
            case "OWNER_SUPPLIED_IN", "OWNER_RETURN" -> {
                Object rawItems = row.get("items");
                if (!(rawItems instanceof List<?> list) || list.isEmpty()) {
                    errors.add("明细 items 不能为空");
                }
            }
            case "DAILY_MEASURE" -> {
                List<MachineAndEngineeringTool.DailyMeasureLineItem> items = convertList(
                        row.get("items"), new TypeReference<List<MachineAndEngineeringTool.DailyMeasureLineItem>>() {});
                if (CollUtil.isEmpty(items)) {
                    errors.add("计量明细 items 不能为空");
                } else {
                    for (int i = 0; i < items.size(); i++) {
                        MachineAndEngineeringTool.DailyMeasureLineItem item = items.get(i);
                        if (item == null || item.getQuantity() == null || item.getQuantity().signum() <= 0) {
                            errors.add("第 " + (i + 1) + " 行计量工程量 quantity 必须大于 0");
                        }
                    }
                }
            }
            case "WORK_LOG" -> {
                if (defaultProjectId == null && McpToolSupport.toLong(row.get("projectId")) == null) {
                    errors.add("记工单需要提供 projectId");
                }
            }
            case "CONSTRUCTION_LOG" -> {
                if ("CREATE".equals(rowAct) && defaultProjectId == null && McpToolSupport.toLong(row.get("projectId")) == null) {
                    errors.add("施工日志需要提供 projectId");
                }
                List<String> weatherTypes = toStringList(row.get("weatherTypes"));
                if (CollUtil.isNotEmpty(weatherTypes)) {
                    for (String w : weatherTypes) {
                        if (cn.iocoder.yudao.module.erp.construction.enums.ConstructionLogWeatherEnum.of(w) == null) {
                            errors.add("不合法的天气类型：" + w + "（仅支持 SUNNY/CLOUDY/RAINY/SNOWY）");
                        }
                    }
                }
            }
            default -> {
            }
        }
        return errors;
    }

    private List<String> parseFieldsFilter(Object raw) {
        if (raw == null) {
            return Collections.emptyList();
        }
        if (raw instanceof List<?> list) {
            return list.stream().filter(Objects::nonNull).map(String::valueOf).map(String::trim).filter(StrUtil::isNotBlank).toList();
        }
        String text = String.valueOf(raw).trim();
        if (StrUtil.isBlank(text)) {
            return Collections.emptyList();
        }
        return Arrays.stream(text.split(",")).map(String::trim).filter(StrUtil::isNotBlank).toList();
    }

    private String resolveRowAction(ErpResourceSpec spec, String requestedAction, Map<String, Object> row) {
        if ("UPSERT".equals(requestedAction) && !"MEMORY".equals(spec.getCode())) {
            return McpToolSupport.toLong(row.get("id")) != null ? "UPDATE" : "CREATE";
        }
        return requestedAction;
    }

    private void enforceRowPermission(ErpResourceSpec spec, String res, String rowAction) {
        if ("MEMORY".equals(res)) {
            requireAllPermissions(spec.getUpdatePermissions());
        } else if ("UPDATE".equals(rowAction)) {
            requireAllPermissions(spec.getUpdatePermissions());
        } else {
            requireAllPermissions(spec.getCreatePermissions());
        }
    }

    private List<String> validateRowWithCatalog(ErpResourceSpec spec, String rowAction, Map<String, Object> row) {
        List<String> errors = new ArrayList<>(catalog.validateWriteFieldWhitelist(spec, rowAction, row));
        if ("UPDATE".equals(rowAction) && !"MEMORY".equals(spec.getCode()) && McpToolSupport.toLong(row.get("id")) == null) {
            errors.add("UPDATE 操作必须在记录中提供 id");
        }
        return errors;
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

    private Map<String, Object> parseJsonObject(Object raw, String fieldName) {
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

    private List<Map<String, Object>> parseRecordsJson(Object raw) {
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
        if (root.size() > MAX_WRITE_ROWS) {
            throw new IllegalArgumentException("单次最多支持写入 " + MAX_WRITE_ROWS + " 条记录，当前传入 " + root.size() + " 条");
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

    private List<String> toStringList(Object raw) {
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

    private <T> List<T> convertList(Object raw, TypeReference<List<T>> typeRef) {
        if (raw == null) {
            return null;
        }
        return objectMapper.convertValue(raw, typeRef);
    }

    private String writeJsonSafe(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            throw new IllegalArgumentException("JSON 序列化失败：" + ex.getMessage(), ex);
        }
    }

    private Map<String, Object> errorEntry(int rowIndex, String message) {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("rowIndex", rowIndex);
        err.put("message", message);
        return err;
    }

    private Map<String, Object> failedRowItem(int rowIndex, String message) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("rowIndex", rowIndex);
        item.put("status", "FAILED");
        item.put("message", message);
        return item;
    }

    private Map<String, Object> ambiguousRowItem(int rowIndex, String message) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("rowIndex", rowIndex);
        item.put("status", McpToolResult.STATUS_AMBIGUOUS);
        item.put("message", message);
        return item;
    }

}
