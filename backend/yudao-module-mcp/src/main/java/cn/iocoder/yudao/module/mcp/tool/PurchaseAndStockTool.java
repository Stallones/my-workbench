package cn.iocoder.yudao.module.mcp.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.MoneyUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAttachmentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpProjectStockPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.ledger.ErpStockSummaryRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.mcp.framework.support.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Group D：采购下单、待审核入库与库存查询内部执行器
 */
@Component
@RequiredArgsConstructor
public class PurchaseAndStockTool {

    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    private final ErpPurchaseOrderService purchaseOrderService;
    private final ErpPurchaseInService purchaseInService;
    private final ErpPurchaseInMapper purchaseInMapper;
    private final ErpPurchaseCatalogService purchaseCatalogService;
    private final ErpStockLedgerService stockLedgerService;
    private final ErpProjectWarehouseMapper projectWarehouseMapper;
    private final ErpFinAttachmentMapper finAttachmentMapper;
    private final McpMediaIngestService mediaIngestService;
    private final McpIdempotencyService idempotencyService;
    private final SecurityFrameworkService securityFrameworkService;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PurchaseLineItem {
        private Long catalogId;
        private String category;
        private String itemName;
        private String spec;
        private String unit;
        private BigDecimal count;
        private BigDecimal purchasePrice;
        private BigDecimal productPrice;
        private BigDecimal taxPercent;
        private BigDecimal declaredLineTotal;
        private String remark;
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpPreparePurchaseAndIn(
            Long projectId,
            Long supplierId,
            Long warehouseId,
            String orderTime,
            List<PurchaseLineItem> items,
            BigDecimal declaredTotal,
            List<String> listImagePaths,
            String remark,
            String idempotencyKey) {
        return erpPreparePurchaseAndIn(projectId, supplierId, warehouseId, orderTime, null, null, null,
                items, declaredTotal, listImagePaths, remark, idempotencyKey);
    }

    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpPreparePurchaseAndIn(
            Long projectId,
            Long supplierId,
            Long warehouseId,
            String orderTime,
            String arrivalDate,
            String truckNo,
            String invoiceType,
            List<PurchaseLineItem> items,
            BigDecimal declaredTotal,
            List<String> listImagePaths,
            String remark,
            String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(idempotencyService, "erp_prepare_purchase_and_in", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (projectId == null) {
            return McpToolResult.validationError("项目编号 projectId 不能为空");
        }
        if (supplierId == null) {
            return McpToolResult.validationError("供应商编号 supplierId 不能为空");
        }
        if (CollUtil.isEmpty(items)) {
            return McpToolResult.validationError("采购明细 items 不能为空");
        }
        McpAuditContext.setProjectId(projectId);

        Long resolvedWarehouseId = resolveWarehouseId(projectId, warehouseId);
        if (resolvedWarehouseId == null) {
            return McpToolResult.validationError("未指定现场仓编号 warehouseId 且项目下无默认现场仓");
        }
        LocalDateTime parsedOrderTime = McpToolSupport.parseDateTime(orderTime, LocalDateTime.now());
        java.time.LocalDate parsedArrivalDate = McpToolSupport.parseDate(arrivalDate, null);
        String normalizedTruckNo = StrUtil.trimToNull(truckNo);
        String normalizedInvoiceType = null;
        if (StrUtil.isNotBlank(invoiceType)) {
            normalizedInvoiceType = invoiceType.trim().toUpperCase(Locale.ROOT);
            if (!ErpInvoiceTypeEnum.isValid(normalizedInvoiceType)) {
                return McpToolResult.validationError("不支持的发票类型：" + invoiceType + "（支持：NONE / NORMAL / SPECIAL）");
            }
        }

        // 1. 服务端 BigDecimal 强制逐行核算，与 ErpPurchaseOrderServiceImpl 口径完全一致
        BigDecimal totalProductPrice = BigDecimal.ZERO;
        BigDecimal totalTaxPrice = BigDecimal.ZERO;
        BigDecimal totalCount = BigDecimal.ZERO;
        boolean hasTax = false;

        List<ErpPurchaseOrderSaveReqVO.Item> orderReqItems = new ArrayList<>(items.size());
        List<Map<String, Object>> verificationLines = new ArrayList<>(items.size());

        for (int i = 0; i < items.size(); i++) {
            PurchaseLineItem line = items.get(i);
            int lineNo = i + 1;
            if (line == null || line.getCount() == null || line.getCount().signum() <= 0) {
                return McpToolResult.validationError("第 " + lineNo + " 行采购数量必须大于 0");
            }
            ErpPurchaseCatalogDO catalog = line.getCatalogId() != null
                    ? purchaseCatalogService.getPurchaseCatalog(line.getCatalogId()) : null;
            if (line.getCatalogId() == null) {
                if (StrUtil.isBlank(line.getItemName())) {
                    return McpToolResult.validationError("第 " + lineNo + " 行未传 catalogId 时，材料名称 itemName 不能为空");
                }
                if (StrUtil.isBlank(line.getUnit())) {
                    return McpToolResult.validationError("第 " + lineNo + " 行未传 catalogId 时，单位 unit 不能为空");
                }
            }
            BigDecimal price = line.getPurchasePrice() != null ? line.getPurchasePrice() : line.getProductPrice();
            if (price == null && catalog != null) {
                price = catalog.getRefUnitPrice();
            }
            if (price == null || price.signum() < 0) {
                return McpToolResult.validationError("第 " + lineNo + " 行采购单价不合法：" + price);
            }
            BigDecimal taxPercent = line.getTaxPercent() != null ? line.getTaxPercent()
                    : (catalog != null && catalog.getDefaultTaxPercent() != null
                    ? catalog.getDefaultTaxPercent() : BigDecimal.ZERO);
            if (taxPercent.signum() < 0 || taxPercent.compareTo(BigDecimal.valueOf(100)) > 0) {
                return McpToolResult.validationError("第 " + lineNo + " 行税率不合法：" + taxPercent);
            }
            if (taxPercent.signum() > 0) {
                hasTax = true;
            }

            BigDecimal lineSubtotal = MoneyUtils.priceMultiply(price, line.getCount());
            BigDecimal lineTax = MoneyUtils.priceMultiplyPercent(lineSubtotal, taxPercent);
            BigDecimal lineGross = lineSubtotal.add(lineTax);

            if (line.getDeclaredLineTotal() != null
                    && lineGross.subtract(line.getDeclaredLineTotal()).abs().compareTo(TOLERANCE) > 0) {
                return McpToolResult.validationError(String.format(
                        "第 %d 行（%s）算术校验不通过：数量(%s) × 单价(%s) + 税(%s) = %s 元，与宣称行小计 %s 元偏差超过 0.01 元，已拒绝建单",
                        lineNo,
                        StrUtil.blankToDefault(line.getItemName(), catalog != null ? catalog.getName() : "#" + line.getCatalogId()),
                        line.getCount().toPlainString(),
                        price.toPlainString(),
                        lineTax.toPlainString(),
                        lineGross.toPlainString(),
                        line.getDeclaredLineTotal().toPlainString()));
            }

            totalCount = totalCount.add(line.getCount());
            totalProductPrice = totalProductPrice.add(lineSubtotal);
            totalTaxPrice = totalTaxPrice.add(lineTax);

            ErpPurchaseOrderSaveReqVO.Item orderItem = new ErpPurchaseOrderSaveReqVO.Item();
            orderItem.setCatalogId(line.getCatalogId());
            orderItem.setCategory(line.getCategory());
            orderItem.setItemName(StrUtil.blankToDefault(line.getItemName(), catalog != null ? catalog.getName() : null));
            orderItem.setSpec(StrUtil.blankToDefault(line.getSpec(), catalog != null ? catalog.getSpec() : null));
            orderItem.setUnit(StrUtil.blankToDefault(line.getUnit(), catalog != null ? catalog.getUnit() : null));
            orderItem.setCount(line.getCount());
            orderItem.setPurchasePrice(price);
            orderItem.setProductPrice(price);
            orderItem.setTaxPercent(taxPercent);
            orderItem.setRemark(line.getRemark());
            orderReqItems.add(orderItem);

            Map<String, Object> vLine = new LinkedHashMap<>();
            vLine.put("lineNo", lineNo);
            vLine.put("itemName", orderItem.getItemName());
            vLine.put("spec", StrUtil.nullToEmpty(orderItem.getSpec()));
            vLine.put("unit", StrUtil.nullToEmpty(orderItem.getUnit()));
            vLine.put("count", line.getCount());
            vLine.put("purchasePrice", price);
            vLine.put("taxPercent", taxPercent);
            vLine.put("lineSubtotal", lineSubtotal);
            vLine.put("lineTax", lineTax);
            vLine.put("lineTotal", lineGross);
            verificationLines.add(vLine);
        }

        BigDecimal computedTotal = totalProductPrice.add(totalTaxPrice);
        if (declaredTotal != null
                && computedTotal.subtract(declaredTotal).abs().compareTo(TOLERANCE) > 0) {
            return McpToolResult.validationError(String.format(
                    "服务端 BigDecimal 核算总金额（%s 元）与清单宣称总额（%s 元）偏差超过 0.01 元，已拒绝建单",
                    computedTotal.toPlainString(), declaredTotal.toPlainString()));
        }

        // 2. 核算通过后再入库送货单原图，避免校验拦截产生孤儿文件
        List<McpMediaIngestService.IngestedMedia> ingestedImages = mediaIngestService.ingestBatch(
                listImagePaths, DocumentBizTypeConstants.PURCHASE_IN);
        String mainFileUrl = CollUtil.isNotEmpty(ingestedImages) ? ingestedImages.get(0).getFileUrl() : null;

        String resolvedInvoiceType = normalizedInvoiceType != null
                ? normalizedInvoiceType
                : (hasTax ? ErpInvoiceTypeEnum.NORMAL.getType() : ErpInvoiceTypeEnum.NONE.getType());

        // 3. 创建采购订单 -> 审批订单(20) -> 确保存在待入库单(10)
        ErpPurchaseOrderSaveReqVO orderReq = new ErpPurchaseOrderSaveReqVO();
        orderReq.setProjectId(projectId);
        orderReq.setContractId(0L);
        orderReq.setWarehouseId(resolvedWarehouseId);
        orderReq.setSupplierId(supplierId);
        orderReq.setOrderTime(parsedOrderTime);
        orderReq.setArrivalDate(parsedArrivalDate);
        orderReq.setTruckNo(normalizedTruckNo);
        orderReq.setDiscountPercent(BigDecimal.ZERO);
        orderReq.setInvoiceType(resolvedInvoiceType);
        orderReq.setDefaultTaxPercent(BigDecimal.ZERO);
        orderReq.setFileUrl(mainFileUrl);
        orderReq.setRemark(StrUtil.trimToNull(remark));
        orderReq.setItems(orderReqItems);

        Long orderId = purchaseOrderService.createPurchaseOrder(orderReq);
        purchaseOrderService.updatePurchaseOrderStatus(orderId, ErpAuditStatus.APPROVE.getStatus());

        // 兼容真实服务（approve 自动生成 1:1 草稿）与 Mock 测试（手动调 createPurchaseIn）
        Long purchaseInId = ensureDraftPurchaseIn(orderId, projectId, resolvedWarehouseId,
                parsedOrderTime, parsedArrivalDate, normalizedTruckNo, mainFileUrl, remark, resolvedInvoiceType);

        // 4. 全图同步写入 erp_fin_attachment(bizType="PURCHASE_IN")
        if (CollUtil.isNotEmpty(ingestedImages) && finAttachmentMapper != null) {
            for (McpMediaIngestService.IngestedMedia media : ingestedImages) {
                ErpFinAttachmentDO att = ErpFinAttachmentDO.builder()
                        .bizType(DocumentBizTypeConstants.PURCHASE_IN)
                        .bizId(purchaseInId)
                        .fileId(media.getFileId())
                        .fileUrl(media.getFileUrl())
                        .fileName(media.getFileName())
                        .fileSize(media.getFileSize())
                        .build();
                finAttachmentMapper.insert(att);
            }
        }

        // 5. 读取实时入库单并直接返回待审核入库单（status=10），由人工在采购入库页面二次确认审核
        ErpPurchaseInDO purchaseIn = purchaseInService.getPurchaseIn(purchaseInId);
        BigDecimal liveTotal = purchaseIn != null && purchaseIn.getTotalPrice() != null
                ? purchaseIn.getTotalPrice() : computedTotal;
        String purchaseInNo = purchaseIn != null ? StrUtil.nullToEmpty(purchaseIn.getNo()) : "";

        McpAuditContext.setBizRef(DocumentBizTypeConstants.PURCHASE_IN, purchaseInId, purchaseInNo);
        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(DocumentBizTypeConstants.PURCHASE_IN, purchaseInId, purchaseInNo);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", orderId);
        data.put("purchaseInId", purchaseInId);
        data.put("purchaseInNo", purchaseInNo);
        data.put("status", purchaseIn != null ? purchaseIn.getStatus() : ErpAuditStatus.PROCESS.getStatus());
        data.put("totalCount", totalCount);
        data.put("totalProductPrice", totalProductPrice);
        data.put("totalTaxPrice", totalTaxPrice);
        data.put("totalPrice", liveTotal);
        data.put("items", verificationLines);
        data.put("fileUrl", mainFileUrl);
        data.put("mediaUrls", ingestedImages.stream().map(McpMediaIngestService.IngestedMedia::getFileUrl).toList());

        McpToolResult result = McpToolResult.ok(
                String.format("已生成采购订单及待入库单 %s（共 %d 行，服务端核算合计 %s 元，当前为待审核入库状态 status=10，请前往采购入库页面审核入库）",
                        StrUtil.blankToDefault(purchaseInNo, "#" + purchaseInId),
                        verificationLines.size(),
                        liveTotal.toPlainString()),
                bizRef,
                data);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_prepare_purchase_and_in", idempotencyKey, result);
    }

    public McpToolResult erpQueryStockAndPurchases(
            Long projectId,
            String keyword,
            String queryType,
            Integer pageNo,
            Integer pageSize) {
        Map<String, Object> filters = keyword != null ? Map.of("keyword", keyword) : Collections.emptyMap();
        return erpQueryStockAndPurchases(projectId, filters, queryType, pageNo, pageSize);
    }

    public McpToolResult erpQueryStockAndPurchases(
            Long projectId,
            Map<String, Object> filters,
            String queryType,
            Integer pageNo,
            Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        Map<String, Object> f = filters != null ? filters : Collections.emptyMap();
        String type = StrUtil.isBlank(queryType) ? "STOCK" : queryType.trim().toUpperCase(Locale.ROOT);
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;
        String kw = StrUtil.trimToNull(McpToolSupport.toStr(f.get("keyword")));
        Integer status = McpToolSupport.toInteger(f.get("status"));
        Long supplierId = McpToolSupport.toLong(f.get("supplierId"));
        Integer inStatus = McpToolSupport.toInteger(f.get("inStatus"));
        Integer paymentStatus = McpToolSupport.toInteger(f.get("paymentStatus"));
        Long warehouseId = McpToolSupport.toLong(f.get("warehouseId"));
        String ownerType = StrUtil.trimToNull(McpToolSupport.toStr(f.get("ownerType")));
        Boolean onlyPositive = McpToolSupport.toBoolean(f.get("onlyPositive"));
        LocalDateTime[] timeRange = parseDateTimeRange(
                McpToolSupport.toStr(f.get("startDate")),
                McpToolSupport.toStr(f.get("endDate")));

        Map<String, Object> data = new LinkedHashMap<>();
        switch (type) {
            case "STOCK" -> {
                McpToolSupport.requirePermission(securityFrameworkService, "erp:stock:query");
                fillStockData(data, projectId, kw, warehouseId, ownerType, onlyPositive, page, size, true);
                return McpToolResult.ok("已查询项目库存与结存汇总", data);
            }
            case "PURCHASE_IN" -> {
                McpToolSupport.requirePermission(securityFrameworkService, "erp:purchase-in:query");
                fillPurchaseInData(data, projectId, kw, status, supplierId, warehouseId, paymentStatus, timeRange, page, size, true);
                return McpToolResult.ok("已查询采购入库单列表", data);
            }
            case "PURCHASE_ORDER" -> {
                McpToolSupport.requirePermission(securityFrameworkService, "erp:purchase-order:query");
                ErpPurchaseOrderPageReqVO req = new ErpPurchaseOrderPageReqVO();
                req.setProjectId(projectId);
                req.setNo(kw);
                req.setStatus(status);
                req.setSupplierId(supplierId);
                req.setWarehouseId(warehouseId);
                req.setInStatus(inStatus);
                req.setOrderTime(timeRange);
                req.setPageNo(page);
                req.setPageSize(size);
                PageResult<ErpPurchaseOrderDO> orderPage = purchaseOrderService.getPurchaseOrderPage(req);
                List<ErpPurchaseOrderDO> items = orderPage != null && orderPage.getList() != null
                        ? orderPage.getList() : Collections.emptyList();
                long total = orderPage != null && orderPage.getTotal() != null ? orderPage.getTotal() : 0L;
                data.put("items", items);
                data.put("total", total);
                data.put("pageNo", page);
                data.put("pageSize", size);
                return McpToolResult.ok("已查询采购订单列表（共 " + total + " 条，本页返回 " + items.size() + " 条）", data);
            }
            case "ALL" -> {
                McpToolSupport.requirePermission(securityFrameworkService, "erp:stock:query");
                McpToolSupport.requirePermission(securityFrameworkService, "erp:purchase-in:query");
                fillStockData(data, projectId, kw, warehouseId, ownerType, onlyPositive, page, size, true);
                fillPurchaseInData(data, projectId, kw, status, supplierId, warehouseId, paymentStatus, timeRange, page, size, false);
                return McpToolResult.ok("已查询项目库存与近期采购入库单", data);
            }
            default -> {
                return McpToolResult.validationError("不支持的查询类型 queryType：" + queryType);
            }
        }
    }

    private LocalDateTime[] parseDateTimeRange(String startDate, String endDate) {
        java.time.LocalDate start = McpToolSupport.parseDate(startDate, null);
        java.time.LocalDate end = McpToolSupport.parseDate(endDate, null);
        if (start == null && end == null) {
            return null;
        }
        LocalDateTime startDt = (start != null ? start : java.time.LocalDate.of(2000, 1, 1)).atStartOfDay();
        LocalDateTime endDt = (end != null ? end : java.time.LocalDate.of(2099, 12, 31)).atTime(23, 59, 59);
        return new LocalDateTime[]{startDt, endDt};
    }

    private void fillStockData(Map<String, Object> data, Long projectId, String kw,
                               Long warehouseId, String ownerType, Boolean onlyPositive,
                               int page, int size, boolean primaryEnvelope) {
        ErpProjectStockPageReqVO req = new ErpProjectStockPageReqVO();
        req.setProjectId(projectId);
        req.setKeyword(kw);
        req.setWarehouseId(warehouseId);
        req.setOwnerType(ownerType);
        req.setOnlyPositive(onlyPositive != null ? onlyPositive : Boolean.TRUE);
        req.setPageNo(page);
        req.setPageSize(size);
        PageResult<ErpStockDO> stockPage = stockLedgerService.getProjectStockPage(req);
        ErpStockSummaryRespVO summary = stockLedgerService.getStockSummary(req);
        List<ErpStockDO> items = stockPage != null && stockPage.getList() != null
                ? stockPage.getList() : Collections.emptyList();
        long total = stockPage != null && stockPage.getTotal() != null ? stockPage.getTotal() : 0L;

        Map<String, Object> summaryMap = new LinkedHashMap<>();
        summaryMap.put("aMaterialCount", summary != null && summary.getAMaterialCount() != null ? summary.getAMaterialCount() : 0L);
        summaryMap.put("bMaterialCount", summary != null && summary.getBMaterialCount() != null ? summary.getBMaterialCount() : 0L);
        summaryMap.put("bValuationAmount", summary != null && summary.getBValuationAmount() != null ? summary.getBValuationAmount() : BigDecimal.ZERO);
        boolean filtered = StrUtil.isNotBlank(kw) || warehouseId != null
                || StrUtil.isNotBlank(ownerType) || Boolean.FALSE.equals(onlyPositive);
        summaryMap.put("summaryScope", filtered ? "filtered" : (projectId != null ? "project" : "all"));
        if (filtered) {
            Map<String, Object> appliedFilters = new LinkedHashMap<>();
            if (StrUtil.isNotBlank(kw)) {
                appliedFilters.put("keyword", kw);
            }
            if (warehouseId != null) {
                appliedFilters.put("warehouseId", warehouseId);
            }
            if (StrUtil.isNotBlank(ownerType)) {
                appliedFilters.put("ownerType", ownerType);
            }
            if (Boolean.FALSE.equals(onlyPositive)) {
                appliedFilters.put("onlyPositive", false);
            }
            summaryMap.put("appliedFilters", appliedFilters);
        }

        data.put("stockSummary", summaryMap);
        if (primaryEnvelope) {
            data.put("items", items);
            data.put("total", total);
            data.put("pageNo", page);
            data.put("pageSize", size);
        } else {
            data.put("stockItems", items);
            data.put("stockTotal", total);
        }
    }

    private void fillPurchaseInData(Map<String, Object> data, Long projectId, String kw,
                                    Integer status, Long supplierId, Long warehouseId,
                                    Integer paymentStatus, LocalDateTime[] inTimeRange,
                                    int page, int size, boolean primaryEnvelope) {
        ErpPurchaseInPageReqVO req = new ErpPurchaseInPageReqVO();
        req.setProjectId(projectId);
        req.setNo(kw);
        req.setStatus(status);
        req.setSupplierId(supplierId);
        req.setWarehouseId(warehouseId);
        req.setPaymentStatus(paymentStatus);
        req.setInTime(inTimeRange);
        req.setPageNo(page);
        req.setPageSize(size);
        PageResult<ErpPurchaseInDO> inPage = purchaseInService.getPurchaseInPage(req);
        List<ErpPurchaseInDO> items = inPage != null && inPage.getList() != null
                ? inPage.getList() : Collections.emptyList();
        long total = inPage != null && inPage.getTotal() != null ? inPage.getTotal() : 0L;
        if (primaryEnvelope) {
            data.put("items", items);
            data.put("total", total);
            data.put("pageNo", page);
            data.put("pageSize", size);
        } else {
            data.put("purchaseInItems", items);
            data.put("purchaseInTotal", total);
        }
    }

    private Long resolveWarehouseId(Long projectId, Long requestedWarehouseId) {
        if (requestedWarehouseId != null) {
            return requestedWarehouseId;
        }
        if (projectWarehouseMapper == null) {
            return null;
        }
        ErpProjectWarehouseDO def = projectWarehouseMapper.selectDefaultByProjectId(projectId);
        if (def != null) {
            return def.getWarehouseId();
        }
        List<ErpProjectWarehouseDO> list = projectWarehouseMapper.selectListByProjectId(projectId);
        return CollUtil.isNotEmpty(list) ? list.get(0).getWarehouseId() : null;
    }

    private Long ensureDraftPurchaseIn(Long orderId, Long projectId, Long warehouseId,
                                       LocalDateTime inTime, java.time.LocalDate arrivalDate, String truckNo,
                                       String mainFileUrl, String remark, String invoiceType) {
        if (purchaseInMapper != null) {
            List<ErpPurchaseInDO> existingIns = purchaseInMapper.selectListByOrderId(orderId);
            if (CollUtil.isNotEmpty(existingIns)) {
                ErpPurchaseInDO existing = existingIns.get(0);
                if (StrUtil.isNotBlank(mainFileUrl) && StrUtil.isBlank(existing.getFileUrl())) {
                    purchaseInMapper.updateById(new ErpPurchaseInDO().setId(existing.getId()).setFileUrl(mainFileUrl));
                }
                return existing.getId();
            }
        }
        ErpPurchaseOrderDO order = purchaseOrderService.getPurchaseOrder(orderId);
        List<ErpPurchaseOrderItemDO> orderItems = purchaseOrderService.getPurchaseOrderItemListByOrderId(orderId);

        ErpPurchaseInSaveReqVO inReq = new ErpPurchaseInSaveReqVO();
        inReq.setProjectId(order != null && order.getProjectId() != null ? order.getProjectId() : projectId);
        inReq.setContractId(order != null && order.getContractId() != null ? order.getContractId() : 0L);
        inReq.setWarehouseId(order != null && order.getWarehouseId() != null ? order.getWarehouseId() : warehouseId);
        inReq.setInTime(inTime);
        inReq.setArrivalDate(arrivalDate);
        inReq.setTruckNo(truckNo);
        inReq.setOrderId(orderId);
        inReq.setDiscountPercent(order != null && order.getDiscountPercent() != null ? order.getDiscountPercent() : BigDecimal.ZERO);
        inReq.setInvoiceType(order != null && StrUtil.isNotBlank(order.getInvoiceType()) ? order.getInvoiceType() : invoiceType);
        inReq.setFileUrl(mainFileUrl);
        inReq.setRemark(StrUtil.trimToNull(remark));

        List<ErpPurchaseInSaveReqVO.Item> inItems = new ArrayList<>();
        if (CollUtil.isNotEmpty(orderItems)) {
            for (ErpPurchaseOrderItemDO oi : orderItems) {
                ErpPurchaseInSaveReqVO.Item item = new ErpPurchaseInSaveReqVO.Item();
                item.setOrderItemId(oi.getId());
                item.setWarehouseId(inReq.getWarehouseId());
                item.setCatalogId(oi.getCatalogId());
                item.setSpec(oi.getSpec());
                item.setUnit(oi.getUnit());
                item.setPurchasePrice(oi.getPurchasePrice() != null ? oi.getPurchasePrice() : oi.getProductPrice());
                item.setProductPrice(item.getPurchasePrice());
                item.setCount(oi.getCount());
                item.setTaxPercent(oi.getTaxPercent());
                item.setRemark(oi.getRemark());
                inItems.add(item);
            }
        }
        inReq.setItems(inItems);
        return purchaseInService.createPurchaseIn(inReq);
    }

}
