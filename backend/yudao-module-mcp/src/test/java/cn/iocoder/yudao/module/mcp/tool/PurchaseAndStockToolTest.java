package cn.iocoder.yudao.module.mcp.tool;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseCatalogService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseInService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpPurchaseOrderService;
import cn.iocoder.yudao.module.erp.service.purchase.ErpSupplierService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import cn.iocoder.yudao.module.mcp.framework.support.McpAuditContext;
import cn.iocoder.yudao.module.mcp.framework.support.McpIdempotencyService;
import cn.iocoder.yudao.module.mcp.framework.support.McpIsoJsonSupport;
import cn.iocoder.yudao.module.mcp.framework.support.McpMediaIngestService;
import cn.iocoder.yudao.module.mcp.framework.support.McpToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验收测试 4：目标 3 — 采购 BigDecimal 核算阻断、待审核采购订单（status=10）生成与送货单首图挂载
 */
@ExtendWith(MockitoExtension.class)
class PurchaseAndStockToolTest {

    @TempDir
    Path tempDir;

    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpPurchaseInService purchaseInService;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private FileService fileService;
    @Mock
    private FileMapper fileMapper;
    @Mock
    private McpIdempotencyService idempotencyService;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    private PurchaseAndStockTool purchaseAndStockTool;
    private Path allowedMediaDir;

    @BeforeEach
    void setUp() throws Exception {
        allowedMediaDir = tempDir.resolve("hermes-media");
        Files.createDirectories(allowedMediaDir);

        McpServerProperties props = new McpServerProperties();
        props.setAllowedMediaDirs(List.of(allowedMediaDir.toString()));
        props.setMaxMediaBytes(10 * 1024 * 1024L);
        McpMediaIngestService mediaIngestService = new McpMediaIngestService(props, fileService, fileMapper);

        purchaseAndStockTool = new PurchaseAndStockTool(
                purchaseOrderService,
                purchaseInService,
                purchaseCatalogService,
                supplierService,
                stockLedgerService,
                projectWarehouseMapper,
                mediaIngestService,
                idempotencyService,
                securityFrameworkService);
        lenient().when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        McpAuditContext.clear();
    }

    @Test
    void preparePurchaseAndIn_declaredTotalMismatch_returnsValidationErrorWithoutCreatingDocs() {
        List<PurchaseAndStockTool.PurchaseLineItem> lines = List.of(
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("镀锌铁丝").spec("DN12").unit("捆")
                        .count(new BigDecimal("10")).purchasePrice(new BigDecimal("150.00"))
                        .build(),
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("焊条").spec("J422").unit("箱")
                        .count(new BigDecimal("2")).purchasePrice(new BigDecimal("175.00"))
                        .build()
        );
        // 真实合计 = 1500 + 350 = 1850.00，故意传入错误的 declaredTotal = 1900.00
        McpToolResult result = purchaseAndStockTool.erpPreparePurchaseAndIn(
                1024L, 15L, 200L, "2026-11-27T10:00:00",
                lines, new BigDecimal("1900.00"), null, "测试不平", null);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_VALIDATION_ERROR);
        assertThat(result.getSummary()).contains("1850.00").contains("1900.00");
        verifyNoInteractions(purchaseOrderService, purchaseInService, fileService);
    }

    @Test
    void preparePurchaseAndIn_createsPendingPurchaseOrderAndWritesFirstImageToFileUrl() throws Exception {
        Path deliveryNote = allowedMediaDir.resolve("delivery.jpg");
        byte[] bytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x22};
        Files.write(deliveryNote, bytes);
        String imgUrl = "http://127.0.0.1:48080/admin-api/infra/file/4/get/ai-mcp/PURCHASE_ORDER/delivery.jpg";
        when(fileService.createFile(eq(bytes), eq("delivery.jpg"), eq("ai-mcp/PURCHASE_ORDER"), eq("image/jpeg")))
                .thenReturn(imgUrl);
        FileDO fileDO = new FileDO();
        fileDO.setId(8801L);
        fileDO.setUrl(imgUrl);
        when(fileMapper.selectList(any())).thenReturn(List.of(fileDO));

        when(idempotencyService.getCachedResult(anyString(), any())).thenReturn(Optional.empty());
        when(purchaseOrderService.createPurchaseOrder(any(ErpPurchaseOrderSaveReqVO.class), eq(true))).thenReturn(301L);

        ErpPurchaseOrderDO orderDO = new ErpPurchaseOrderDO();
        orderDO.setId(301L);
        orderDO.setNo("CGDD20261127001");
        orderDO.setProjectId(1024L);
        orderDO.setContractId(0L);
        orderDO.setWarehouseId(200L);
        orderDO.setInvoiceType("NONE");
        orderDO.setStatus(ErpAuditStatus.PROCESS.getStatus());
        orderDO.setDiscountPercent(BigDecimal.ZERO);
        orderDO.setTotalPrice(new BigDecimal("1950.00"));
        when(purchaseOrderService.getPurchaseOrder(301L)).thenReturn(orderDO);

        List<PurchaseAndStockTool.PurchaseLineItem> lines = List.of(
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("镀锌铁丝").spec("DN12").unit("捆")
                        .count(new BigDecimal("10")).purchasePrice(new BigDecimal("150.00"))
                        .build(),
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("焊条").spec("J422").unit("箱")
                        .count(new BigDecimal("2")).purchasePrice(new BigDecimal("175.00"))
                        .build(),
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("膨胀螺栓").spec("M12").unit("盒")
                        .count(BigDecimal.ONE).purchasePrice(new BigDecimal("50.00"))
                        .build(),
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("密封垫片").spec("DN80").unit("包")
                        .count(BigDecimal.ONE).purchasePrice(new BigDecimal("40.00"))
                        .build(),
                PurchaseAndStockTool.PurchaseLineItem.builder()
                        .itemName("生料带").spec("20mm").unit("卷")
                        .count(BigDecimal.ONE).purchasePrice(new BigDecimal("10.00"))
                        .build()
        );
        McpToolResult result = purchaseAndStockTool.erpPreparePurchaseAndIn(
                1024L, 15L, 200L, "2026-11-27T10:00:00",
                lines, new BigDecimal("1950.00"), List.of(deliveryNote.toString()), "顺达五金送货", "idem-prep-1");

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        assertThat(result.getConfirmToken()).isNull();
        assertThat(result.getBizRef().getBizType()).isEqualTo("PURCHASE_ORDER");
        assertThat(result.getBizRef().getBizId()).isEqualTo(301L);
        assertThat(result.getBizRef().getBizNo()).isEqualTo("CGDD20261127001");
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertThat(data.get("orderId")).isEqualTo(301L);
        assertThat(data.get("orderNo")).isEqualTo("CGDD20261127001");
        assertThat(data.get("status")).isEqualTo(ErpAuditStatus.PROCESS.getStatus());
        assertThat(data.get("fileUrl")).isEqualTo(imgUrl);
        assertThat(data.get("actualResource")).isEqualTo("PURCHASE_ORDER");
        String fullReceiptJson = McpIsoJsonSupport.toJson(data);

        ArgumentCaptor<ErpPurchaseOrderSaveReqVO> orderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderSaveReqVO.class);
        verify(purchaseOrderService).createPurchaseOrder(orderCaptor.capture(), eq(true));
        assertThat(orderCaptor.getValue().getFileUrl()).isEqualTo(imgUrl);
        assertThat(orderCaptor.getValue().getItems()).hasSize(5);

        // 仅创建待审核采购订单，不自动审批、不自动生成入库单
        verify(purchaseOrderService, never()).updatePurchaseOrderStatus(anyLong(), anyInt());
        verifyNoInteractions(purchaseInService);

        McpToolResult compactResult = purchaseAndStockTool.erpPreparePurchaseAndIn(
                1024L, 15L, 200L, "2026-11-27T10:00:00", null, null, null,
                lines, new BigDecimal("1950.00"), List.of(deliveryNote.toString()),
                "顺达五金送货", "idem-prep-compact", true);
        assertThat(compactResult.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> compactData = (Map<String, Object>) compactResult.getData();
        assertThat(compactData).containsOnlyKeys(
                "orderId", "orderNo", "actualResource", "status", "lineCount",
                "totalCount", "totalPrice", "fileUrl", "mediaUrls");
        assertThat(compactData.get("lineCount")).isEqualTo(5);
        String compactReceiptJson = McpIsoJsonSupport.toJson(compactData);
        assertThat(compactReceiptJson.length() * 100 <= fullReceiptJson.length() * 40)
                .as("compact receipt should reduce serialized token volume by at least 60%%")
                .isTrue();
    }

    @Test
    void queryPurchaseOrders_projectsLeanFieldsAndBatchLoadsSupplierAndItems() {
        ErpPurchaseOrderDO first = fullPurchaseOrder(301L, "CGDD301");
        ErpPurchaseOrderDO second = fullPurchaseOrder(302L, "CGDD302");
        when(purchaseOrderService.getPurchaseOrderPage(any())).thenReturn(new PageResult<>(List.of(first, second), 2L));
        when(supplierService.getSupplierList(any())).thenReturn(List.of(fullSupplier(15L, "顺达五金")));
        when(purchaseOrderService.getPurchaseOrderItemListByOrderIds(List.of(301L, 302L))).thenReturn(List.of(
                orderItem(301L, "镀锌铁丝", "10", "捆"),
                orderItem(301L, "焊条", "2", "箱"),
                orderItem(302L, "膨胀螺栓", "20", "盒")));

        McpToolResult result = purchaseAndStockTool.erpQueryStockAndPurchases(
                1024L, Map.of("keyword", "No.2166545"), "PURCHASE_ORDER", 1, 20);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.getData();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertThat(items).hasSize(2);
        Map<String, Object> projected = items.get(0);
        assertThat(projected)
                .containsKeys("id", "no", "status", "supplierId", "supplierName", "warehouseId",
                        "orderTime", "arrivalDate", "truckNo", "totalCount", "totalPrice", "remark",
                        "itemCount", "itemSummary")
                .doesNotContainKeys("creator", "updater", "createTime", "updateTime", "deleted",
                        "postingVersion", "accountId", "contractId", "invoiceType");
        assertThat(projected.get("supplierName")).isEqualTo("顺达五金");
        assertThat(projected.get("itemCount")).isEqualTo(2);
        assertThat(projected.get("itemSummary").toString()).contains("镀锌铁丝×10捆").contains("焊条×2箱");

        ArgumentCaptor<cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderPageReqVO> reqCaptor =
                ArgumentCaptor.forClass(cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderPageReqVO.class);
        verify(purchaseOrderService).getPurchaseOrderPage(reqCaptor.capture());
        assertThat(reqCaptor.getValue().getKeyword()).isEqualTo("No.2166545");
        assertThat(reqCaptor.getValue().getNo()).isNull();
        verify(supplierService).getSupplierList(any());
        verify(purchaseOrderService).getPurchaseOrderItemListByOrderIds(List.of(301L, 302L));

        String bareJson = McpIsoJsonSupport.toJson(List.of(first, second));
        String projectedJson = McpIsoJsonSupport.toJson(items);
        assertThat(projectedJson.length() * 100 <= bareJson.length() * 55)
                .as("projected purchase order JSON should reduce token volume by at least 45%%")
                .isTrue();
    }

    @Test
    void queryPurchaseIns_projectsLeanFieldsAndBatchLoadsSupplierAndItems() {
        ErpPurchaseInDO first = fullPurchaseIn(401L, "RK401");
        ErpPurchaseInDO second = fullPurchaseIn(402L, "RK402");
        when(purchaseInService.getPurchaseInPage(any())).thenReturn(new PageResult<>(List.of(first, second), 2L));
        when(supplierService.getSupplierList(any())).thenReturn(List.of(fullSupplier(15L, "顺达五金")));
        when(purchaseInService.getPurchaseInItemListByInIds(List.of(401L, 402L))).thenReturn(List.of(
                inItem(401L, "镀锌铁丝", "10", "捆"),
                inItem(401L, "焊条", "2", "箱"),
                inItem(402L, "膨胀螺栓", "20", "盒")));

        McpToolResult result = purchaseAndStockTool.erpQueryStockAndPurchases(
                1024L, Map.of("keyword", "No.2166545"), "PURCHASE_IN", 1, 20);

        assertThat(result.getStatus()).isEqualTo(McpToolResult.STATUS_OK);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.getData();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) data.get("items");
        assertThat(items).hasSize(2);
        Map<String, Object> projected = items.get(0);
        assertThat(projected)
                .containsKeys("id", "no", "status", "supplierId", "supplierName", "warehouseId",
                        "inTime", "arrivalDate", "truckNo", "totalCount", "totalPrice", "remark",
                        "itemCount", "itemSummary")
                .doesNotContainKeys("creator", "updater", "createTime", "updateTime", "deleted",
                        "postingVersion", "accountId", "orderId", "orderNo", "invoiceType");
        assertThat(projected.get("supplierName")).isEqualTo("顺达五金");
        assertThat(projected.get("itemCount")).isEqualTo(2);

        ArgumentCaptor<cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO> reqCaptor =
                ArgumentCaptor.forClass(cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO.class);
        verify(purchaseInService).getPurchaseInPage(reqCaptor.capture());
        assertThat(reqCaptor.getValue().getKeyword()).isEqualTo("No.2166545");
        assertThat(reqCaptor.getValue().getNo()).isNull();
        verify(supplierService).getSupplierList(any());
        verify(purchaseInService).getPurchaseInItemListByInIds(List.of(401L, 402L));

        String bareJson = McpIsoJsonSupport.toJson(List.of(first, second));
        String projectedJson = McpIsoJsonSupport.toJson(items);
        assertThat(projectedJson.length() * 100 <= bareJson.length() * 55)
                .as("projected purchase-in JSON should reduce token volume by at least 45%%")
                .isTrue();
    }

    private ErpPurchaseOrderDO fullPurchaseOrder(Long id, String no) {
        ErpPurchaseOrderDO order = new ErpPurchaseOrderDO();
        order.setId(id);
        order.setNo(no);
        order.setStatus(ErpAuditStatus.PROCESS.getStatus());
        order.setSupplierId(15L);
        order.setAccountId(71L);
        order.setOrderTime(LocalDateTime.of(2026, 12, 1, 9, 30));
        order.setProjectId(1024L);
        order.setContractId(0L);
        order.setWarehouseId(200L);
        order.setArrivalDate(LocalDate.of(2026, 12, 2));
        order.setTruckNo("苏A88888");
        order.setInvoiceType("NORMAL");
        order.setDefaultTaxPercent(new BigDecimal("13"));
        order.setPostingVersion(3);
        order.setTotalCount(new BigDecimal("12"));
        order.setTotalPrice(new BigDecimal("1850.00"));
        order.setTotalProductPrice(new BigDecimal("1637.17"));
        order.setTotalTaxPrice(new BigDecimal("212.83"));
        order.setDiscountPercent(BigDecimal.ZERO);
        order.setDiscountPrice(BigDecimal.ZERO);
        order.setDepositPrice(BigDecimal.ZERO);
        order.setFileUrl("http://files/purchase-order/301.jpg");
        order.setRemark("No.2166545 防重");
        order.setInCount(BigDecimal.ZERO);
        order.setReturnCount(BigDecimal.ZERO);
        order.setCreateTime(LocalDateTime.of(2026, 12, 1, 9, 31));
        order.setUpdateTime(LocalDateTime.of(2026, 12, 1, 9, 32));
        order.setCreator("1024");
        order.setUpdater("1024");
        order.setDeleted(false);
        return order;
    }

    private ErpPurchaseInDO fullPurchaseIn(Long id, String no) {
        ErpPurchaseInDO record = new ErpPurchaseInDO();
        record.setId(id);
        record.setNo(no);
        record.setStatus(ErpAuditStatus.PROCESS.getStatus());
        record.setSupplierId(15L);
        record.setAccountId(71L);
        record.setInTime(LocalDateTime.of(2026, 12, 1, 9, 30));
        record.setOrderId(301L);
        record.setOrderNo("CGDD301");
        record.setProjectId(1024L);
        record.setContractId(0L);
        record.setWarehouseId(200L);
        record.setArrivalDate(LocalDate.of(2026, 12, 2));
        record.setTruckNo("苏A88888");
        record.setInvoiceType("NORMAL");
        record.setInvoiceStatus("UNRECEIVED");
        record.setInvoiceNo("FP001");
        record.setInvoiceDate(LocalDate.of(2026, 12, 3));
        record.setInvoiceFileUrl("http://files/invoice.pdf");
        record.setPostingVersion(3);
        record.setSettlementMode("PAYABLE");
        record.setAdvancePayerName("张三");
        record.setAdvanceReimburseId(81L);
        record.setTotalCount(new BigDecimal("12"));
        record.setTotalPrice(new BigDecimal("1850.00"));
        record.setPaymentPrice(BigDecimal.ZERO);
        record.setTotalProductPrice(new BigDecimal("1637.17"));
        record.setTotalTaxPrice(new BigDecimal("212.83"));
        record.setDiscountPercent(BigDecimal.ZERO);
        record.setDiscountPrice(BigDecimal.ZERO);
        record.setOtherPrice(BigDecimal.ZERO);
        record.setFileUrl("http://files/purchase-in/401.jpg");
        record.setRemark("No.2166545 防重");
        record.setCreateTime(LocalDateTime.of(2026, 12, 1, 9, 31));
        record.setUpdateTime(LocalDateTime.of(2026, 12, 1, 9, 32));
        record.setCreator("1024");
        record.setUpdater("1024");
        record.setDeleted(false);
        return record;
    }

    private ErpSupplierDO fullSupplier(Long id, String name) {
        ErpSupplierDO supplier = new ErpSupplierDO();
        supplier.setId(id);
        supplier.setName(name);
        return supplier;
    }

    private ErpPurchaseOrderItemDO orderItem(Long orderId, String name, String count, String unit) {
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO();
        item.setOrderId(orderId);
        item.setItemName(name);
        item.setCount(new BigDecimal(count));
        item.setUnit(unit);
        return item;
    }

    private ErpPurchaseInItemDO inItem(Long inId, String name, String count, String unit) {
        ErpPurchaseInItemDO item = new ErpPurchaseInItemDO();
        item.setInId(inId);
        item.setItemName(name);
        item.setCount(new BigDecimal(count));
        item.setUnit(unit);
        return item;
    }

}
