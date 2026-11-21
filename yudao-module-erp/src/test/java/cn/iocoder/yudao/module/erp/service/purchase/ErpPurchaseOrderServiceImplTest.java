package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderItemSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPurchaseOrderServiceImpl} 主子表与采购清单联动单元测试。
 */
@ExtendWith(MockitoExtension.class)
class ErpPurchaseOrderServiceImplTest {

    private static final Long ORDER_ID = 500L;
    private static final Long PROJECT_ID = 7L;
    private static final Long WAREHOUSE_ID = 3L;
    private static final Long SUPPLIER_ID = 1L;

    @Mock
    private ErpPurchaseOrderMapper purchaseOrderMapper;
    @Mock
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpBoqItemService boqItemService;
    @Mock
    private ErpBoqItemMapper boqItemMapper;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;

    @InjectMocks
    private ErpPurchaseOrderServiceImpl purchaseOrderService;

    @Test
    void create_emptyItems_allowedWithZeroTotals() {
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX)).thenReturn("CGDD0001");
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        when(purchaseOrderMapper.insert(any(ErpPurchaseOrderDO.class))).thenAnswer(invocation -> {
            ErpPurchaseOrderDO order = invocation.getArgument(0);
            order.setId(ORDER_ID);
            return 1;
        });

        Long id = purchaseOrderService.createPurchaseOrder(buildOrderReqVO());

        assertThat(id).isEqualTo(ORDER_ID);
        ArgumentCaptor<ErpPurchaseOrderDO> captor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).insert(captor.capture());
        ErpPurchaseOrderDO order = captor.getValue();
        assertThat(order.getStatus()).isEqualTo(ErpAuditStatus.PROCESS.getStatus());
        assertThat(order.getContractId()).isZero();
        assertThat(order.getInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.SPECIAL.getType());
        assertThat(order.getDefaultTaxPercent()).isEqualByComparingTo("13");
        assertThat(order.getTotalCount()).isEqualByComparingTo("0");
        assertThat(order.getTotalPrice()).isEqualByComparingTo("0");
        verify(purchaseOrderItemMapper, never()).insertBatch(anyList());
    }

    @Test
    void approve_emptyItems_rejected() {
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(buildOrder(10, "CGDD0001"));
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> purchaseOrderService.updatePurchaseOrderStatus(ORDER_ID,
                ErpAuditStatus.APPROVE.getStatus()))
                .isInstanceOf(ServiceException.class);
        verify(purchaseOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    void createItem_manualMode_upsertsCatalogAndProjectMaterial() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        ErpBoqItemDO boqItem = ErpBoqItemDO.builder().id(77L).itemCode("ZC0001")
                .itemName("焊条").spec("J422").unit("kg").stockUnit("kg")
                .unitPrice(new BigDecimal("5.50")).build();
        AtomicReference<ErpPurchaseOrderItemDO> inserted = new AtomicReference<>();
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenAnswer(invocation ->
                inserted.get() == null ? List.of() : List.of(inserted.get()));
        when(boqItemMapper.selectProjectMaterialItem(PROJECT_ID, "焊条", "J422", "kg"))
                .thenReturn(null);
        when(noRedisDAO.generate("ZC")).thenReturn("ZC0001");
        when(boqItemService.createMaterialItem(any())).thenReturn(77L);
        when(boqItemService.getBoqItemList(List.of(77L))).thenReturn(List.of(boqItem));
        when(boqItemService.resolveEffectiveStockUnit(boqItem)).thenReturn("kg");
        when(purchaseCatalogService.upsertForPurchaseOrder(eq(SUPPLIER_ID), eq("LOW_PRESSURE"),
                eq("焊条"), eq("J422"), eq("kg"), eq(new BigDecimal("5.50")),
                eq(ErpInvoiceTypeEnum.SPECIAL.getType()), eq(new BigDecimal("13"))))
                .thenReturn(new ErpPurchaseCatalogDO().setId(55L));
        when(purchaseOrderItemMapper.insert(any(ErpPurchaseOrderItemDO.class))).thenAnswer(invocation -> {
            ErpPurchaseOrderItemDO item = invocation.getArgument(0);
            item.setId(900L);
            inserted.set(item);
            return 1;
        });
        when(purchaseOrderMapper.selectById(ORDER_ID)).thenReturn(order);

        ErpPurchaseOrderItemSaveReqVO reqVO = new ErpPurchaseOrderItemSaveReqVO()
                .setOrderId(ORDER_ID)
                .setCategory("LOW_PRESSURE")
                .setItemName(" 焊条 ")
                .setSpec("J422")
                .setUnit(" kg ")
                .setCount(new BigDecimal("10"));

        Long itemId = purchaseOrderService.createPurchaseOrderItem(reqVO);

        assertThat(itemId).isEqualTo(900L);
        ErpPurchaseOrderItemDO item = inserted.get();
        assertThat(item).isNotNull();
        assertThat(item.getBoqItemId()).isEqualTo(77L);
        assertThat(item.getCatalogId()).isEqualTo(55L);
        assertThat(item.getCategory()).isEqualTo("LOW_PRESSURE");
        assertThat(item.getItemName()).isEqualTo("焊条");
        assertThat(item.getSpec()).isEqualTo("J422");
        assertThat(item.getUnit()).isEqualTo("kg");
        assertThat(item.getPurchasePrice()).isEqualByComparingTo("5.50");
        assertThat(item.getTaxPercent()).isEqualByComparingTo("13");
        assertThat(item.getTotalPrice()).isEqualByComparingTo("55.00");
        assertThat(item.getTaxPrice()).isEqualByComparingTo("7.15");
        ArgumentCaptor<ErpPurchaseOrderDO> orderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).updateById(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getTotalProductPrice()).isEqualByComparingTo("55.00");
        assertThat(orderCaptor.getValue().getTotalTaxPrice()).isEqualByComparingTo("7.15");
        assertThat(orderCaptor.getValue().getTotalPrice()).isEqualByComparingTo("62.15");
    }

    @Test
    void updateHeader_withItemsAndChangedProject_rejected() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID))
                .thenReturn(List.of(new ErpPurchaseOrderItemDO().setId(1L)));

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setId(ORDER_ID);
        reqVO.setProjectId(8L);

        assertThatThrownBy(() -> purchaseOrderService.updatePurchaseOrder(reqVO))
                .isInstanceOf(ServiceException.class);
        verify(purchaseOrderMapper, never()).updateById((ErpPurchaseOrderDO) any());
    }

    @Test
    void approve_items_writeBackCatalogAccumulation() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO().setId(1L)
                .setCatalogId(55L).setPurchasePrice(new BigDecimal("5.50"))
                .setTaxPercent(new BigDecimal("13")).setCount(new BigDecimal("10"))
                .setTotalPrice(new BigDecimal("55.00")).setTaxPrice(new BigDecimal("7.15"));
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item));
        when(purchaseOrderMapper.updateByIdAndStatus(eq(ORDER_ID),
                eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);

        purchaseOrderService.updatePurchaseOrderStatus(ORDER_ID, ErpAuditStatus.APPROVE.getStatus());

        verify(purchaseCatalogService).applyOrderApproveWriteBack(55L,
                new BigDecimal("5.50"), ErpInvoiceTypeEnum.SPECIAL.getType(),
                new BigDecimal("13"), new BigDecimal("10"), new BigDecimal("62.15"),
                LocalDate.of(2026, 11, 21));
    }

    @Test
    void reverse_items_rollbackCatalogAccumulation() {
        ErpPurchaseOrderDO order = buildOrder(20, "CGDD0001");
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO().setId(1L)
                .setCatalogId(55L).setCount(new BigDecimal("10"))
                .setTotalPrice(new BigDecimal("55.00")).setTaxPrice(new BigDecimal("7.15"));
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item));
        when(purchaseOrderMapper.updateByIdAndStatus(eq(ORDER_ID),
                eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);

        purchaseOrderService.updatePurchaseOrderStatus(ORDER_ID, ErpAuditStatus.PROCESS.getStatus());

        verify(purchaseCatalogService).rollbackOrderApproveWriteBack(55L,
                new BigDecimal("10"), new BigDecimal("62.15"));
        verify(purchaseCatalogService, never()).applyOrderApproveWriteBack(any(), any(), any(),
                any(), any(), any(), any());
    }

    // ==================== helper ====================

    private static ErpPurchaseOrderDO buildOrder(Integer status, String no) {
        return ErpPurchaseOrderDO.builder()
                .id(ORDER_ID)
                .no(no)
                .status(status)
                .projectId(PROJECT_ID)
                .contractId(0L)
                .warehouseId(WAREHOUSE_ID)
                .supplierId(SUPPLIER_ID)
                .orderTime(LocalDateTime.of(2026, 11, 21, 9, 0))
                .invoiceType(ErpInvoiceTypeEnum.SPECIAL.getType())
                .defaultTaxPercent(new BigDecimal("13"))
                .inCount(BigDecimal.ZERO)
                .returnCount(BigDecimal.ZERO)
                .build();
    }

    private static ErpPurchaseOrderSaveReqVO buildOrderReqVO() {
        ErpPurchaseOrderSaveReqVO reqVO = new ErpPurchaseOrderSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWarehouseId(WAREHOUSE_ID);
        reqVO.setSupplierId(SUPPLIER_ID);
        reqVO.setOrderTime(LocalDateTime.of(2026, 11, 21, 9, 0));
        reqVO.setInvoiceType(ErpInvoiceTypeEnum.SPECIAL.getType());
        reqVO.setDefaultTaxPercent(new BigDecimal("13"));
        return reqVO;
    }

}
