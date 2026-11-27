package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.dailymeasure.EngDailyMeasureSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimburseSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.machine.MachineSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.machine.vo.shift.MachineShiftSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.machine.ErpMachineShiftDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ExpenseCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementWorkCategoryEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseApplicantTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimbursePayChannelEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.engineering.ErpEngDailyMeasureService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinReimburseService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineService;
import cn.iocoder.yudao.module.erp.construction.service.machine.ErpMachineShiftService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.catalog.ErpPurchaseCatalogSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier.ErpSupplierQuickCreateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.owner.ErpOwnerSuppliedInSaveReqVO;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.stock.ErpOwnerSuppliedInService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAudit;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpConfirmTokenService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Group F：通用批量引擎 MCP 工具（严格非财务白名单 + Dry-Run 逐行校验 + 两阶段令牌确认 + 单事务提交）
 */
@Component
@RequiredArgsConstructor
public class BatchEngineTool {

    public static final int MAX_BATCH_ROWS = 100;
    private static final String ACTION_PREFIX = "BATCH_COMMIT:";
    private static final String BIZ_TYPE_BATCH = "BATCH_OPERATION";
    private static final BigDecimal MAX_DAILY_SHIFT_DAYS = BigDecimal.ONE;

    /**
     * 财务红线物理硬拦截关键词/前缀集合（任何匹配均直接抛出 AccessDeniedException）
     */
    private static final List<String> FORBIDDEN_FINANCE_KEYWORDS = List.of(
            "FIN_PAYMENT",
            "OWNER_RECEIPT",
            "FUND_TRANSFER",
            "ACCOUNT_TRANSFER",
            "OTHER_ENTRY",
            "FIN_INVOICE",
            "UNSETTLE",
            "PAYMENT",
            "RETENTION",
            "PAYROLL",
            "APPROVE",
            "SETTLE",
            "VOID",
            "CONFIRM",
            "PAY",
            "RECEIPT",
            "INVOICE",
            "SALARY",
            "LOAN"
    );

    /**
     * 严格白名单：仅允许以下 8 个非财务写/建草稿操作及对应权限码
     */
    private static final Map<String, String> OPERATION_PERMISSION_MAP = Map.of(
            "WORKER_CREATE", "erp:worker:create",
            "SUPPLIER_CREATE", "erp:supplier:create",
            "CATALOG_CREATE", "erp:purchase-catalog:create",
            "MACHINE_CREATE", "erp:machine:create",
            "MACHINE_SHIFT_CREATE", "erp:machine-shift:create",
            "REIMBURSE_DRAFT_CREATE", "erp:reimburse:create",
            "OWNER_SUPPLIED_IN_CREATE", "erp:owner-supplied:create",
            "DAILY_MEASURE_DRAFT_CREATE", "erp:daily-measure:create"
    );

    private final SecurityFrameworkService securityFrameworkService;
    private final McpConfirmTokenService confirmTokenService;
    private final McpIdempotencyService idempotencyService;
    private final ErpWorkerService workerService;
    private final ErpSupplierService supplierService;
    private final ErpPurchaseCatalogService purchaseCatalogService;
    private final ErpMachineService machineService;
    private final ErpMachineShiftService machineShiftService;
    private final ErpMachineShiftMapper machineShiftMapper;
    private final ErpFinReimburseService reimburseService;
    private final ErpOwnerSuppliedInService ownerSuppliedInService;
    private final ErpEngDailyMeasureService dailyMeasureService;
    private final ErpProjectWarehouseMapper projectWarehouseMapper;
    private final ErpContractMapper contractMapper;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RowError {
        private int rowIndex;
        private String field;
        private String message;
    }

    @Tool(name = "erp_batch_preview",
            description = "通用批量引擎预检工具（第一阶段 Dry-Run）：仅支持 WORKER_CREATE / SUPPLIER_CREATE / CATALOG_CREATE / MACHINE_CREATE / MACHINE_SHIFT_CREATE / REIMBURSE_DRAFT_CREATE / OWNER_SUPPLIED_IN_CREATE / DAILY_MEASURE_DRAFT_CREATE；严禁任何财务过账或审批操作。全部行校验通过后签发一次性 batchToken。")
    @McpAudit(toolName = "erp_batch_preview", module = "GENERAL", actionType = "READ", bizType = BIZ_TYPE_BATCH)
    public McpToolResult erpBatchPreview(
            @ToolParam(description = "批量操作类型：WORKER_CREATE / SUPPLIER_CREATE / CATALOG_CREATE / MACHINE_CREATE / MACHINE_SHIFT_CREATE / REIMBURSE_DRAFT_CREATE / OWNER_SUPPLIED_IN_CREATE / DAILY_MEASURE_DRAFT_CREATE")
            String operation,
            @ToolParam(required = false, description = "默认项目编号（用于自动补齐行内缺省的 projectId 及解析默认仓/合同）")
            Long projectId,
            @ToolParam(description = "待校验批量数据行 JSON 数组字符串")
            String rowsJson,
            @ToolParam(required = false, description = "批量批次备注")
            String remark) {
        if (StrUtil.isBlank(operation)) {
            return McpToolResult.validationError("批量操作类型 operation 不能为空");
        }
        String op = operation.trim().toUpperCase(Locale.ROOT);
        enforceNonFinancialOperation(op);
        String requiredPerm = OPERATION_PERMISSION_MAP.get(op);
        if (requiredPerm == null) {
            return McpToolResult.validationError("不支持的批量操作类型：" + operation);
        }
        McpToolSupport.requirePermission(securityFrameworkService, requiredPerm);
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }

        List<Map<String, Object>> rawRows;
        try {
            rawRows = parseRowsJson(rowsJson);
        } catch (IllegalArgumentException ex) {
            return McpToolResult.validationError(ex.getMessage());
        }

        List<RowError> rowErrors = new ArrayList<>();
        List<Map<String, Object>> normalizedRows = new ArrayList<>(rawRows.size());
        validateAndNormalizeRows(op, projectId, rawRows, rowErrors, normalizedRows);

        if (!rowErrors.isEmpty()) {
            Set<Integer> errorRowIndices = new LinkedHashSet<>();
            for (RowError err : rowErrors) {
                errorRowIndices.add(err.getRowIndex());
            }
            int totalCount = rawRows.size();
            int validCount = Math.max(0, totalCount - errorRowIndices.size());
            Map<String, Object> errorData = new LinkedHashMap<>();
            errorData.put("operation", op);
            errorData.put("totalCount", totalCount);
            errorData.put("validCount", validCount);
            errorData.put("errorCount", rowErrors.size());
            errorData.put("rowErrors", rowErrors);
            return McpToolResult.builder()
                    .status(McpToolResult.STATUS_VALIDATION_ERROR)
                    .summary(String.format("批量预检未通过（%s）：共 %d 行，%d 行存在 %d 处错误，请修正后重试",
                            op, totalCount, errorRowIndices.size(), rowErrors.size()))
                    .data(errorData)
                    .build();
        }

        Long effectiveProjectId = resolveEffectiveProjectId(projectId, normalizedRows);
        if (effectiveProjectId != null) {
            McpAuditContext.setProjectId(effectiveProjectId);
        }

        Map<String, Object> canonical = buildCanonicalPayload(op, normalizedRows);
        String fingerprint = confirmTokenService.sha256Hex(canonical);

        Map<String, Object> tokenData = new LinkedHashMap<>();
        tokenData.put("operation", op);
        tokenData.put("rows", normalizedRows);
        tokenData.put("projectId", effectiveProjectId);
        tokenData.put("remark", StrUtil.trimToNull(remark));
        String batchToken = confirmTokenService.issue(ACTION_PREFIX + op, fingerprint, tokenData);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("batchToken", batchToken);
        data.put("operation", op);
        data.put("rowCount", normalizedRows.size());
        data.put("previewRows", normalizedRows);
        data.put("remark", StrUtil.trimToNull(remark));

        return McpToolResult.needConfirm(
                String.format("批量预检通过（%s，共 %d 行），请核对 previewRows 并确认后调用 erp_batch_commit 提交",
                        op, normalizedRows.size()),
                null,
                data,
                batchToken,
                Collections.emptyList());
    }

    @Tool(name = "erp_batch_commit",
            description = "通用批量引擎提交工具（第二阶段）：消费 erp_batch_preview 签发的一次性 batchToken，二次校验权限与指纹防篡改，并在单一事务内完成批量写入（任一行失败整体回滚）。")
    @McpAudit(toolName = "erp_batch_commit", module = "GENERAL", actionType = "WRITE", bizType = BIZ_TYPE_BATCH)
    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpBatchCommit(
            @ToolParam(description = "erp_batch_preview 返回的确认令牌 batchToken")
            String batchToken,
            @ToolParam(required = false, description = "可选幂等键")
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(idempotencyService, "erp_batch_commit", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (StrUtil.isBlank(batchToken)) {
            return McpToolResult.validationError("确认令牌 batchToken 不能为空");
        }

        McpConfirmTokenService.ConfirmPayload payload;
        try {
            payload = confirmTokenService.peek(batchToken);
        } catch (RuntimeException ex) {
            return McpToolResult.validationError("确认令牌无效或已过期：" + ex.getMessage());
        }
        if (payload == null || StrUtil.isBlank(payload.getAction())
                || !payload.getAction().startsWith(ACTION_PREFIX) || payload.getData() == null) {
            return McpToolResult.validationError("确认令牌动作类型不匹配");
        }

        String op = payload.getAction().substring(ACTION_PREFIX.length()).trim().toUpperCase(Locale.ROOT);
        enforceNonFinancialOperation(op);
        String requiredPerm = OPERATION_PERMISSION_MAP.get(op);
        if (requiredPerm == null) {
            return McpToolResult.validationError("不支持的批量操作类型：" + op);
        }
        McpToolSupport.requirePermission(securityFrameworkService, requiredPerm);

        Long projectId = McpToolSupport.toLong(payload.getData().get("projectId"));
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }

        List<Map<String, Object>> normalizedRows = extractNormalizedRows(payload.getData().get("rows"));
        if (CollUtil.isEmpty(normalizedRows)) {
            return McpToolResult.validationError("确认令牌缺少有效的批量行数据");
        }

        Map<String, Object> canonical = buildCanonicalPayload(op, normalizedRows);
        String currentFingerprint = confirmTokenService.sha256Hex(canonical);
        try {
            confirmTokenService.verifyAndConsume(batchToken, ACTION_PREFIX + op, currentFingerprint);
        } catch (ServiceException ex) {
            return McpToolResult.validationError(ex.getMessage());
        }

        List<Long> createdIds = executeCommit(op, normalizedRows);
        Long firstId = CollUtil.isNotEmpty(createdIds) ? createdIds.get(0) : null;
        String resolvedBizType = resolveCommitBizType(op);
        String bizNo = op + "(" + createdIds.size() + ")";
        McpAuditContext.setBizRef(resolvedBizType, firstId, bizNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(resolvedBizType, firstId, bizNo);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("operation", op);
        data.put("committedCount", createdIds.size());
        data.put("createdIds", createdIds);

        String summary = "WORKER_CREATE".equals(op)
                ? String.format("批量操作 %s 已在单事务中提交完成，共写入 %d 条工人档案（默认置为停用状态，待人工确认后启用）", op, createdIds.size())
                : String.format("批量操作 %s 已在单事务中提交完成，共写入 %d 条记录", op, createdIds.size());

        McpToolResult result = McpToolResult.ok(
                summary,
                bizRef,
                data);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_batch_commit", idempotencyKey, result);
    }

    private String resolveCommitBizType(String op) {
        return switch (op) {
            case "WORKER_CREATE" -> "WORKER";
            case "SUPPLIER_CREATE" -> "SUPPLIER";
            case "CATALOG_CREATE" -> "CATALOG";
            case "MACHINE_CREATE" -> "MACHINE";
            case "MACHINE_SHIFT_CREATE" -> "MACHINE_SHIFT";
            case "REIMBURSE_DRAFT_CREATE" -> "REIMBURSE";
            case "OWNER_SUPPLIED_IN_CREATE" -> "OWNER_SUPPLIED_IN";
            case "DAILY_MEASURE_DRAFT_CREATE" -> "DAILY_MEASURE";
            default -> BIZ_TYPE_BATCH;
        };
    }

    // ========== 红线拦截与解析 ==========

    private void enforceNonFinancialOperation(String op) {
        if (isForbiddenFinanceOperation(op)) {
            throw new AccessDeniedException("财务写入、审批与资金过账操作禁止通过 AI 批量引擎执行：" + op);
        }
    }

    private boolean isForbiddenFinanceOperation(String op) {
        if (OPERATION_PERMISSION_MAP.containsKey(op)) {
            return false;
        }
        for (String keyword : FORBIDDEN_FINANCE_KEYWORDS) {
            if (op.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private List<Map<String, Object>> parseRowsJson(String rowsJson) {
        if (StrUtil.isBlank(rowsJson)) {
            throw new IllegalArgumentException("rowsJson 不能为空，必须为非空 JSON 数组");
        }
        JsonNode root;
        try {
            root = JsonUtils.getObjectMapper().readTree(rowsJson);
        } catch (Exception ex) {
            throw new IllegalArgumentException("rowsJson 不是合法的 JSON 格式：" + ex.getMessage());
        }
        if (root == null || !root.isArray()) {
            throw new IllegalArgumentException("rowsJson 必须是 JSON 数组");
        }
        if (root.isEmpty()) {
            throw new IllegalArgumentException("rowsJson 至少需要包含 1 行数据");
        }
        if (root.size() > MAX_BATCH_ROWS) {
            throw new IllegalArgumentException("单批最多支持 " + MAX_BATCH_ROWS + " 行数据，当前传入 " + root.size() + " 行");
        }
        List<Map<String, Object>> rows = new ArrayList<>(root.size());
        for (int i = 0; i < root.size(); i++) {
            JsonNode itemNode = root.get(i);
            if (itemNode == null || !itemNode.isObject()) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 行数据必须是 JSON 对象");
            }
            Map<String, Object> row = JsonUtils.getObjectMapper().convertValue(
                    itemNode, new TypeReference<LinkedHashMap<String, Object>>() {});
            rows.add(row != null ? row : new LinkedHashMap<>());
        }
        return rows;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractNormalizedRows(Object raw) {
        if (!(raw instanceof List<?> list)) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> rows = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                Map<String, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    copy.put(String.valueOf(entry.getKey()), entry.getValue());
                }
                rows.add(copy);
            }
        }
        return rows;
    }

    private Map<String, Object> buildCanonicalPayload(String op, List<Map<String, Object>> normalizedRows) {
        Map<String, Object> canonical = new LinkedHashMap<>();
        canonical.put("operation", op);
        canonical.put("rows", normalizedRows);
        return canonical;
    }

    private Long resolveEffectiveProjectId(Long defaultProjectId, List<Map<String, Object>> normalizedRows) {
        if (defaultProjectId != null) {
            return defaultProjectId;
        }
        for (Map<String, Object> row : normalizedRows) {
            Long rowProjectId = McpToolSupport.toLong(row.get("projectId"));
            if (rowProjectId != null) {
                return rowProjectId;
            }
        }
        return null;
    }

    // ========== Dry-Run 逐行校验与标准化 ==========

    private void validateAndNormalizeRows(String op,
                                          Long defaultProjectId,
                                          List<Map<String, Object>> rawRows,
                                          List<RowError> rowErrors,
                                          List<Map<String, Object>> normalizedRows) {
        switch (op) {
            case "WORKER_CREATE" -> {
                for (int i = 0; i < rawRows.size(); i++) {
                    validateWorkerRow(i + 1, rawRows.get(i), rowErrors, normalizedRows);
                }
            }
            case "SUPPLIER_CREATE" -> {
                for (int i = 0; i < rawRows.size(); i++) {
                    validateSupplierRow(i + 1, rawRows.get(i), rowErrors, normalizedRows);
                }
            }
            case "CATALOG_CREATE" -> {
                for (int i = 0; i < rawRows.size(); i++) {
                    validateCatalogRow(i + 1, rawRows.get(i), rowErrors, normalizedRows);
                }
            }
            case "MACHINE_CREATE" -> {
                for (int i = 0; i < rawRows.size(); i++) {
                    validateMachineRow(i + 1, rawRows.get(i), rowErrors, normalizedRows);
                }
            }
            case "MACHINE_SHIFT_CREATE" -> validateMachineShiftRows(defaultProjectId, rawRows, rowErrors, normalizedRows);
            case "REIMBURSE_DRAFT_CREATE" -> {
                for (int i = 0; i < rawRows.size(); i++) {
                    validateReimburseRow(i + 1, defaultProjectId, rawRows.get(i), rowErrors, normalizedRows);
                }
            }
            case "OWNER_SUPPLIED_IN_CREATE" -> {
                for (int i = 0; i < rawRows.size(); i++) {
                    validateOwnerSuppliedInRow(i + 1, defaultProjectId, rawRows.get(i), rowErrors, normalizedRows);
                }
            }
            case "DAILY_MEASURE_DRAFT_CREATE" -> {
                for (int i = 0; i < rawRows.size(); i++) {
                    validateDailyMeasureRow(i + 1, defaultProjectId, rawRows.get(i), rowErrors, normalizedRows);
                }
            }
            default -> rowErrors.add(new RowError(1, "operation", "不支持的批量操作类型：" + op));
        }
    }

    private void validateWorkerRow(int rowIndex, Map<String, Object> row,
                                   List<RowError> rowErrors, List<Map<String, Object>> normalizedRows) {
        int errorBefore = rowErrors.size();
        String name = trimStr(row.get("name"));
        if (StrUtil.isBlank(name)) {
            rowErrors.add(new RowError(rowIndex, "name", "工人姓名 name 不能为空"));
        }
        String idCard = trimStr(row.get("idCard"));
        if (StrUtil.isBlank(idCard)) {
            rowErrors.add(new RowError(rowIndex, "idCard", "身份证号 idCard 不能为空"));
        }
        Long workTypeId = readLong(rowIndex, row, "workTypeId", rowErrors);
        BigDecimal defaultDailyWage = readDecimal(rowIndex, row, "defaultDailyWage", rowErrors);
        if (defaultDailyWage != null && defaultDailyWage.signum() < 0) {
            rowErrors.add(new RowError(rowIndex, "defaultDailyWage", "默认日工价 defaultDailyWage 不能为负"));
        }
        LocalDate entryDate = readDate(rowIndex, row, "entryDate", null, rowErrors);
        LocalDate leaveDate = readDate(rowIndex, row, "leaveDate", null, rowErrors);
        Integer status = readInteger(rowIndex, row, "status", rowErrors);
        if (status == null && row.get("status") == null) {
            // AI 批量新建工人默认处于停用状态(20)，待人工确认后启用
            status = WorkerStatusEnum.DISABLED.getStatus();
        }

        if (rowErrors.size() == errorBefore) {
            Map<String, Object> norm = new LinkedHashMap<>();
            putIfNotNull(norm, "name", name);
            putIfNotNull(norm, "idCard", idCard);
            putIfNotNull(norm, "mobile", trimStr(row.get("mobile")));
            putIfNotNull(norm, "workTypeId", workTypeId);
            putIfNotNull(norm, "defaultDailyWage", toCanonicalDecimal(defaultDailyWage));
            putIfNotNull(norm, "bankName", trimStr(row.get("bankName")));
            putIfNotNull(norm, "bankAccount", trimStr(row.get("bankAccount")));
            putIfNotNull(norm, "bankAccountName", trimStr(row.get("bankAccountName")));
            putIfNotNull(norm, "taxType", trimStr(row.get("taxType")));
            putIfNotNull(norm, "entryDate", entryDate != null ? entryDate.toString() : null);
            putIfNotNull(norm, "leaveDate", leaveDate != null ? leaveDate.toString() : null);
            putIfNotNull(norm, "status", status);
            putIfNotNull(norm, "remark", trimStr(row.get("remark")));
            normalizedRows.add(norm);
        }
    }

    private void validateSupplierRow(int rowIndex, Map<String, Object> row,
                                     List<RowError> rowErrors, List<Map<String, Object>> normalizedRows) {
        int errorBefore = rowErrors.size();
        String name = trimStr(row.get("name"));
        if (StrUtil.isBlank(name)) {
            rowErrors.add(new RowError(rowIndex, "name", "供应商名称 name 不能为空"));
        }
        BigDecimal taxPercent = readDecimal(rowIndex, row, "taxPercent", rowErrors);
        if (taxPercent != null && (taxPercent.signum() < 0 || taxPercent.compareTo(BigDecimal.valueOf(100)) > 0)) {
            rowErrors.add(new RowError(rowIndex, "taxPercent", "税率 taxPercent 必须在 0~100 之间"));
        }

        if (rowErrors.size() == errorBefore) {
            Map<String, Object> norm = new LinkedHashMap<>();
            putIfNotNull(norm, "name", name);
            putIfNotNull(norm, "supplierType", trimStr(row.get("supplierType")));
            putIfNotNull(norm, "contact", trimStr(row.get("contact")));
            putIfNotNull(norm, "mobile", trimStr(row.get("mobile")));
            putIfNotNull(norm, "taxPercent", toCanonicalDecimal(taxPercent));
            normalizedRows.add(norm);
        }
    }

    private void validateCatalogRow(int rowIndex, Map<String, Object> row,
                                    List<RowError> rowErrors, List<Map<String, Object>> normalizedRows) {
        int errorBefore = rowErrors.size();
        String name = trimStr(row.get("name"));
        if (StrUtil.isBlank(name)) {
            rowErrors.add(new RowError(rowIndex, "name", "物料名称 name 不能为空"));
        }
        Long supplierId = readLong(rowIndex, row, "supplierId", rowErrors);
        if (supplierId == null && rowErrors.size() == errorBefore) {
            rowErrors.add(new RowError(rowIndex, "supplierId", "供应商编号 supplierId 不能为空"));
        }
        String unit = trimStr(row.get("unit"));
        if (StrUtil.isBlank(unit)) {
            rowErrors.add(new RowError(rowIndex, "unit", "单位 unit 不能为空"));
        }
        BigDecimal refUnitPrice = readDecimal(rowIndex, row, "refUnitPrice", rowErrors);
        if (refUnitPrice != null && refUnitPrice.signum() < 0) {
            rowErrors.add(new RowError(rowIndex, "refUnitPrice", "参考单价 refUnitPrice 不能为负"));
        }
        BigDecimal defaultTaxPercent = readDecimal(rowIndex, row, "defaultTaxPercent", rowErrors);
        if (defaultTaxPercent != null
                && (defaultTaxPercent.signum() < 0 || defaultTaxPercent.compareTo(BigDecimal.valueOf(100)) > 0)) {
            rowErrors.add(new RowError(rowIndex, "defaultTaxPercent", "默认税率 defaultTaxPercent 必须在 0~100 之间"));
        }
        Integer status = readInteger(rowIndex, row, "status", rowErrors);

        if (rowErrors.size() == errorBefore) {
            Map<String, Object> norm = new LinkedHashMap<>();
            putIfNotNull(norm, "name", name);
            putIfNotNull(norm, "supplierId", supplierId);
            putIfNotNull(norm, "unit", unit);
            putIfNotNull(norm, "category", trimStr(row.get("category")));
            putIfNotNull(norm, "spec", trimStr(row.get("spec")));
            putIfNotNull(norm, "refUnitPrice", toCanonicalDecimal(refUnitPrice));
            putIfNotNull(norm, "defaultInvoiceType", trimStr(row.get("defaultInvoiceType")));
            putIfNotNull(norm, "defaultTaxPercent", toCanonicalDecimal(defaultTaxPercent));
            norm.put("status", status != null ? status : 0);
            putIfNotNull(norm, "remark", trimStr(row.get("remark")));
            normalizedRows.add(norm);
        }
    }

    private void validateMachineRow(int rowIndex, Map<String, Object> row,
                                    List<RowError> rowErrors, List<Map<String, Object>> normalizedRows) {
        int errorBefore = rowErrors.size();
        String name = trimStr(row.get("name"));
        if (StrUtil.isBlank(name)) {
            rowErrors.add(new RowError(rowIndex, "name", "机械名称 name 不能为空"));
        }
        Long supplierId = readLong(rowIndex, row, "supplierId", rowErrors);
        BigDecimal defaultDailyRate = readDecimal(rowIndex, row, "defaultDailyRate", rowErrors);
        if (defaultDailyRate != null && defaultDailyRate.signum() < 0) {
            rowErrors.add(new RowError(rowIndex, "defaultDailyRate", "默认日租单价 defaultDailyRate 不能为负"));
        }
        Boolean fuelIncluded = readBoolean(rowIndex, row, "fuelIncluded", rowErrors);
        Boolean repairIncluded = readBoolean(rowIndex, row, "repairIncluded", rowErrors);
        Integer status = readInteger(rowIndex, row, "status", rowErrors);

        if (rowErrors.size() == errorBefore) {
            Map<String, Object> norm = new LinkedHashMap<>();
            putIfNotNull(norm, "name", name);
            putIfNotNull(norm, "model", trimStr(row.get("model")));
            putIfNotNull(norm, "plateOrSerial", trimStr(row.get("plateOrSerial")));
            norm.put("ownershipType", StrUtil.blankToDefault(trimStr(row.get("ownershipType")), "LEASED"));
            putIfNotNull(norm, "supplierId", supplierId);
            norm.put("billingUnit", StrUtil.blankToDefault(trimStr(row.get("billingUnit")), "DAY"));
            putIfNotNull(norm, "defaultDailyRate", toCanonicalDecimal(defaultDailyRate));
            putIfNotNull(norm, "fuelIncluded", fuelIncluded);
            putIfNotNull(norm, "repairIncluded", repairIncluded);
            putIfNotNull(norm, "status", status);
            putIfNotNull(norm, "remark", trimStr(row.get("remark")));
            normalizedRows.add(norm);
        }
    }

    private void validateMachineShiftRows(Long defaultProjectId,
                                          List<Map<String, Object>> rawRows,
                                          List<RowError> rowErrors,
                                          List<Map<String, Object>> normalizedRows) {
        record ShiftGroupEntry(int rowIndex, Map<String, Object> norm, BigDecimal shiftDays,
                               Boolean overtimeConfirmed, String overtimeReason) {
        }
        record MachineDateKey(Long machineId, LocalDate workDate) {
        }

        Map<Long, MachineRespVO> machineCache = new HashMap<>();
        Map<MachineDateKey, List<ShiftGroupEntry>> grouped = new LinkedHashMap<>();
        List<Map<String, Object>> candidateNorms = new ArrayList<>();

        for (int i = 0; i < rawRows.size(); i++) {
            int rowIndex = i + 1;
            Map<String, Object> row = rawRows.get(i);
            int errorBefore = rowErrors.size();

            Long projectId = readLong(rowIndex, row, "projectId", rowErrors);
            if (projectId == null) {
                projectId = defaultProjectId;
            }
            if (projectId == null) {
                rowErrors.add(new RowError(rowIndex, "projectId", "项目编号 projectId 不能为空"));
            }

            Long machineId = readLong(rowIndex, row, "machineId", rowErrors);
            if (machineId == null && row.get("machineId") == null) {
                rowErrors.add(new RowError(rowIndex, "machineId", "机械编号 machineId 不能为空"));
            }
            Long contractId = readLong(rowIndex, row, "contractId", rowErrors);

            LocalDate workDate = readDate(rowIndex, row, "workDate", null, rowErrors);
            if (workDate == null && row.get("workDate") == null) {
                rowErrors.add(new RowError(rowIndex, "workDate", "作业日期 workDate 不能为空"));
            }

            BigDecimal shiftDays = readDecimal(rowIndex, row, "shiftDays", rowErrors);
            if (shiftDays == null && row.get("shiftDays") == null) {
                rowErrors.add(new RowError(rowIndex, "shiftDays", "台班天数 shiftDays 不能为空"));
            } else if (shiftDays != null && shiftDays.signum() <= 0) {
                rowErrors.add(new RowError(rowIndex, "shiftDays", "台班天数 shiftDays 必须大于 0"));
            }

            BigDecimal dailyRate = readDecimal(rowIndex, row, "dailyRate", rowErrors);
            if (dailyRate == null && row.get("dailyRate") == null && machineId != null && machineService != null) {
                MachineRespVO machine = machineCache.computeIfAbsent(machineId, id -> {
                    try {
                        return machineService.getMachine(id);
                    } catch (Exception ignored) {
                        return null;
                    }
                });
                if (machine != null) {
                    dailyRate = machine.getDefaultDailyRate();
                }
            }
            if (dailyRate == null && row.get("dailyRate") == null) {
                rowErrors.add(new RowError(rowIndex, "dailyRate", "日租单价 dailyRate 不能为空（且机械档案无默认日租单价）"));
            } else if (dailyRate != null && dailyRate.signum() < 0) {
                rowErrors.add(new RowError(rowIndex, "dailyRate", "日租单价 dailyRate 不能为负"));
            }

            Boolean overtimeConfirmed = readBoolean(rowIndex, row, "overtimeConfirmed", rowErrors);
            String overtimeReason = trimStr(row.get("overtimeReason"));

            if (rowErrors.size() == errorBefore) {
                Map<String, Object> norm = new LinkedHashMap<>();
                norm.put("projectId", projectId);
                norm.put("machineId", machineId);
                putIfNotNull(norm, "contractId", contractId);
                norm.put("workDate", workDate.toString());
                norm.put("shiftDays", toCanonicalDecimal(shiftDays));
                norm.put("dailyRate", toCanonicalDecimal(dailyRate));
                putIfNotNull(norm, "overtimeConfirmed", overtimeConfirmed);
                putIfNotNull(norm, "overtimeReason", overtimeReason);
                putIfNotNull(norm, "operatorName", trimStr(row.get("operatorName")));
                putIfNotNull(norm, "workContent", trimStr(row.get("workContent")));
                putIfNotNull(norm, "remark", trimStr(row.get("remark")));
                candidateNorms.add(norm);
                grouped.computeIfAbsent(new MachineDateKey(machineId, workDate), k -> new ArrayList<>())
                        .add(new ShiftGroupEntry(rowIndex, norm, shiftDays, overtimeConfirmed, overtimeReason));
            }
        }

        // 同批按同机同日累计超 1 天预检
        for (Map.Entry<MachineDateKey, List<ShiftGroupEntry>> entry : grouped.entrySet()) {
            MachineDateKey key = entry.getKey();
            BigDecimal totalDays = sumExistingShiftDays(key.machineId(), key.workDate());
            for (ShiftGroupEntry item : entry.getValue()) {
                totalDays = totalDays.add(item.shiftDays());
            }
            if (totalDays.compareTo(MAX_DAILY_SHIFT_DAYS) > 0) {
                for (ShiftGroupEntry item : entry.getValue()) {
                    if (!Boolean.TRUE.equals(item.overtimeConfirmed())) {
                        rowErrors.add(new RowError(item.rowIndex(), "overtimeConfirmed",
                                String.format("机械(%d)在 %s 同机同日累计台班(%s 天)超过 1 天，必须设置 overtimeConfirmed=true 并填写 overtimeReason",
                                        key.machineId(), key.workDate(), toCanonicalDecimal(totalDays))));
                    } else if (StrUtil.isBlank(item.overtimeReason())) {
                        rowErrors.add(new RowError(item.rowIndex(), "overtimeReason",
                                String.format("机械(%d)在 %s 同机同日累计台班(%s 天)超过 1 天，加班原因 overtimeReason 不能为空",
                                        key.machineId(), key.workDate(), toCanonicalDecimal(totalDays))));
                    }
                }
            }
        }

        if (rowErrors.isEmpty()) {
            normalizedRows.addAll(candidateNorms);
        }
    }

    private BigDecimal sumExistingShiftDays(Long machineId, LocalDate workDate) {
        if (machineShiftMapper == null || machineId == null || workDate == null) {
            return BigDecimal.ZERO;
        }
        List<ErpMachineShiftDO> existing = machineShiftMapper.selectListByMachineAndDate(machineId, workDate);
        if (CollUtil.isEmpty(existing)) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (ErpMachineShiftDO shift : existing) {
            if (shift != null && shift.getShiftDays() != null) {
                sum = sum.add(shift.getShiftDays());
            }
        }
        return sum;
    }

    private void validateReimburseRow(int rowIndex, Long defaultProjectId, Map<String, Object> row,
                                      List<RowError> rowErrors, List<Map<String, Object>> normalizedRows) {
        int errorBefore = rowErrors.size();
        Long projectId = readLong(rowIndex, row, "projectId", rowErrors);
        if (projectId == null) {
            projectId = defaultProjectId;
        }

        String claimantName = trimStr(row.get("claimantName"));
        if (StrUtil.isBlank(claimantName)) {
            rowErrors.add(new RowError(rowIndex, "claimantName", "报销人姓名 claimantName 不能为空"));
        }

        BigDecimal amount = readDecimal(rowIndex, row, "amount", rowErrors);
        if (amount == null && row.get("amount") == null) {
            rowErrors.add(new RowError(rowIndex, "amount", "报销金额 amount 不能为空"));
        } else if (amount != null && amount.signum() <= 0) {
            rowErrors.add(new RowError(rowIndex, "amount", "报销金额 amount 必须大于 0"));
        }

        String summary = trimStr(row.get("summary"));
        if (StrUtil.isBlank(summary)) {
            rowErrors.add(new RowError(rowIndex, "summary", "报销摘要/事由 summary 不能为空"));
        }

        Long claimantId = readLong(rowIndex, row, "claimantId", rowErrors);
        String rawClaimantType = trimStr(row.get("claimantType"));
        String claimantType;
        if (StrUtil.isNotBlank(rawClaimantType)) {
            claimantType = rawClaimantType.toUpperCase(Locale.ROOT);
            if (!ReimburseApplicantTypeEnum.isValid(claimantType)) {
                rowErrors.add(new RowError(rowIndex, "claimantType", "不支持的报销人类型：" + rawClaimantType));
            }
        } else {
            claimantType = claimantId != null
                    ? ReimburseApplicantTypeEnum.WORKER.getType()
                    : ReimburseApplicantTypeEnum.OTHER.getType();
        }

        String rawCategory = trimStr(row.get("expenseCategory"));
        String expenseCategory = StrUtil.isBlank(rawCategory)
                ? ExpenseCategoryEnum.OTHER.getCategory()
                : rawCategory.toUpperCase(Locale.ROOT);
        if (!ExpenseCategoryEnum.isValid(expenseCategory)) {
            rowErrors.add(new RowError(rowIndex, "expenseCategory", "不支持的费用类别：" + rawCategory));
        }

        String rawChannel = trimStr(row.get("originalPayChannel"));
        String payChannel = null;
        if (StrUtil.isNotBlank(rawChannel)) {
            payChannel = rawChannel.toUpperCase(Locale.ROOT);
            if (!ReimbursePayChannelEnum.isValid(payChannel)) {
                rowErrors.add(new RowError(rowIndex, "originalPayChannel", "不支持的原支付方式：" + rawChannel));
            }
        }

        LocalDate today = LocalDate.now();
        LocalDate expenseDate = readDate(rowIndex, row, "expenseDate", today, rowErrors);
        LocalDate reimburseDate = readDate(rowIndex, row, "reimburseDate", today, rowErrors);

        if (rowErrors.size() == errorBefore) {
            Map<String, Object> norm = new LinkedHashMap<>();
            putIfNotNull(norm, "projectId", projectId);
            norm.put("claimantType", claimantType);
            putIfNotNull(norm, "claimantId", claimantId);
            norm.put("claimantName", claimantName);
            norm.put("expenseCategory", expenseCategory);
            norm.put("summary", summary);
            norm.put("amount", toCanonicalDecimal(amount));
            norm.put("expenseDate", expenseDate.toString());
            norm.put("reimburseDate", reimburseDate.toString());
            putIfNotNull(norm, "originalPayChannel", payChannel);
            putIfNotNull(norm, "remark", trimStr(row.get("remark")));
            normalizedRows.add(norm);
        }
    }

    private void validateOwnerSuppliedInRow(int rowIndex, Long defaultProjectId, Map<String, Object> row,
                                            List<RowError> rowErrors, List<Map<String, Object>> normalizedRows) {
        int errorBefore = rowErrors.size();
        Long projectId = readLong(rowIndex, row, "projectId", rowErrors);
        if (projectId == null) {
            projectId = defaultProjectId;
        }
        if (projectId == null) {
            rowErrors.add(new RowError(rowIndex, "projectId", "项目编号 projectId 不能为空"));
        }

        Long warehouseId = readLong(rowIndex, row, "warehouseId", rowErrors);
        if (warehouseId == null && row.get("warehouseId") == null && projectId != null) {
            warehouseId = resolveWarehouseId(projectId);
        }
        if (warehouseId == null && row.get("warehouseId") == null) {
            rowErrors.add(new RowError(rowIndex, "warehouseId", "现场仓编号 warehouseId 不能为空且项目下无默认现场仓"));
        }

        Long contractId = readLong(rowIndex, row, "contractId", rowErrors);
        Long customerId = readLong(rowIndex, row, "customerId", rowErrors);
        LocalDateTime inTime = readDateTime(rowIndex, row, "inTime", LocalDateTime.now().withNano(0), rowErrors);
        LocalDate arrivalDate = readDate(rowIndex, row, "arrivalDate", null, rowErrors);

        Object rawItemsObj = row.get("items");
        List<Map<String, Object>> normItems = new ArrayList<>();
        if (!(rawItemsObj instanceof List<?> rawItems) || rawItems.isEmpty()) {
            rowErrors.add(new RowError(rowIndex, "items", "甲供入库明细 items 不能为空"));
        } else {
            for (int j = 0; j < rawItems.size(); j++) {
                Object itemObj = rawItems.get(j);
                String prefix = "items[" + j + "]";
                if (!(itemObj instanceof Map<?, ?> itemMap)) {
                    rowErrors.add(new RowError(rowIndex, prefix, "入库明细行必须是 JSON 对象"));
                    continue;
                }
                Long pricingItemId = readLong(rowIndex, itemMap, "pricingItemId", prefix + ".pricingItemId", rowErrors);
                if (pricingItemId == null && itemMap.get("pricingItemId") == null) {
                    rowErrors.add(new RowError(rowIndex, prefix + ".pricingItemId", "计价清单项编号 pricingItemId 不能为空"));
                }
                BigDecimal count = readDecimal(rowIndex, itemMap, "count", prefix + ".count", rowErrors);
                if (count == null && itemMap.get("count") == null) {
                    rowErrors.add(new RowError(rowIndex, prefix + ".count", "数量 count 不能为空"));
                } else if (count != null && count.signum() <= 0) {
                    rowErrors.add(new RowError(rowIndex, prefix + ".count", "数量 count 必须大于 0"));
                }

                if (pricingItemId != null && count != null && count.signum() > 0) {
                    Map<String, Object> normItem = new LinkedHashMap<>();
                    normItem.put("pricingItemId", pricingItemId);
                    normItem.put("count", toCanonicalDecimal(count));
                    putIfNotNull(normItem, "remark", trimStr(itemMap.get("remark")));
                    normItems.add(normItem);
                }
            }
        }

        if (rowErrors.size() == errorBefore) {
            Map<String, Object> norm = new LinkedHashMap<>();
            norm.put("projectId", projectId);
            putIfNotNull(norm, "contractId", contractId);
            norm.put("warehouseId", warehouseId);
            putIfNotNull(norm, "customerId", customerId);
            norm.put("inTime", inTime.toString());
            putIfNotNull(norm, "arrivalDate", arrivalDate != null ? arrivalDate.toString() : null);
            putIfNotNull(norm, "truckNo", trimStr(row.get("truckNo")));
            putIfNotNull(norm, "fileUrl", trimStr(row.get("fileUrl")));
            putIfNotNull(norm, "remark", trimStr(row.get("remark")));
            norm.put("items", normItems);
            normalizedRows.add(norm);
        }
    }

    private void validateDailyMeasureRow(int rowIndex, Long defaultProjectId, Map<String, Object> row,
                                         List<RowError> rowErrors, List<Map<String, Object>> normalizedRows) {
        int errorBefore = rowErrors.size();
        Long projectId = readLong(rowIndex, row, "projectId", rowErrors);
        if (projectId == null) {
            projectId = defaultProjectId;
        }
        if (projectId == null) {
            rowErrors.add(new RowError(rowIndex, "projectId", "项目编号 projectId 不能为空"));
        }

        Long warehouseId = readLong(rowIndex, row, "warehouseId", rowErrors);
        if (warehouseId == null && row.get("warehouseId") == null && projectId != null) {
            warehouseId = resolveWarehouseId(projectId);
        }
        if (warehouseId == null && row.get("warehouseId") == null) {
            rowErrors.add(new RowError(rowIndex, "warehouseId", "现场仓编号 warehouseId 不能为空且项目下无默认现场仓"));
        }

        Long contractId = readLong(rowIndex, row, "contractId", rowErrors);
        if (contractId == null && row.get("contractId") == null && projectId != null) {
            contractId = resolveOwnerContractId(projectId);
        }
        if (contractId == null && row.get("contractId") == null) {
            rowErrors.add(new RowError(rowIndex, "contractId", "合同编号 contractId 不能为空且项目下无生效业主/补充合同"));
        }

        LocalDate measureDate = readDate(rowIndex, row, "measureDate", LocalDate.now(), rowErrors);

        Object rawItemsObj = row.get("items");
        List<Map<String, Object>> normItems = new ArrayList<>();
        if (!(rawItemsObj instanceof List<?> rawItems) || rawItems.isEmpty()) {
            rowErrors.add(new RowError(rowIndex, "items", "每日计量明细 items 不能为空"));
        } else {
            for (int j = 0; j < rawItems.size(); j++) {
                Object itemObj = rawItems.get(j);
                String prefix = "items[" + j + "]";
                if (!(itemObj instanceof Map<?, ?> itemMap)) {
                    rowErrors.add(new RowError(rowIndex, prefix, "计量明细行必须是 JSON 对象"));
                    continue;
                }
                int itemErrBefore = rowErrors.size();
                String workCategory = StrUtil.blankToDefault(trimStr(itemMap.get("workCategory")),
                        MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory()).toUpperCase(Locale.ROOT);
                if (!MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(workCategory)
                        && !MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(workCategory)) {
                    rowErrors.add(new RowError(rowIndex, prefix + ".workCategory",
                            "作业分类 workCategory 仅支持 NEW_INSTALL 或 DEMOLITION"));
                }

                Long pricingItemId = readLong(rowIndex, itemMap, "pricingItemId", prefix + ".pricingItemId", rowErrors);
                BigDecimal quantity = readDecimal(rowIndex, itemMap, "quantity", prefix + ".quantity", rowErrors);
                if (quantity == null && itemMap.get("quantity") == null) {
                    rowErrors.add(new RowError(rowIndex, prefix + ".quantity", "计量数量 quantity 不能为空"));
                } else if (quantity != null && quantity.signum() <= 0) {
                    rowErrors.add(new RowError(rowIndex, prefix + ".quantity", "计量数量 quantity 必须大于 0"));
                }

                BigDecimal priceFactor = readDecimal(rowIndex, itemMap, "priceFactor", prefix + ".priceFactor", rowErrors);
                if (priceFactor != null && priceFactor.signum() < 0) {
                    rowErrors.add(new RowError(rowIndex, prefix + ".priceFactor", "计价系数 priceFactor 不能为负"));
                }
                BigDecimal unitPrice = readDecimal(rowIndex, itemMap, "unitPrice", prefix + ".unitPrice", rowErrors);
                if (unitPrice != null && unitPrice.signum() < 0) {
                    rowErrors.add(new RowError(rowIndex, prefix + ".unitPrice", "单价 unitPrice 不能为负"));
                }

                String sourceMode = trimStr(itemMap.get("sourceMode"));
                if (MeasurementWorkCategoryEnum.NEW_INSTALL.getCategory().equals(workCategory)) {
                    if (pricingItemId == null && itemMap.get("pricingItemId") == null) {
                        rowErrors.add(new RowError(rowIndex, prefix + ".pricingItemId", "装新计量项必须提供 pricingItemId"));
                    }
                } else if (MeasurementWorkCategoryEnum.DEMOLITION.getCategory().equals(workCategory)) {
                    boolean isCustom = "CUSTOM".equalsIgnoreCase(sourceMode) || pricingItemId == null;
                    if (isCustom) {
                        if (StrUtil.isBlank(trimStr(itemMap.get("itemName")))) {
                            rowErrors.add(new RowError(rowIndex, prefix + ".itemName", "非标拆除项名称 itemName 不能为空"));
                        }
                        if (StrUtil.isBlank(trimStr(itemMap.get("unit")))) {
                            rowErrors.add(new RowError(rowIndex, prefix + ".unit", "非标拆除项单位 unit 不能为空"));
                        }
                        if (unitPrice == null && itemMap.get("unitPrice") == null) {
                            rowErrors.add(new RowError(rowIndex, prefix + ".unitPrice", "非标拆除项单价 unitPrice 不能为空"));
                        }
                    }
                }

                if (rowErrors.size() == itemErrBefore) {
                    Map<String, Object> normItem = new LinkedHashMap<>();
                    normItem.put("workCategory", workCategory);
                    putIfNotNull(normItem, "sourceMode", sourceMode != null ? sourceMode.toUpperCase(Locale.ROOT) : null);
                    putIfNotNull(normItem, "pricingItemId", pricingItemId);
                    putIfNotNull(normItem, "category", trimStr(itemMap.get("category")));
                    putIfNotNull(normItem, "itemCode", trimStr(itemMap.get("itemCode")));
                    putIfNotNull(normItem, "itemName", trimStr(itemMap.get("itemName")));
                    putIfNotNull(normItem, "material", trimStr(itemMap.get("material")));
                    putIfNotNull(normItem, "materialGrade", trimStr(itemMap.get("materialGrade")));
                    putIfNotNull(normItem, "connMethod", trimStr(itemMap.get("connMethod")));
                    putIfNotNull(normItem, "dn", trimStr(itemMap.get("dn")));
                    putIfNotNull(normItem, "spec", trimStr(itemMap.get("spec")));
                    putIfNotNull(normItem, "unit", trimStr(itemMap.get("unit")));
                    normItem.put("quantity", toCanonicalDecimal(quantity));
                    putIfNotNull(normItem, "priceFactor", toCanonicalDecimal(priceFactor));
                    putIfNotNull(normItem, "unitPrice", toCanonicalDecimal(unitPrice));
                    putIfNotNull(normItem, "remark", trimStr(itemMap.get("remark")));
                    normItems.add(normItem);
                }
            }
        }

        if (rowErrors.size() == errorBefore) {
            Map<String, Object> norm = new LinkedHashMap<>();
            norm.put("projectId", projectId);
            norm.put("contractId", contractId);
            norm.put("warehouseId", warehouseId);
            norm.put("measureDate", measureDate.toString());
            putIfNotNull(norm, "remark", trimStr(row.get("remark")));
            norm.put("items", normItems);
            normalizedRows.add(norm);
        }
    }

    // ========== 单事务执行提交 ==========

    private List<Long> executeCommit(String op, List<Map<String, Object>> rows) {
        if ("MACHINE_SHIFT_CREATE".equals(op)) {
            List<MachineShiftSaveReqVO> shiftReqs = new ArrayList<>(rows.size());
            for (Map<String, Object> row : rows) {
                MachineShiftSaveReqVO req = new MachineShiftSaveReqVO();
                req.setProjectId(McpToolSupport.toLong(row.get("projectId")));
                req.setMachineId(McpToolSupport.toLong(row.get("machineId")));
                req.setContractId(McpToolSupport.toLong(row.get("contractId")));
                req.setWorkDate(McpToolSupport.parseDate(McpToolSupport.toStr(row.get("workDate")), null));
                req.setShiftDays(McpToolSupport.toBigDecimal(row.get("shiftDays")));
                req.setDailyRate(McpToolSupport.toBigDecimal(row.get("dailyRate")));
                req.setOvertimeConfirmed(McpToolSupport.toBoolean(row.get("overtimeConfirmed")));
                req.setOvertimeReason(McpToolSupport.toStr(row.get("overtimeReason")));
                req.setOperatorName(McpToolSupport.toStr(row.get("operatorName")));
                req.setWorkContent(McpToolSupport.toStr(row.get("workContent")));
                req.setRemark(McpToolSupport.toStr(row.get("remark")));
                shiftReqs.add(req);
            }
            List<Long> ids = machineShiftService.batchCreateShifts(shiftReqs);
            return ids != null ? ids : Collections.emptyList();
        }

        List<Long> createdIds = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            switch (op) {
                case "WORKER_CREATE" -> createdIds.add(commitWorkerRow(row));
                case "SUPPLIER_CREATE" -> createdIds.add(commitSupplierRow(row));
                case "CATALOG_CREATE" -> createdIds.add(commitCatalogRow(row));
                case "MACHINE_CREATE" -> createdIds.add(commitMachineRow(row));
                case "REIMBURSE_DRAFT_CREATE" -> createdIds.add(commitReimburseRow(row));
                case "OWNER_SUPPLIED_IN_CREATE" -> createdIds.add(commitOwnerSuppliedInRow(row));
                case "DAILY_MEASURE_DRAFT_CREATE" -> createdIds.add(commitDailyMeasureRow(row));
                default -> throw new IllegalArgumentException("不支持的批量操作类型：" + op);
            }
        }
        return createdIds;
    }

    private Long commitWorkerRow(Map<String, Object> row) {
        WorkerSaveReqVO req = new WorkerSaveReqVO();
        req.setName(McpToolSupport.toStr(row.get("name")));
        req.setIdCard(McpToolSupport.toStr(row.get("idCard")));
        req.setMobile(McpToolSupport.toStr(row.get("mobile")));
        req.setWorkTypeId(McpToolSupport.toLong(row.get("workTypeId")));
        req.setDefaultDailyWage(McpToolSupport.toBigDecimal(row.get("defaultDailyWage")));
        req.setBankName(McpToolSupport.toStr(row.get("bankName")));
        req.setBankAccount(McpToolSupport.toStr(row.get("bankAccount")));
        req.setBankAccountName(McpToolSupport.toStr(row.get("bankAccountName")));
        req.setTaxType(McpToolSupport.toStr(row.get("taxType")));
        req.setEntryDate(McpToolSupport.parseDate(McpToolSupport.toStr(row.get("entryDate")), null));
        req.setLeaveDate(McpToolSupport.parseDate(McpToolSupport.toStr(row.get("leaveDate")), null));
        Integer status = McpToolSupport.toInteger(row.get("status"));
        req.setStatus(status != null ? status : WorkerStatusEnum.DISABLED.getStatus());
        req.setRemark(McpToolSupport.toStr(row.get("remark")));
        return workerService.createWorker(req);
    }

    private Long commitSupplierRow(Map<String, Object> row) {
        ErpSupplierQuickCreateReqVO req = new ErpSupplierQuickCreateReqVO();
        req.setName(McpToolSupport.toStr(row.get("name")));
        req.setSupplierType(McpToolSupport.toStr(row.get("supplierType")));
        req.setContact(McpToolSupport.toStr(row.get("contact")));
        req.setMobile(McpToolSupport.toStr(row.get("mobile")));
        req.setTaxPercent(McpToolSupport.toBigDecimal(row.get("taxPercent")));
        return supplierService.quickCreateSupplier(req);
    }

    private Long commitCatalogRow(Map<String, Object> row) {
        ErpPurchaseCatalogSaveReqVO req = new ErpPurchaseCatalogSaveReqVO();
        req.setName(McpToolSupport.toStr(row.get("name")));
        req.setSupplierId(McpToolSupport.toLong(row.get("supplierId")));
        req.setUnit(McpToolSupport.toStr(row.get("unit")));
        req.setCategory(McpToolSupport.toStr(row.get("category")));
        req.setSpec(McpToolSupport.toStr(row.get("spec")));
        req.setRefUnitPrice(McpToolSupport.toBigDecimal(row.get("refUnitPrice")));
        req.setDefaultInvoiceType(McpToolSupport.toStr(row.get("defaultInvoiceType")));
        req.setDefaultTaxPercent(McpToolSupport.toBigDecimal(row.get("defaultTaxPercent")));
        req.setStatus(McpToolSupport.toInteger(row.get("status")));
        req.setRemark(McpToolSupport.toStr(row.get("remark")));
        return purchaseCatalogService.createPurchaseCatalog(req);
    }

    private Long commitMachineRow(Map<String, Object> row) {
        MachineSaveReqVO req = new MachineSaveReqVO();
        req.setName(McpToolSupport.toStr(row.get("name")));
        req.setModel(McpToolSupport.toStr(row.get("model")));
        req.setPlateOrSerial(McpToolSupport.toStr(row.get("plateOrSerial")));
        req.setOwnershipType(McpToolSupport.toStr(row.get("ownershipType")));
        req.setSupplierId(McpToolSupport.toLong(row.get("supplierId")));
        req.setBillingUnit(McpToolSupport.toStr(row.get("billingUnit")));
        req.setDefaultDailyRate(McpToolSupport.toBigDecimal(row.get("defaultDailyRate")));
        req.setFuelIncluded(McpToolSupport.toBoolean(row.get("fuelIncluded")));
        req.setRepairIncluded(McpToolSupport.toBoolean(row.get("repairIncluded")));
        req.setStatus(McpToolSupport.toInteger(row.get("status")));
        req.setRemark(McpToolSupport.toStr(row.get("remark")));
        return machineService.createMachine(req);
    }

    private Long commitReimburseRow(Map<String, Object> row) {
        ReimburseSaveReqVO req = new ReimburseSaveReqVO();
        req.setProjectId(McpToolSupport.toLong(row.get("projectId")));
        String claimantType = McpToolSupport.toStr(row.get("claimantType"));
        Long claimantId = McpToolSupport.toLong(row.get("claimantId"));
        req.setApplicantType(claimantType);
        req.setApplicantId(claimantId != null ? claimantId : 0L);
        req.setClaimantType(claimantType);
        req.setClaimantId(claimantId);
        req.setClaimantName(McpToolSupport.toStr(row.get("claimantName")));
        req.setExpenseCategory(McpToolSupport.toStr(row.get("expenseCategory")));
        req.setSummary(McpToolSupport.toStr(row.get("summary")));
        req.setAmount(McpToolSupport.toBigDecimal(row.get("amount")));
        req.setExpenseDate(McpToolSupport.parseDate(McpToolSupport.toStr(row.get("expenseDate")), LocalDate.now()));
        req.setReimburseDate(McpToolSupport.parseDate(McpToolSupport.toStr(row.get("reimburseDate")), LocalDate.now()));
        req.setOriginalPayChannel(McpToolSupport.toStr(row.get("originalPayChannel")));
        req.setRemark(McpToolSupport.toStr(row.get("remark")));
        return reimburseService.createReimburse(req);
    }

    @SuppressWarnings("unchecked")
    private Long commitOwnerSuppliedInRow(Map<String, Object> row) {
        ErpOwnerSuppliedInSaveReqVO req = new ErpOwnerSuppliedInSaveReqVO();
        req.setProjectId(McpToolSupport.toLong(row.get("projectId")));
        req.setContractId(McpToolSupport.toLong(row.get("contractId")));
        req.setWarehouseId(McpToolSupport.toLong(row.get("warehouseId")));
        req.setCustomerId(McpToolSupport.toLong(row.get("customerId")));
        req.setInTime(McpToolSupport.parseDateTime(McpToolSupport.toStr(row.get("inTime")), null));
        req.setArrivalDate(McpToolSupport.parseDate(McpToolSupport.toStr(row.get("arrivalDate")), null));
        req.setTruckNo(McpToolSupport.toStr(row.get("truckNo")));
        req.setFileUrl(McpToolSupport.toStr(row.get("fileUrl")));
        req.setRemark(McpToolSupport.toStr(row.get("remark")));

        List<Map<String, Object>> rawItems = (List<Map<String, Object>>) row.get("items");
        List<ErpOwnerSuppliedInSaveReqVO.Item> items = new ArrayList<>(rawItems.size());
        for (Map<String, Object> rawItem : rawItems) {
            ErpOwnerSuppliedInSaveReqVO.Item item = new ErpOwnerSuppliedInSaveReqVO.Item();
            item.setPricingItemId(McpToolSupport.toLong(rawItem.get("pricingItemId")));
            item.setCount(McpToolSupport.toBigDecimal(rawItem.get("count")));
            item.setRemark(McpToolSupport.toStr(rawItem.get("remark")));
            items.add(item);
        }
        req.setItems(items);
        return ownerSuppliedInService.createOwnerSuppliedIn(req);
    }

    @SuppressWarnings("unchecked")
    private Long commitDailyMeasureRow(Map<String, Object> row) {
        EngDailyMeasureSaveReqVO req = new EngDailyMeasureSaveReqVO();
        req.setProjectId(McpToolSupport.toLong(row.get("projectId")));
        req.setContractId(McpToolSupport.toLong(row.get("contractId")));
        req.setWarehouseId(McpToolSupport.toLong(row.get("warehouseId")));
        req.setMeasureDate(McpToolSupport.parseDate(McpToolSupport.toStr(row.get("measureDate")), null));
        req.setRemark(McpToolSupport.toStr(row.get("remark")));

        List<Map<String, Object>> rawItems = (List<Map<String, Object>>) row.get("items");
        List<EngDailyMeasureItemSaveReqVO> items = new ArrayList<>(rawItems.size());
        for (Map<String, Object> rawItem : rawItems) {
            EngDailyMeasureItemSaveReqVO item = new EngDailyMeasureItemSaveReqVO();
            item.setWorkCategory(McpToolSupport.toStr(rawItem.get("workCategory")));
            item.setSourceMode(McpToolSupport.toStr(rawItem.get("sourceMode")));
            item.setPricingItemId(McpToolSupport.toLong(rawItem.get("pricingItemId")));
            item.setCategory(McpToolSupport.toStr(rawItem.get("category")));
            item.setItemCode(McpToolSupport.toStr(rawItem.get("itemCode")));
            item.setItemName(McpToolSupport.toStr(rawItem.get("itemName")));
            item.setMaterial(McpToolSupport.toStr(rawItem.get("material")));
            item.setMaterialGrade(McpToolSupport.toStr(rawItem.get("materialGrade")));
            item.setConnMethod(McpToolSupport.toStr(rawItem.get("connMethod")));
            item.setDn(McpToolSupport.toStr(rawItem.get("dn")));
            item.setSpec(McpToolSupport.toStr(rawItem.get("spec")));
            item.setUnit(McpToolSupport.toStr(rawItem.get("unit")));
            item.setQuantity(McpToolSupport.toBigDecimal(rawItem.get("quantity")));
            item.setPriceFactor(McpToolSupport.toBigDecimal(rawItem.get("priceFactor")));
            item.setUnitPrice(McpToolSupport.toBigDecimal(rawItem.get("unitPrice")));
            item.setRemark(McpToolSupport.toStr(rawItem.get("remark")));
            items.add(item);
        }
        req.setItems(items);
        return dailyMeasureService.createDailyMeasure(req);
    }

    // ========== 自动补齐与类型解析辅助 ==========

    private Long resolveWarehouseId(Long projectId) {
        if (projectWarehouseMapper == null || projectId == null) {
            return null;
        }
        ErpProjectWarehouseDO def = projectWarehouseMapper.selectDefaultByProjectId(projectId);
        if (def != null) {
            return def.getWarehouseId();
        }
        List<ErpProjectWarehouseDO> list = projectWarehouseMapper.selectListByProjectId(projectId);
        return CollUtil.isNotEmpty(list) ? list.get(0).getWarehouseId() : null;
    }

    private Long resolveOwnerContractId(Long projectId) {
        if (contractMapper == null || projectId == null) {
            return null;
        }
        List<ErpContractDO> contracts = contractMapper.selectListByProjectId(projectId);
        if (CollUtil.isEmpty(contracts)) {
            return null;
        }
        Long supplementFallbackId = null;
        for (ErpContractDO contract : contracts) {
            if (contract == null || !Objects.equals(contract.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus())) {
                continue;
            }
            if (ContractTypeEnum.OWNER.getType().equals(contract.getContractType())) {
                return contract.getId();
            }
            if (supplementFallbackId == null && ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType())) {
                supplementFallbackId = contract.getId();
            }
        }
        return supplementFallbackId;
    }

    private Long readLong(int rowIndex, Map<?, ?> row, String field, List<RowError> rowErrors) {
        return readLong(rowIndex, row, field, field, rowErrors);
    }

    private Long readLong(int rowIndex, Map<?, ?> row, String key, String errorField, List<RowError> rowErrors) {
        Object val = row.get(key);
        if (val == null) {
            return null;
        }
        try {
            return McpToolSupport.toLong(val);
        } catch (Exception ex) {
            rowErrors.add(new RowError(rowIndex, errorField, errorField + " 必须是合法整数"));
            return null;
        }
    }

    private Integer readInteger(int rowIndex, Map<?, ?> row, String field, List<RowError> rowErrors) {
        Object val = row.get(field);
        if (val == null) {
            return null;
        }
        try {
            return McpToolSupport.toInteger(val);
        } catch (Exception ex) {
            rowErrors.add(new RowError(rowIndex, field, field + " 必须是合法整数"));
            return null;
        }
    }

    private BigDecimal readDecimal(int rowIndex, Map<?, ?> row, String field, List<RowError> rowErrors) {
        return readDecimal(rowIndex, row, field, field, rowErrors);
    }

    private BigDecimal readDecimal(int rowIndex, Map<?, ?> row, String key, String errorField, List<RowError> rowErrors) {
        Object val = row.get(key);
        if (val == null) {
            return null;
        }
        try {
            return McpToolSupport.toBigDecimal(val);
        } catch (Exception ex) {
            rowErrors.add(new RowError(rowIndex, errorField, errorField + " 必须是合法数字"));
            return null;
        }
    }

    private Boolean readBoolean(int rowIndex, Map<?, ?> row, String field, List<RowError> rowErrors) {
        Object val = row.get(field);
        if (val == null) {
            return null;
        }
        if (val instanceof Boolean b) {
            return b;
        }
        String s = val.toString().trim().toLowerCase(Locale.ROOT);
        if (StrUtil.isBlank(s)) {
            return null;
        }
        if ("true".equals(s)) {
            return Boolean.TRUE;
        }
        if ("false".equals(s)) {
            return Boolean.FALSE;
        }
        rowErrors.add(new RowError(rowIndex, field, field + " 必须是布尔值 true/false"));
        return null;
    }

    private LocalDate readDate(int rowIndex, Map<?, ?> row, String field, LocalDate defaultValue, List<RowError> rowErrors) {
        String raw = McpToolSupport.toStr(row.get(field));
        if (StrUtil.isBlank(raw)) {
            return defaultValue;
        }
        try {
            return McpToolSupport.parseDate(raw, defaultValue);
        } catch (IllegalArgumentException ex) {
            rowErrors.add(new RowError(rowIndex, field, ex.getMessage()));
            return null;
        }
    }

    private LocalDateTime readDateTime(int rowIndex, Map<?, ?> row, String field, LocalDateTime defaultValue,
                                       List<RowError> rowErrors) {
        String raw = McpToolSupport.toStr(row.get(field));
        if (StrUtil.isBlank(raw)) {
            return defaultValue;
        }
        try {
            return McpToolSupport.parseDateTime(raw, defaultValue);
        } catch (IllegalArgumentException ex) {
            rowErrors.add(new RowError(rowIndex, field, ex.getMessage()));
            return null;
        }
    }

    private String trimStr(Object val) {
        return val == null ? null : StrUtil.trimToNull(val.toString());
    }

    private String toCanonicalDecimal(BigDecimal value) {
        if (value == null) {
            return null;
        }
        BigDecimal stripped = value.stripTrailingZeros();
        return (stripped.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO : stripped).toPlainString();
    }

    private void putIfNotNull(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }

}
