package cn.iocoder.yudao.module.mcp.tool.gateway.handler;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import cn.iocoder.yudao.module.mcp.tool.McpToolSupport;
import cn.iocoder.yudao.module.mcp.tool.PurchaseAndStockTool;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpGatewayPayloadSupport;
import cn.iocoder.yudao.module.mcp.tool.gateway.McpResourceHandler;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 采购与库存资源处理器（STOCK / PURCHASE_ORDER / PURCHASE_IN）
 */
@Component
@RequiredArgsConstructor
public class PurchaseAndStockResourceHandler implements McpResourceHandler {

    private static final Set<String> READABLE = Set.of("STOCK", "PURCHASE_ORDER", "PURCHASE_IN");
    private static final Set<String> WRITABLE = Set.of("PURCHASE_ORDER", "PURCHASE_IN");

    private final PurchaseAndStockTool purchaseAndStockTool;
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
        String queryType = switch (resource) {
            case "STOCK" -> StrUtil.blankToDefault(McpToolSupport.toStr(filters.get("queryType")), "STOCK");
            case "PURCHASE_ORDER" -> "PURCHASE_ORDER";
            default -> "PURCHASE_IN";
        };
        return purchaseAndStockTool.erpQueryStockAndPurchases(
                projectId,
                filters,
                queryType,
                pageNo,
                pageSize);
    }

    @Override
    public List<String> validateDryRun(String resource,
                                       String rowAction,
                                       Long defaultProjectId,
                                       Map<String, Object> row) {
        List<String> errors = new ArrayList<>();
        List<PurchaseAndStockTool.PurchaseLineItem> items = McpGatewayPayloadSupport.convertList(
                objectMapper,
                row.get("items"),
                new TypeReference<List<PurchaseAndStockTool.PurchaseLineItem>>() {});
        if (CollUtil.isEmpty(items)) {
            errors.add("采购明细 items 不能为空");
            return errors;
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
        return errors;
    }

    @Override
    public McpToolResult write(String resource,
                               String action,
                               Long effectiveProjectId,
                               Map<String, Object> row,
                               String idempotencyKey) {
        return write(resource, action, effectiveProjectId, row, idempotencyKey, false);
    }

    @Override
    public McpToolResult write(String resource,
                               String action,
                               Long effectiveProjectId,
                               Map<String, Object> row,
                               String idempotencyKey,
                               boolean compactReceipt) {
        return purchaseAndStockTool.erpPreparePurchaseAndIn(
                effectiveProjectId,
                McpToolSupport.toLong(row.get("supplierId")),
                McpToolSupport.toLong(row.get("warehouseId")),
                McpToolSupport.toStr(row.get("orderTime")),
                McpToolSupport.toStr(row.get("arrivalDate")),
                McpToolSupport.toStr(row.get("truckNo")),
                McpToolSupport.toStr(row.get("invoiceType")),
                McpGatewayPayloadSupport.convertList(
                        objectMapper,
                        row.get("items"),
                        new TypeReference<List<PurchaseAndStockTool.PurchaseLineItem>>() {}),
                McpToolSupport.toBigDecimal(row.get("declaredTotal")),
                McpGatewayPayloadSupport.toStringList(row.get("listImagePaths")),
                McpToolSupport.toStr(row.get("remark")),
                idempotencyKey,
                compactReceipt);
    }

    @Override
    public String actualResource(String resource) {
        return "PURCHASE_ORDER";
    }

}
