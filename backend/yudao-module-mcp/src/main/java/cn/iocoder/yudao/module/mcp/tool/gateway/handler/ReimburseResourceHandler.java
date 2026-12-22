package cn.iocoder.yudao.module.mcp.tool.gateway.handler;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.ReimburseTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpGatewayPayloadSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpResourceHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 报销资源处理器（REIMBURSE）
 */
@Component
@RequiredArgsConstructor
public class ReimburseResourceHandler implements McpResourceHandler {

    private static final Set<String> RESOURCES = Set.of("REIMBURSE");

    private final ReimburseTool reimburseTool;

    @Override
    public Set<String> readableResources() {
        return RESOURCES;
    }

    @Override
    public Set<String> writableResources() {
        return RESOURCES;
    }

    @Override
    public McpToolResult query(String resource,
                               Long projectId,
                               Map<String, Object> filters,
                               Integer pageNo,
                               Integer pageSize) {
        return reimburseTool.erpQueryReimburses(
                projectId,
                McpToolSupport.toStr(filters.get("claimantName")),
                McpToolSupport.toInteger(filters.get("status")),
                McpToolSupport.toStr(filters.get("expenseCategory")),
                McpToolSupport.toStr(filters.get("startDate")),
                McpToolSupport.toStr(filters.get("endDate")),
                pageNo,
                pageSize);
    }

    @Override
    public List<String> validateDryRun(String resource,
                                       String rowAction,
                                       Long defaultProjectId,
                                       Map<String, Object> row) {
        List<String> errors = new ArrayList<>();
        BigDecimal amount = McpToolSupport.toBigDecimal(row.get("amount"));
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            errors.add("报销金额 amount 必须大于 0");
        }
        if (StrUtil.isBlank(McpToolSupport.toStr(row.get("claimantName")))
                && McpToolSupport.toLong(row.get("claimantId")) == null) {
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
        return errors;
    }

    @Override
    public McpToolResult write(String resource,
                               String action,
                               Long effectiveProjectId,
                               Map<String, Object> row,
                               String idempotencyKey) {
        return reimburseTool.erpCreateReimburseDraft(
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
                McpGatewayPayloadSupport.toStringList(row.get("receiptImagePaths")),
                McpToolSupport.toBoolean(row.get("confirmAmountMismatch")),
                McpToolSupport.toLong(row.get("machineId")),
                McpToolSupport.toBoolean(row.get("allowIncludedOverride")),
                McpToolSupport.toStr(row.get("remark")),
                idempotencyKey);
    }

}
