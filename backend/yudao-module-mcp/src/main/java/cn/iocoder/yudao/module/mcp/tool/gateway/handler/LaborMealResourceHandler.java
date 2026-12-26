package cn.iocoder.yudao.module.mcp.tool.gateway.handler;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.enums.MealTypeEnum;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.LaborMealTool;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpGatewayPayloadSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpResourceHandler;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 劳务餐费资源处理器（MEAL_RECORD / MEAL_SETTLEMENT / ATTENDANCE_MEAL_MATRIX）
 */
@Component
@RequiredArgsConstructor
public class LaborMealResourceHandler implements McpResourceHandler {

    private static final Set<String> READABLE = Set.of("MEAL_RECORD", "MEAL_SETTLEMENT", "ATTENDANCE_MEAL_MATRIX");
    private static final Set<String> WRITABLE = Set.of("MEAL_RECORD");

    private final LaborMealTool laborMealTool;
    private final ObjectMapper objectMapper;

    @Override
    public Set<String> readableResources() {
        return READABLE;
    }

    @Override
    public Set<String> writableResources() {
        return WRITABLE;
    }

    @Override
    public McpToolResult query(String resource,
                               Long projectId,
                               Map<String, Object> filters,
                               Integer pageNo,
                               Integer pageSize) {
        if ("MEAL_RECORD".equals(resource)) {
            return laborMealTool.erpQueryMealRecords(
                    projectId,
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    McpToolSupport.toStr(filters.get("mealType")),
                    McpToolSupport.toInteger(filters.get("status")),
                    McpToolSupport.toInteger(filters.get("paymentStatus")),
                    McpToolSupport.toStr(filters.get("payeeName")),
                    pageNo,
                    pageSize);
        }
        if ("MEAL_SETTLEMENT".equals(resource)) {
            return laborMealTool.erpQueryMealSettlements(
                    projectId,
                    McpToolSupport.toStr(filters.get("keyword")),
                    McpToolSupport.toStr(filters.get("startDate")),
                    McpToolSupport.toStr(filters.get("endDate")),
                    McpToolSupport.toStr(filters.get("payeeName")),
                    McpToolSupport.toInteger(filters.get("paymentStatus")),
                    pageNo,
                    pageSize);
        }
        if ("ATTENDANCE_MEAL_MATRIX".equals(resource)) {
            return laborMealTool.erpQueryAttendanceMealMatrix(
                    projectId,
                    McpToolSupport.toStr(filters.get("month")));
        }
        return McpToolResult.validationError("未实现的查询资源：" + resource);
    }

    @Override
    public List<String> validateDryRun(String resource,
                                       String rowAction,
                                       Long defaultProjectId,
                                       Map<String, Object> row) {
        List<String> errors = new ArrayList<>();
        if (defaultProjectId == null && McpToolSupport.toLong(row.get("projectId")) == null) {
            errors.add("餐费记录需要提供 projectId");
        }
        String mealType = McpToolSupport.toStr(row.get("mealType"));
        if (StrUtil.isBlank(mealType)) {
            errors.add("餐费记录需要提供 mealType（LUNCH 或 DINNER）");
        } else if (!MealTypeEnum.isValid(mealType.trim().toUpperCase(Locale.ROOT))) {
            errors.add("餐次 mealType 仅支持 LUNCH（中餐）或 DINNER（晚餐）");
        }
        Object rawItems = row.get("items");
        boolean hasItems = rawItems instanceof Collection<?> c && !c.isEmpty();
        List<String> workerNames = McpGatewayPayloadSupport.toStringList(row.get("workerNames"));
        boolean hasWorkerNames = CollUtil.isNotEmpty(workerNames);
        if (!hasItems && !hasWorkerNames) {
            errors.add("餐费记录需要提供非空的 items 或 workerNames");
        }
        Object rawUnitPrice = row.get("unitPrice");
        if (rawUnitPrice != null && StrUtil.isNotBlank(String.valueOf(rawUnitPrice))) {
            try {
                BigDecimal unitPrice = McpToolSupport.toBigDecimal(rawUnitPrice);
                if (unitPrice != null && unitPrice.signum() <= 0) {
                    errors.add("餐标单价 unitPrice 必须大于 0");
                }
            } catch (NumberFormatException ex) {
                errors.add("餐标单价 unitPrice 不是有效数字");
            }
        }
        return errors;
    }

    @Override
    public McpToolResult write(String resource,
                               String action,
                               Long effectiveProjectId,
                               Map<String, Object> row,
                               String idempotencyKey) {
        return laborMealTool.erpSaveMealRecordDraft(
                effectiveProjectId,
                McpToolSupport.toStr(row.get("mealDate")),
                McpToolSupport.toStr(row.get("mealType")),
                McpToolSupport.toBigDecimal(row.get("unitPrice")),
                McpToolSupport.toStr(row.get("payeeName")),
                McpGatewayPayloadSupport.toStringList(row.get("workerNames")),
                McpGatewayPayloadSupport.convertList(
                        objectMapper,
                        row.get("items"),
                        new TypeReference<List<LaborMealTool.MealRecordLineItem>>() {}),
                McpToolSupport.toStr(row.get("remark")),
                idempotencyKey);
    }

}
