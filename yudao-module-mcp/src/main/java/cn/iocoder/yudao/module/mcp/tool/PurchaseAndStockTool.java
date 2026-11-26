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
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Group D：采购下单、两阶段确认入库与库存查询 MCP 工具（目标 3）
 */
@Component
@RequiredArgsConstructor
public class PurchaseAndStockTool {

    private static final String ACTION_PURCHASE_IN_COMMIT = "PURCHASE_IN_COMMIT";
    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    private final ErpPurchaseOrderService purchaseOrderService;
    private final ErpPurchaseInService purchaseInService;
    private final ErpPurchaseInMapper purchaseInMapper;
    private final ErpPurchaseCatalogService purchaseCatalogService;
    private final ErpStockLedgerService stockLedgerService;
    private final ErpProjectWarehouseMapper projectWarehouseMapper;
    private final ErpFinAttachmentMapper finAttachmentMapper;
    private final McpMediaIngestService mediaIngestService;
    private final McpConfirmTokenService confirmTokenService;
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

    @Tool(name = "erp_prepare_purchase_and_in",
            description = "准备采购订单与待入库单（第一阶段）：服务端 BigDecimal 逐行核算并比对宣称总额 declaredTotal（偏差超 0.01 元拒绝建单）；核算通过后自动建订单（审批 20）、生成待入库单（status=10）并挂载送货单原图，返回逐行核对清单与 confirmToken。")
    @McpAudit(toolName = "erp_prepare_purchase_and_in", module = "PURCHASE", actionType = "WRITE", bizType = "PURCHASE_IN")
    @PreAuthorize("@ss.hasPermission('erp:purchase-order:create') and @ss.hasPermission('erp:purchase-order:update-status') and @ss.hasPermission('erp:purchase-in:create')")
    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpPreparePurchaseAndIn(
            @ToolParam(description = "项目编号") Long projectId,
            @ToolParam(description = "供应商编号") Long supplierId,
            @ToolParam(required = false, description = "现场仓编号（留空自动取项目默认现场仓）") Long warehouseId,
            @ToolParam(required = false, description = "采购时间（yyyy-MM-ddTHH:mm:ss 或 yyyy-MM-dd），留空默认当前时间") String orderTime,
            @ToolParam(description = "采购明细行列表") List<PurchaseLineItem> items,
            @ToolParam(required = false, description = "采购清单宣称总额（元），服务端按 BigDecimal 核算后比对，偏差超过 0.01 元直接拒绝") BigDecimal declaredTotal,
            @ToolParam(required = false, description = "送货单/采购清单本地图片路径列表") List<String> listImagePaths,
            @ToolParam(required = false, description = "备注") String remark,
            @ToolParam(required = false, description = "可选幂等键") String idempotencyKey) {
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

        // 3. 创建采购订单 -> 审批订单(20) -> 确保存在待入库单(10)
        ErpPurchaseOrderSaveReqVO orderReq = new ErpPurchaseOrderSaveReqVO();
        orderReq.setProjectId(projectId);
        orderReq.setContractId(0L);
        orderReq.setWarehouseId(resolvedWarehouseId);
        orderReq.setSupplierId(supplierId);
        orderReq.setOrderTime(parsedOrderTime);
        orderReq.setDiscountPercent(BigDecimal.ZERO);
        orderReq.setInvoiceType(hasTax ? ErpInvoiceTypeEnum.NORMAL.getType() : ErpInvoiceTypeEnum.NONE.getType());
        orderReq.setDefaultTaxPercent(BigDecimal.ZERO);
        orderReq.setFileUrl(mainFileUrl);
        orderReq.setRemark(StrUtil.trimToNull(remark));
        orderReq.setItems(orderReqItems);

        Long orderId = purchaseOrderService.createPurchaseOrder(orderReq);
        purchaseOrderService.updatePurchaseOrderStatus(orderId, ErpAuditStatus.APPROVE.getStatus());

        // 兼容真实服务（approve 自动生成 1:1 草稿）与 Mock 测试（手动调 createPurchaseIn）
        Long purchaseInId = ensureDraftPurchaseIn(orderId, projectId, resolvedWarehouseId,
                parsedOrderTime, mainFileUrl, remark, orderReq.getInvoiceType());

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

        // 5. 读取实时入库单与明细计算防篡改 SHA-256 指纹并签发 confirmToken
        ErpPurchaseInDO purchaseIn = purchaseInService.getPurchaseIn(purchaseInId);
        List<ErpPurchaseInItemDO> inItems = purchaseInService.getPurchaseInItemListByInId(purchaseInId);
        BigDecimal liveTotal = purchaseIn != null && purchaseIn.getTotalPrice() != null
                ? purchaseIn.getTotalPrice() : computedTotal;
        String purchaseInNo = purchaseIn != null ? StrUtil.nullToEmpty(purchaseIn.getNo()) : "";

        String fingerprint = computePurchaseInFingerprint(purchaseInId, liveTotal, inItems);
        Map<String, Object> tokenData = new LinkedHashMap<>();
        tokenData.put("purchaseInId", purchaseInId);
        tokenData.put("purchaseInNo", purchaseInNo);
        tokenData.put("orderId", orderId);
        tokenData.put("projectId", projectId);
        tokenData.put("totalPrice", liveTotal);
        String confirmToken = confirmTokenService.issue(ACTION_PURCHASE_IN_COMMIT, fingerprint, tokenData);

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

        McpToolResult result = McpToolResult.needConfirm(
                String.format("已生成采购订单及待入库单 %s（共 %d 行，服务端核算合计 %s 元），请核对明细并回复确认后调用 erp_commit_purchase_in 入库",
                        StrUtil.blankToDefault(purchaseInNo, "#" + purchaseInId),
                        verificationLines.size(),
                        liveTotal.toPlainString()),
                bizRef,
                data,
                confirmToken,
                Collections.emptyList());
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_prepare_purchase_and_in", idempotencyKey, result);
    }

    @Tool(name = "erp_commit_purchase_in",
            description = "两阶段确认提交采购入库（status=20）：先校验 confirmToken 有效性与实时单据 SHA-256 指纹未发生篡改，再完成审核入库（写 B 料批次库存与 MATERIAL 成本）。")
    @McpAudit(toolName = "erp_commit_purchase_in", module = "PURCHASE", actionType = "WRITE", bizType = "PURCHASE_IN")
    @PreAuthorize("@ss.hasPermission('erp:purchase-in:update-status')")
    @Transactional(rollbackFor = Exception.class)
    public McpToolResult erpCommitPurchaseIn(
            @ToolParam(description = "erp_prepare_purchase_and_in 返回的确认令牌 confirmToken") String confirmToken,
            @ToolParam(required = false, description = "可选幂等键") String idempotencyKey) {
        Optional<McpToolResult> cached = McpToolSupport.getCached(idempotencyService, "erp_commit_purchase_in", idempotencyKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (StrUtil.isBlank(confirmToken)) {
            return McpToolResult.validationError("确认令牌 confirmToken 不能为空");
        }

        // 1. 先 peek 取 purchaseInId，重算实时指纹并比对（防期间价格/数量被人工修改）
        McpConfirmTokenService.ConfirmPayload payload;
        try {
            payload = confirmTokenService.peek(confirmToken);
        } catch (RuntimeException ex) {
            return McpToolResult.validationError("确认令牌无效或已过期：" + ex.getMessage());
        }
        if (payload == null || !ACTION_PURCHASE_IN_COMMIT.equals(payload.getAction())) {
            return McpToolResult.validationError("确认令牌动作类型不匹配");
        }
        Long purchaseInId = payload.getData() != null
                ? McpToolSupport.toLong(payload.getData().get("purchaseInId")) : null;
        if (purchaseInId == null) {
            return McpToolResult.validationError("确认令牌缺少采购入库单编号");
        }

        ErpPurchaseInDO liveIn = purchaseInService.getPurchaseIn(purchaseInId);
        if (liveIn == null) {
            return McpToolResult.validationError("采购入库单(" + purchaseInId + ")不存在");
        }
        if (liveIn.getProjectId() != null) {
            McpAuditContext.setProjectId(liveIn.getProjectId());
        }
        String purchaseInNo = StrUtil.nullToEmpty(liveIn.getNo());
        McpAuditContext.setBizRef(DocumentBizTypeConstants.PURCHASE_IN, purchaseInId, purchaseInNo);

        List<ErpPurchaseInItemDO> liveItems = purchaseInService.getPurchaseInItemListByInId(purchaseInId);
        String currentFingerprint = computePurchaseInFingerprint(purchaseInId, liveIn.getTotalPrice(), liveItems);
        if (!Objects.equals(currentFingerprint, payload.getFingerprint())) {
            return McpToolResult.validationError(
                    "待入库单 " + StrUtil.blankToDefault(purchaseInNo, "#" + purchaseInId)
                            + " 的金额或明细在确认前已被修改（指纹校验不一致），已拒绝入库，请重新核对生成确认单");
        }

        // 2. 指纹一致后原子消费令牌并完成审核入库（20）
        confirmTokenService.verifyAndConsume(confirmToken, ACTION_PURCHASE_IN_COMMIT, currentFingerprint);
        purchaseInService.updatePurchaseInStatus(purchaseInId, ErpAuditStatus.APPROVE.getStatus());

        McpToolResult.BizRef bizRef = new McpToolResult.BizRef(DocumentBizTypeConstants.PURCHASE_IN, purchaseInId, purchaseInNo);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("purchaseInId", purchaseInId);
        data.put("purchaseInNo", purchaseInNo);
        data.put("status", ErpAuditStatus.APPROVE.getStatus());
        data.put("totalPrice", liveIn.getTotalPrice());

        McpToolResult result = McpToolResult.ok(
                String.format("采购入库单 %s 已审核入库（金额 %s 元，已写入 B 料批次库存与材料成本；后续付款需由财务人员操作）",
                        StrUtil.blankToDefault(purchaseInNo, "#" + purchaseInId),
                        liveIn.getTotalPrice() != null ? liveIn.getTotalPrice().toPlainString() : "0"),
                bizRef,
                data);
        return McpToolSupport.cacheAndReturn(idempotencyService, "erp_commit_purchase_in", idempotencyKey, result);
    }

    @Tool(name = "erp_query_stock_and_purchases",
            description = "只读查询项目现场仓库存余量汇总、采购入库单或采购订单状态。")
    @McpAudit(toolName = "erp_query_stock_and_purchases", module = "STOCK", actionType = "READ", bizType = "STOCK")
    @PreAuthorize("@ss.hasAnyPermissions('erp:stock:query', 'erp:purchase-in:query', 'erp:purchase-order:query')")
    public McpToolResult erpQueryStockAndPurchases(
            @ToolParam(required = false, description = "项目编号") Long projectId,
            @ToolParam(required = false, description = "搜索关键字（材料名/单号）") String keyword,
            @ToolParam(required = false, description = "查询类型：STOCK（默认）/ PURCHASE_IN / PURCHASE_ORDER / ALL") String queryType,
            @ToolParam(required = false, description = "页码，默认 1") Integer pageNo,
            @ToolParam(required = false, description = "每页条数，默认 20") Integer pageSize) {
        if (projectId != null) {
            McpAuditContext.setProjectId(projectId);
        }
        String type = StrUtil.isBlank(queryType) ? "STOCK" : queryType.trim().toUpperCase(Locale.ROOT);
        int page = pageNo != null && pageNo > 0 ? pageNo : 1;
        int size = pageSize != null && pageSize > 0 ? Math.min(pageSize, 100) : 20;
        String kw = StrUtil.trimToNull(keyword);

        Map<String, Object> data = new LinkedHashMap<>();
        switch (type) {
            case "STOCK" -> {
                McpToolSupport.requirePermission(securityFrameworkService, "erp:stock:query");
                fillStockData(data, projectId, kw, page, size);
                return McpToolResult.ok("已查询项目库存与结存汇总", data);
            }
            case "PURCHASE_IN" -> {
                McpToolSupport.requirePermission(securityFrameworkService, "erp:purchase-in:query");
                fillPurchaseInData(data, projectId, kw, page, size);
                return McpToolResult.ok("已查询采购入库单列表", data);
            }
            case "PURCHASE_ORDER" -> {
                McpToolSupport.requirePermission(securityFrameworkService, "erp:purchase-order:query");
                ErpPurchaseOrderPageReqVO req = new ErpPurchaseOrderPageReqVO();
                req.setProjectId(projectId);
                req.setNo(kw);
                req.setPageNo(page);
                req.setPageSize(size);
                PageResult<ErpPurchaseOrderDO> orderPage = purchaseOrderService.getPurchaseOrderPage(req);
                data.put("purchaseOrders", orderPage);
                return McpToolResult.ok("已查询采购订单列表", data);
            }
            case "ALL" -> {
                McpToolSupport.requirePermission(securityFrameworkService, "erp:stock:query");
                McpToolSupport.requirePermission(securityFrameworkService, "erp:purchase-in:query");
                fillStockData(data, projectId, kw, page, size);
                fillPurchaseInData(data, projectId, kw, page, size);
                return McpToolResult.ok("已查询项目库存与近期采购入库单", data);
            }
            default -> {
                return McpToolResult.validationError("不支持的查询类型 queryType：" + queryType);
            }
        }
    }

    private void fillStockData(Map<String, Object> data, Long projectId, String kw, int page, int size) {
        ErpProjectStockPageReqVO req = new ErpProjectStockPageReqVO();
        req.setProjectId(projectId);
        req.setKeyword(kw);
        req.setOnlyPositive(true);
        req.setPageNo(page);
        req.setPageSize(size);
        PageResult<ErpStockDO> stockPage = stockLedgerService.getProjectStockPage(req);
        ErpStockSummaryRespVO summary = stockLedgerService.getStockSummary(req);
        data.put("stockSummary", summary);
        data.put("stockPage", stockPage);
    }

    private void fillPurchaseInData(Map<String, Object> data, Long projectId, String kw, int page, int size) {
        ErpPurchaseInPageReqVO req = new ErpPurchaseInPageReqVO();
        req.setProjectId(projectId);
        req.setNo(kw);
        req.setPageNo(page);
        req.setPageSize(size);
        PageResult<ErpPurchaseInDO> inPage = purchaseInService.getPurchaseInPage(req);
        data.put("purchaseIns", inPage);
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
                                       LocalDateTime inTime, String mainFileUrl,
                                       String remark, String invoiceType) {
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

    String computePurchaseInFingerprint(Long purchaseInId, BigDecimal totalPrice, List<ErpPurchaseInItemDO> items) {
        List<ErpPurchaseInItemDO> safeItems = items != null ? new ArrayList<>(items) : new ArrayList<>();
        safeItems.sort(Comparator
                .comparing((ErpPurchaseInItemDO it) -> it.getCatalogId() != null ? it.getCatalogId() : 0L)
                .thenComparing(it -> StrUtil.nullToEmpty(it.getItemName()))
                .thenComparing(it -> it.getOrderItemId() != null ? it.getOrderItemId() : 0L)
                .thenComparing(it -> it.getId() != null ? it.getId() : 0L));

        List<Map<String, Object>> canonicalItems = new ArrayList<>(safeItems.size());
        for (ErpPurchaseInItemDO item : safeItems) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("catalogId", item.getCatalogId());
            row.put("itemName", StrUtil.nullToEmpty(item.getItemName()));
            row.put("count", normalizeScale(item.getCount()));
            BigDecimal price = item.getPurchasePrice() != null ? item.getPurchasePrice() : item.getProductPrice();
            row.put("price", normalizeScale(price));
            row.put("totalPrice", normalizeScale(item.getTotalPrice()));
            row.put("taxPrice", normalizeScale(item.getTaxPrice()));
            canonicalItems.add(row);
        }

        Map<String, Object> canonical = new LinkedHashMap<>();
        canonical.put("purchaseInId", purchaseInId);
        canonical.put("totalPrice", normalizeScale(totalPrice));
        canonical.put("itemCount", canonicalItems.size());
        canonical.put("items", canonicalItems);
        return confirmTokenService.sha256Hex(canonical);
    }

    private String normalizeScale(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(6, RoundingMode.HALF_UP).toPlainString();
    }

}
