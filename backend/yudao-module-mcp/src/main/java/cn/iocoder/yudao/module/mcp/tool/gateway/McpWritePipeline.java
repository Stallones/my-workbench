package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * ERP MCP 统一写入流水线：
 * 财务红线拦截 → 资源与动作校验 → 行级权限 → 目录白名单/Dry-Run 校验 → 幂等预占与指纹 → 委托 Handler 逐行执行。
 */
@Component
@RequiredArgsConstructor
public class McpWritePipeline {

    private static final List<String> DRY_RUN_DATE_KEYS = List.of(
            "entryDate", "leaveDate", "workDate", "mealDate", "expenseDate",
            "arrivalDate", "measureDate", "occurDate", "logDate");
    private static final List<String> DRY_RUN_DATETIME_KEYS = List.of("orderTime", "inTime", "outTime");

    private final ErpResourceCatalog catalog;
    private final SecurityFrameworkService securityFrameworkService;
    private final McpIdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;
    private final McpResourceHandlerRegistry handlerRegistry;

    public McpToolResult execute(String resource,
                                 String action,
                                 Long projectId,
                                 JsonNode recordsJson,
                                 String idempotencyKey) {
        return execute(resource, action, projectId, recordsJson, idempotencyKey, false);
    }

    public McpToolResult execute(String resource,
                                 String action,
                                 Long projectId,
                                 JsonNode recordsJson,
                                 String idempotencyKey,
                                 boolean compactReceipt) {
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
        String actualResource = resolveActualResource(res);

        McpAuditContext.setModule(spec.getModule());
        McpAuditContext.setActionType(validateOnly ? "VALIDATE" : ("MEMORY".equals(res) ? "MEMORY" : "WRITE"));
        McpAuditContext.setBizRef(actualResource, null, null);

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
            rows = McpGatewayPayloadSupport.parseRecordsJson(objectMapper, recordsJson, ErpGatewayTool.MAX_WRITE_ROWS);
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
            McpToolResult singleResult;
            try {
                singleResult = executeSingleWrite(res, rowAct, projectId, row, null, compactReceipt);
            } catch (AccessDeniedException | ServiceException | IllegalArgumentException ex) {
                releaseWriteReservation(reservation);
                throw ex;
            } catch (RuntimeException ex) {
                McpToolResult ambiguous = buildSingleAmbiguousResult(res, actualResource, ex);
                return finishWriteReservation(reservation, ambiguous, true);
            }
            attachActualResource(singleResult, res, actualResource);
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
                McpToolResult rowRes = executeSingleWrite(res, rowAct, projectId, row, null, compactReceipt);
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
        if (!actualResource.equals(res)) {
            data.put("actualResource", actualResource);
        }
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
        McpAuditContext.setBizRef(actualResource, firstId, bizNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(actualResource, firstId, bizNo);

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

    private McpToolResult executeSingleWrite(String res,
                                             String action,
                                             Long defaultProjectId,
                                             Map<String, Object> row,
                                             String idempotencyKey,
                                             boolean compactReceipt) {
        Long rowProjectId = McpToolSupport.toLong(row.get("projectId"));
        Long effectiveProjectId = rowProjectId != null ? rowProjectId : defaultProjectId;
        if (effectiveProjectId != null) {
            McpAuditContext.setProjectId(effectiveProjectId);
        }
        McpResourceHandler handler = handlerRegistry.findWriteHandler(res);
        if (handler == null) {
            return McpToolResult.validationError("未实现的写入资源：" + res);
        }
        return compactReceipt
                ? handler.write(res, action, effectiveProjectId, row, idempotencyKey, true)
                : handler.write(res, action, effectiveProjectId, row, idempotencyKey);
    }

    private String resolveActualResource(String resource) {
        McpResourceHandler handler = handlerRegistry.findWriteHandler(resource);
        return handler != null ? handler.actualResource(resource) : resource;
    }

    private void attachActualResource(McpToolResult result, String resource, String actualResource) {
        if (result == null || StrUtil.isBlank(actualResource) || actualResource.equals(resource)
                || !(result.getData() instanceof Map<?, ?> rawData)) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : rawData.entrySet()) {
            if (entry.getKey() != null) {
                data.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        data.putIfAbsent("actualResource", actualResource);
        result.setData(data);
    }

    private McpToolResult buildSingleAmbiguousResult(String resource,
                                                     String actualResource,
                                                     RuntimeException ex) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("resource", resource);
        data.put("actualResource", actualResource);
        data.put("totalCount", 1);
        data.put("ambiguousCount", 1);
        return McpToolResult.builder()
                .status(McpToolResult.STATUS_AMBIGUOUS)
                .errorCode("AMBIGUOUS")
                .summary("单条写入执行异常，结果不确定：" + StrUtil.blankToDefault(ex.getMessage(), "系统异常")
                        + "；严禁换新幂等键直接重试，请先按业务字段人工核对")
                .data(data)
                .build();
    }

    private void releaseWriteReservation(WriteReservation reservation) {
        if (reservation == null || reservation.claim() == null) {
            return;
        }
        idempotencyService.releaseReservation("erp_write", reservation.idempotencyKey(),
                reservation.fingerprint(), reservation.claim().reservationToken());
    }

    private McpToolResult executeValidateDryRun(ErpResourceSpec spec,
                                                String res,
                                                Long defaultProjectId,
                                                List<Map<String, Object>> rows) {
        List<Map<String, Object>> rowResults = new ArrayList<>(rows.size());
        List<Map<String, Object>> rowErrors = new ArrayList<>();
        int failedCount = 0;

        for (int i = 0; i < rows.size(); i++) {
            int rowIndex = i + 1;
            Map<String, Object> row = rows.get(i);
            String rowAct = resolveValidateRowAction(spec, row);
            enforceRowPermission(spec, res, rowAct);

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

    private List<String> validateDryRunBusinessRules(String res,
                                                     String rowAct,
                                                     Long defaultProjectId,
                                                     Map<String, Object> row) {
        List<String> errors = new ArrayList<>();
        try {
            for (String dateKey : DRY_RUN_DATE_KEYS) {
                if (row.get(dateKey) != null) {
                    McpToolSupport.parseDate(McpToolSupport.toStr(row.get(dateKey)), null);
                }
            }
            for (String dtKey : DRY_RUN_DATETIME_KEYS) {
                if (row.get(dtKey) != null) {
                    McpToolSupport.parseDateTime(McpToolSupport.toStr(row.get(dtKey)), null);
                }
            }
        } catch (IllegalArgumentException ex) {
            errors.add(ex.getMessage());
            return errors;
        }
        McpResourceHandler handler = handlerRegistry.findWriteHandler(res);
        if (handler != null) {
            errors.addAll(handler.validateDryRun(res, rowAct, defaultProjectId, row));
        }
        return errors;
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

}
