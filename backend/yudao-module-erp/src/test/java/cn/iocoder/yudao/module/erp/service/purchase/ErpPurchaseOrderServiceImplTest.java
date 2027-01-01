package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderItemSaveReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order.ErpPurchaseOrderSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseOrderMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_CATALOG_DISABLED;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_DELETE_FAIL_EXISTS_IN;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_DELETE_FAIL_EXISTS_RETURN;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_DISCOUNT_PRICE_INVALID;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_PAYMENT_PROOF_REQUIRED;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_PROCESS_FAIL_IN_APPROVED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPurchaseOrderServiceImpl} 主子表与采购清单联动单元测试。
 */
@ExtendWith(MockitoExtension.class)
class ErpPurchaseOrderServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpPurchaseOrderDO.class);
    }

    private static final Long ORDER_ID = 500L;
    private static final Long PROJECT_ID = 7L;
    private static final Long WAREHOUSE_ID = 3L;
    private static final Long SUPPLIER_ID = 1L;
    private static final Long CATALOG_ID = 9L;

    @Mock
    private ErpPurchaseOrderMapper purchaseOrderMapper;
    @Mock
    private ErpPurchaseOrderItemMapper purchaseOrderItemMapper;
    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpSupplierService supplierService;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpDocumentAttachmentService documentAttachmentService;
    @Mock
    private ErpPurchaseInService purchaseInService;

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
    @SuppressWarnings("unchecked")
    void create_externalPendingOrder_defersCatalogFinancialSync() {
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX)).thenReturn("CGDD0002");
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        when(purchaseCatalogService.upsertForPurchaseOrder(eq(SUPPLIER_ID), eq("PIPE_FITTING"),
                eq("焊条"), eq("J422"), eq("kg"), eq(new BigDecimal("5.50")),
                eq(ErpInvoiceTypeEnum.SPECIAL.getType()), eq(new BigDecimal("13")), eq(true)))
                .thenReturn(new ErpPurchaseCatalogDO().setId(55L).setCode("CGQD0001")
                        .setName("焊条").setSpec("J422").setUnit("kg").setStatus(1));
        when(purchaseOrderMapper.insert(any(ErpPurchaseOrderDO.class))).thenAnswer(invocation -> {
            ErpPurchaseOrderDO order = invocation.getArgument(0);
            order.setId(ORDER_ID);
            return 1;
        });

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        ErpPurchaseOrderSaveReqVO.Item item = new ErpPurchaseOrderSaveReqVO.Item();
        item.setCategory("PIPE_FITTING");
        item.setItemName(" 焊条 ");
        item.setSpec("J422");
        item.setUnit(" kg ");
        item.setPurchasePrice(new BigDecimal("5.50"));
        item.setTaxPercent(new BigDecimal("13"));
        item.setCount(new BigDecimal("10"));
        reqVO.setItems(List.of(item));

        Long id = purchaseOrderService.createPurchaseOrder(reqVO, true);

        assertThat(id).isEqualTo(ORDER_ID);
        verify(purchaseCatalogService).upsertForPurchaseOrder(eq(SUPPLIER_ID), eq("PIPE_FITTING"),
                eq("焊条"), eq("J422"), eq("kg"), eq(new BigDecimal("5.50")),
                eq(ErpInvoiceTypeEnum.SPECIAL.getType()), eq(new BigDecimal("13")), eq(true));
        ArgumentCaptor<ErpPurchaseOrderDO> orderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getStatus()).isEqualTo(ErpAuditStatus.PROCESS.getStatus());
        assertThat(orderCaptor.getValue().getTotalPrice()).isEqualByComparingTo("62.15");
        ArgumentCaptor<List<ErpPurchaseOrderItemDO>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(purchaseOrderItemMapper).insertBatch(itemsCaptor.capture());
        assertThat(itemsCaptor.getValue().get(0).getCatalogId()).isEqualTo(55L);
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
        AtomicReference<ErpPurchaseOrderItemDO> inserted = new AtomicReference<>();
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenAnswer(invocation ->
                inserted.get() == null ? List.of() : List.of(inserted.get()));
        when(purchaseCatalogService.upsertForPurchaseOrder(eq(SUPPLIER_ID), eq("PIPE_FITTING"),
                eq("焊条"), eq("J422"), eq("kg"), eq(new BigDecimal("5.50")),
                eq(ErpInvoiceTypeEnum.SPECIAL.getType()), eq(new BigDecimal("13"))))
                .thenReturn(new ErpPurchaseCatalogDO().setId(55L).setCode("CGQD0001")
                        .setName("焊条").setSpec("J422").setUnit("kg"));
        when(purchaseOrderItemMapper.insert(any(ErpPurchaseOrderItemDO.class))).thenAnswer(invocation -> {
            ErpPurchaseOrderItemDO item = invocation.getArgument(0);
            item.setId(900L);
            inserted.set(item);
            return 1;
        });
        when(purchaseOrderMapper.selectById(ORDER_ID)).thenReturn(order);

        ErpPurchaseOrderItemSaveReqVO reqVO = new ErpPurchaseOrderItemSaveReqVO()
                .setOrderId(ORDER_ID)
                .setCategory("PIPE_FITTING")
                .setItemName(" 焊条 ")
                .setSpec("J422")
                .setUnit(" kg ")
                .setPurchasePrice(new BigDecimal("5.50"))
                .setCount(new BigDecimal("10"));

        Long itemId = purchaseOrderService.createPurchaseOrderItem(reqVO);

        assertThat(itemId).isEqualTo(900L);
        ErpPurchaseOrderItemDO item = inserted.get();
        assertThat(item).isNotNull();
        assertThat(item.getBoqItemId()).isNull();
        assertThat(item.getCatalogId()).isEqualTo(55L);
        assertThat(item.getCategory()).isEqualTo("PIPE_FITTING");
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
        when(documentAttachmentService.hasAttachments(
                DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF, ORDER_ID)).thenReturn(true);
        when(purchaseOrderMapper.updateByIdAndStatus(eq(ORDER_ID),
                eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);

        purchaseOrderService.updatePurchaseOrderStatus(ORDER_ID, ErpAuditStatus.APPROVE.getStatus());

        verify(purchaseCatalogService).applyOrderApproveWriteBack(55L,
                new BigDecimal("5.50"), ErpInvoiceTypeEnum.SPECIAL.getType(),
                new BigDecimal("13"), new BigDecimal("10"), new BigDecimal("62.15"),
                LocalDate.of(2026, 11, 21));
        verify(purchaseInService).createDraftFromApprovedOrder(order, List.of(item));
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

        verify(purchaseInService).deleteDraftByOrderIdOnOrderUnapprove(ORDER_ID);
        verify(purchaseCatalogService).rollbackOrderApproveWriteBack(55L,
                new BigDecimal("10"), new BigDecimal("62.15"));
        verify(purchaseCatalogService, never()).applyOrderApproveWriteBack(any(), any(), any(),
                any(), any(), any(), any());
    }

    @Test
    void reverse_approvedPurchaseInExists_rejected() {
        ErpPurchaseOrderDO order = buildOrder(20, "CGDD0001");
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of());
        doThrow(ServiceExceptionUtil.exception(PURCHASE_ORDER_PROCESS_FAIL_IN_APPROVED, "CGRK0001"))
                .when(purchaseInService).deleteDraftByOrderIdOnOrderUnapprove(ORDER_ID);

        assertThatThrownBy(() -> purchaseOrderService.updatePurchaseOrderStatus(
                ORDER_ID, ErpAuditStatus.PROCESS.getStatus()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_ORDER_PROCESS_FAIL_IN_APPROVED.getCode());
        verify(purchaseOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateOrder_withItems_allowsHeaderChangeAndReplacesItems() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(8L, 4L))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(77L).setSupplierId(2L)
                .setCode("0101").setName("焊接钢管").setSpec("DN50").setUnit("m")
                .setRefUnitPrice(new BigDecimal("20.00")).setStatus(0);
        when(purchaseCatalogService.validatePurchaseCatalogUsable(77L)).thenReturn(catalog);

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setId(ORDER_ID);
        reqVO.setProjectId(8L);
        reqVO.setWarehouseId(4L);
        reqVO.setSupplierId(2L);
        ErpPurchaseOrderSaveReqVO.Item reqItem = new ErpPurchaseOrderSaveReqVO.Item();
        reqItem.setCatalogId(77L);
        reqItem.setCount(new BigDecimal("5"));
        reqItem.setPurchasePrice(new BigDecimal("20.00"));
        reqVO.setItems(List.of(reqItem));

        purchaseOrderService.updatePurchaseOrder(reqVO);

        verify(purchaseOrderItemMapper).deleteByOrderId(ORDER_ID);
        ArgumentCaptor<List<ErpPurchaseOrderItemDO>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(purchaseOrderItemMapper).insertBatch(itemsCaptor.capture());
        assertThat(itemsCaptor.getValue()).hasSize(1);
        assertThat(itemsCaptor.getValue().get(0).getOrderId()).isEqualTo(ORDER_ID);
        assertThat(itemsCaptor.getValue().get(0).getCatalogId()).isEqualTo(77L);
        ArgumentCaptor<ErpPurchaseOrderDO> orderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).update(orderCaptor.capture(), any(LambdaUpdateWrapper.class));
        assertThat(orderCaptor.getValue().getProjectId()).isEqualTo(8L);
        assertThat(orderCaptor.getValue().getSupplierId()).isEqualTo(2L);
        assertThat(orderCaptor.getValue().getTotalProductPrice()).isEqualByComparingTo("100.00");
        assertThat(orderCaptor.getValue().getTotalTaxPrice()).isEqualByComparingTo("13.00");
        assertThat(orderCaptor.getValue().getTotalPrice()).isEqualByComparingTo("113.00");
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateOrder_withItems_allowsExistingDisabledOrderAutoCatalog() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        ErpPurchaseOrderItemDO existing = new ErpPurchaseOrderItemDO()
                .setId(1L).setOrderId(ORDER_ID).setCatalogId(55L);
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(existing));
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        doThrow(ServiceExceptionUtil.exception(PURCHASE_CATALOG_DISABLED, 55L))
                .when(purchaseCatalogService).validatePurchaseCatalogUsable(55L);
        when(purchaseCatalogService.getPurchaseCatalog(55L))
                .thenReturn(new ErpPurchaseCatalogDO().setId(55L).setSupplierId(SUPPLIER_ID)
                        .setCode("CGQD0001").setName("焊条").setSpec("J422").setUnit("kg")
                        .setSourceType("ORDER_AUTO").setStatus(1));

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setId(ORDER_ID);
        ErpPurchaseOrderSaveReqVO.Item reqItem = new ErpPurchaseOrderSaveReqVO.Item();
        reqItem.setCatalogId(55L);
        reqItem.setCount(new BigDecimal("10"));
        reqItem.setPurchasePrice(new BigDecimal("5.50"));
        reqItem.setTaxPercent(new BigDecimal("13"));
        reqVO.setItems(List.of(reqItem));

        purchaseOrderService.updatePurchaseOrder(reqVO);

        verify(purchaseOrderItemMapper).deleteByOrderId(ORDER_ID);
        ArgumentCaptor<List<ErpPurchaseOrderItemDO>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(purchaseOrderItemMapper).insertBatch(itemsCaptor.capture());
        assertThat(itemsCaptor.getValue()).hasSize(1);
        assertThat(itemsCaptor.getValue().get(0).getCatalogId()).isEqualTo(55L);
        assertThat(itemsCaptor.getValue().get(0).getItemName()).isEqualTo("焊条");
    }

    @Test
    void updateOrder_withItems_rejectsNewDisabledCatalog() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        ErpPurchaseOrderItemDO existing = new ErpPurchaseOrderItemDO()
                .setId(1L).setOrderId(ORDER_ID).setCatalogId(55L);
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(existing));
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        doThrow(ServiceExceptionUtil.exception(PURCHASE_CATALOG_DISABLED, 66L))
                .when(purchaseCatalogService).validatePurchaseCatalogUsable(66L);

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setId(ORDER_ID);
        ErpPurchaseOrderSaveReqVO.Item reqItem = new ErpPurchaseOrderSaveReqVO.Item();
        reqItem.setCatalogId(66L);
        reqItem.setCount(BigDecimal.ONE);
        reqItem.setPurchasePrice(new BigDecimal("5.00"));
        reqVO.setItems(List.of(reqItem));

        assertThatThrownBy(() -> purchaseOrderService.updatePurchaseOrder(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_DISABLED.getCode());
        verify(purchaseCatalogService, never()).getPurchaseCatalog(66L);
        verify(purchaseOrderItemMapper, never()).deleteByOrderId(ORDER_ID);
        verify(purchaseOrderItemMapper, never()).insertBatch(anyList());
    }

    @Test
    void updateOrder_withItems_rejectsManuallyDisabledExistingCatalog() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        ErpPurchaseOrderItemDO existing = new ErpPurchaseOrderItemDO()
                .setId(1L).setOrderId(ORDER_ID).setCatalogId(55L);
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(existing));
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        doThrow(ServiceExceptionUtil.exception(PURCHASE_CATALOG_DISABLED, 55L))
                .when(purchaseCatalogService).validatePurchaseCatalogUsable(55L);
        when(purchaseCatalogService.getPurchaseCatalog(55L))
                .thenReturn(new ErpPurchaseCatalogDO().setId(55L).setSupplierId(SUPPLIER_ID)
                        .setSourceType("MANUAL").setStatus(1));

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setId(ORDER_ID);
        ErpPurchaseOrderSaveReqVO.Item reqItem = new ErpPurchaseOrderSaveReqVO.Item();
        reqItem.setCatalogId(55L);
        reqItem.setCount(BigDecimal.ONE);
        reqItem.setPurchasePrice(new BigDecimal("5.00"));
        reqVO.setItems(List.of(reqItem));

        assertThatThrownBy(() -> purchaseOrderService.updatePurchaseOrder(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_CATALOG_DISABLED.getCode());
        verify(purchaseOrderItemMapper, never()).deleteByOrderId(ORDER_ID);
        verify(purchaseOrderItemMapper, never()).insertBatch(anyList());
    }

    @Test
    void updateOrderItem_withExistingDisabledOrderAutoCatalog_succeeds() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        ErpPurchaseOrderItemDO oldItem = new ErpPurchaseOrderItemDO()
                .setId(1L).setOrderId(ORDER_ID).setCatalogId(55L);
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectById(1L)).thenReturn(oldItem);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(oldItem));
        when(purchaseOrderMapper.selectById(ORDER_ID)).thenReturn(order);
        doThrow(ServiceExceptionUtil.exception(PURCHASE_CATALOG_DISABLED, 55L))
                .when(purchaseCatalogService).validatePurchaseCatalogUsable(55L);
        when(purchaseCatalogService.getPurchaseCatalog(55L))
                .thenReturn(new ErpPurchaseCatalogDO().setId(55L).setSupplierId(SUPPLIER_ID)
                        .setCode("CGQD0001").setName("焊条").setSpec("J422").setUnit("kg")
                        .setSourceType("ORDER_AUTO").setStatus(1));

        ErpPurchaseOrderItemSaveReqVO reqVO = new ErpPurchaseOrderItemSaveReqVO()
                .setId(1L).setOrderId(ORDER_ID).setCatalogId(55L)
                .setCount(new BigDecimal("12"))
                .setPurchasePrice(new BigDecimal("5.50"))
                .setTaxPercent(new BigDecimal("13"));

        purchaseOrderService.updatePurchaseOrderItem(reqVO);

        ArgumentCaptor<ErpPurchaseOrderItemDO> captor = ArgumentCaptor.forClass(ErpPurchaseOrderItemDO.class);
        verify(purchaseOrderItemMapper).updateById(captor.capture());
        assertThat(captor.getValue().getCatalogId()).isEqualTo(55L);
        assertThat(captor.getValue().getCount()).isEqualByComparingTo("12");
        assertThat(captor.getValue().getItemName()).isEqualTo("焊条");
    }

    @Test
    void createItem_longBoqSpec_clampedTo128() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        String longSpec = "S".repeat(200);
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of());
        when(purchaseCatalogService.upsertForPurchaseOrder(eq(SUPPLIER_ID), eq("OTHER"),
                eq("焊接钢管"), eq("S".repeat(128)), eq("m"), eq(new BigDecimal("10.00")),
                eq(ErpInvoiceTypeEnum.SPECIAL.getType()), eq(new BigDecimal("13"))))
                .thenReturn(new ErpPurchaseCatalogDO().setId(55L).setCode("CGQD0055")
                        .setName("焊接钢管").setSpec("S".repeat(128)).setUnit("m"));
        when(purchaseOrderMapper.selectById(ORDER_ID)).thenReturn(order);

        ErpPurchaseOrderItemSaveReqVO reqVO = new ErpPurchaseOrderItemSaveReqVO()
                .setOrderId(ORDER_ID)
                .setItemName("焊接钢管")
                .setSpec(longSpec)
                .setUnit("m")
                .setPurchasePrice(new BigDecimal("10.00"))
                .setCount(new BigDecimal("2"));
        purchaseOrderService.createPurchaseOrderItem(reqVO);

        ArgumentCaptor<ErpPurchaseOrderItemDO> captor = ArgumentCaptor.forClass(ErpPurchaseOrderItemDO.class);
        verify(purchaseOrderItemMapper).insert(captor.capture());
        assertThat(captor.getValue().getSpec()).hasSize(128).isEqualTo("S".repeat(128));
    }

    @Test
    @SuppressWarnings("unchecked")
    void updatePurchaseOrder_nullableFieldsCleared() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0001");
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of());
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setId(ORDER_ID);
        reqVO.setAccountId(null);
        reqVO.setFileUrl(null);
        reqVO.setRemark(null);

        purchaseOrderService.updatePurchaseOrder(reqVO);

        ArgumentCaptor<LambdaUpdateWrapper<ErpPurchaseOrderDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(purchaseOrderMapper).update(any(ErpPurchaseOrderDO.class), wrapperCaptor.capture());
        assertThat(wrapperCaptor.getValue().getSqlSet())
                .contains("account_id", "file_url", "remark");
    }

    @Test
    void createPurchaseOrder_fourDecimalCount_preservedWithoutTruncation() {
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX)).thenReturn("CGDD0009");
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO();
        catalog.setId(CATALOG_ID);
        catalog.setCode("CGQD0009");
        catalog.setCategory("PIPE_FITTING");
        catalog.setName("开平板");
        catalog.setSpec("1510*6000*10");
        catalog.setUnit("t");
        catalog.setSupplierId(SUPPLIER_ID);
        catalog.setRefUnitPrice(new BigDecimal("3350.00"));
        catalog.setDefaultInvoiceType("NONE");
        catalog.setDefaultTaxPercent(BigDecimal.ZERO);
        catalog.setStatus(0);
        when(purchaseCatalogService.validatePurchaseCatalogUsable(CATALOG_ID)).thenReturn(catalog);
        org.mockito.Mockito.doAnswer(inv -> {
            inv.<ErpPurchaseOrderDO>getArgument(0).setId(ORDER_ID);
            return 1;
        }).when(purchaseOrderMapper).insert(any(ErpPurchaseOrderDO.class));

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setInvoiceType("NONE");
        reqVO.setDefaultTaxPercent(BigDecimal.ZERO);
        ErpPurchaseOrderSaveReqVO.Item item = new ErpPurchaseOrderSaveReqVO.Item();
        item.setCatalogId(CATALOG_ID);
        item.setCount(new BigDecimal("1.3278"));
        item.setPurchasePrice(new BigDecimal("3350.00"));
        item.setTaxPercent(BigDecimal.ZERO);
        reqVO.setItems(List.of(item));

        purchaseOrderService.createPurchaseOrder(reqVO);

        ArgumentCaptor<ErpPurchaseOrderDO> orderCaptor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getTotalCount()).isEqualByComparingTo("1.3278");
        assertThat(orderCaptor.getValue().getTotalProductPrice()).isEqualByComparingTo("4448.13");
        assertThat(orderCaptor.getValue().getTotalPrice()).isEqualByComparingTo("4448.13");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ErpPurchaseOrderItemDO>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(purchaseOrderItemMapper).insertBatch(itemsCaptor.capture());
        assertThat(itemsCaptor.getValue()).hasSize(1);
        assertThat(itemsCaptor.getValue().get(0).getCount()).isEqualByComparingTo("1.3278");
        assertThat(itemsCaptor.getValue().get(0).getTotalPrice()).isEqualByComparingTo("4448.13");
    }

    @Test
    void deletePurchaseOrder_softDeletesItemsBeforeHeader() {
        ErpPurchaseOrderDO order = buildOrder(ErpAuditStatus.PROCESS.getStatus(), "CGDD0010");
        when(purchaseOrderMapper.selectByIds(List.of(ORDER_ID))).thenReturn(List.of(order));

        purchaseOrderService.deletePurchaseOrder(List.of(ORDER_ID));

        InOrder inOrder = inOrder(purchaseOrderItemMapper, purchaseOrderMapper);
        inOrder.verify(purchaseOrderItemMapper).deleteByOrderId(ORDER_ID);
        inOrder.verify(purchaseOrderMapper).deleteById(ORDER_ID);
    }

    @Test
    void deletePurchaseOrder_blockedWhenPurchaseInExists() {
        ErpPurchaseOrderDO order = buildOrder(ErpAuditStatus.PROCESS.getStatus(), "CGDD0011");
        when(purchaseOrderMapper.selectByIds(List.of(ORDER_ID))).thenReturn(List.of(order));
        when(purchaseInMapper.selectListByOrderId(ORDER_ID))
                .thenReturn(List.of(ErpPurchaseInDO.builder().id(1L).build()));

        assertThatThrownBy(() -> purchaseOrderService.deletePurchaseOrder(List.of(ORDER_ID)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_ORDER_DELETE_FAIL_EXISTS_IN.getCode());
        verify(purchaseOrderItemMapper, never()).deleteByOrderId(ORDER_ID);
        verify(purchaseOrderMapper, never()).deleteById(ORDER_ID);
    }

    @Test
    void deletePurchaseOrder_blockedWhenPurchaseReturnExists() {
        ErpPurchaseOrderDO order = buildOrder(ErpAuditStatus.PROCESS.getStatus(), "CGDD0012");
        when(purchaseOrderMapper.selectByIds(List.of(ORDER_ID))).thenReturn(List.of(order));
        when(purchaseReturnMapper.selectListByOrderId(ORDER_ID))
                .thenReturn(List.of(ErpPurchaseReturnDO.builder().id(2L).build()));

        assertThatThrownBy(() -> purchaseOrderService.deletePurchaseOrder(List.of(ORDER_ID)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_ORDER_DELETE_FAIL_EXISTS_RETURN.getCode());
        verify(purchaseOrderItemMapper, never()).deleteByOrderId(ORDER_ID);
        verify(purchaseOrderMapper, never()).deleteById(ORDER_ID);
    }

    @Test
    void approve_withoutPaymentProof_rejected() {
        ErpPurchaseOrderDO order = buildOrder(10, "CGDD0013");
        ErpPurchaseOrderItemDO item = new ErpPurchaseOrderItemDO().setId(1L)
                .setCatalogId(55L).setPurchasePrice(new BigDecimal("100.00"))
                .setTaxPercent(BigDecimal.ZERO).setCount(BigDecimal.ONE)
                .setTotalPrice(new BigDecimal("100.00")).setTaxPrice(BigDecimal.ZERO);
        when(purchaseOrderMapper.selectByIdForUpdate(ORDER_ID)).thenReturn(order);
        when(purchaseOrderItemMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(item));
        when(documentAttachmentService.hasAttachments(
                DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF, ORDER_ID)).thenReturn(false);

        assertThatThrownBy(() -> purchaseOrderService.updatePurchaseOrderStatus(
                ORDER_ID, ErpAuditStatus.APPROVE.getStatus()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_ORDER_PAYMENT_PROOF_REQUIRED.getCode());
        verify(purchaseOrderMapper, never()).updateByIdAndStatus(any(), any(), any());
    }

    @Test
    void create_withExplicitDiscountPrice_preservesExactAmount() {
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX)).thenReturn("CGDD0014");
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(CATALOG_ID).setCode("CGQD0014")
                .setCategory("OTHER").setName("水阀").setSpec("DN50").setUnit("个")
                .setSupplierId(SUPPLIER_ID).setRefUnitPrice(new BigDecimal("1238.50"))
                .setDefaultInvoiceType("NONE").setDefaultTaxPercent(BigDecimal.ZERO).setStatus(0);
        when(purchaseCatalogService.validatePurchaseCatalogUsable(CATALOG_ID)).thenReturn(catalog);
        org.mockito.Mockito.doAnswer(inv -> {
            inv.<ErpPurchaseOrderDO>getArgument(0).setId(ORDER_ID);
            return 1;
        }).when(purchaseOrderMapper).insert(any(ErpPurchaseOrderDO.class));

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setInvoiceType("NONE");
        reqVO.setDefaultTaxPercent(BigDecimal.ZERO);
        reqVO.setDiscountPrice(new BigDecimal("38.50"));
        ErpPurchaseOrderSaveReqVO.Item item = new ErpPurchaseOrderSaveReqVO.Item();
        item.setCatalogId(CATALOG_ID);
        item.setCount(BigDecimal.ONE);
        item.setPurchasePrice(new BigDecimal("1238.50"));
        item.setTaxPercent(BigDecimal.ZERO);
        reqVO.setItems(List.of(item));

        purchaseOrderService.createPurchaseOrder(reqVO);

        ArgumentCaptor<ErpPurchaseOrderDO> captor = ArgumentCaptor.forClass(ErpPurchaseOrderDO.class);
        verify(purchaseOrderMapper).insert(captor.capture());
        ErpPurchaseOrderDO saved = captor.getValue();
        assertThat(saved.getTotalProductPrice()).isEqualByComparingTo("1238.50");
        assertThat(saved.getDiscountPrice()).isEqualByComparingTo("38.50");
        assertThat(saved.getTotalPrice()).isEqualByComparingTo("1200.00");
        assertThat(saved.getDiscountPercent()).isEqualByComparingTo("3.11");
    }

    @Test
    void create_withInvalidDiscountPrice_rejected() {
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX)).thenReturn("CGDD0015");
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO().setId(CATALOG_ID).setCode("CGQD0015")
                .setCategory("OTHER").setName("水阀").setSpec("DN50").setUnit("个")
                .setSupplierId(SUPPLIER_ID).setRefUnitPrice(new BigDecimal("100.00"))
                .setDefaultInvoiceType("NONE").setDefaultTaxPercent(BigDecimal.ZERO).setStatus(0);
        when(purchaseCatalogService.validatePurchaseCatalogUsable(CATALOG_ID)).thenReturn(catalog);

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setInvoiceType("NONE");
        reqVO.setDefaultTaxPercent(BigDecimal.ZERO);
        reqVO.setDiscountPrice(new BigDecimal("120.00"));
        ErpPurchaseOrderSaveReqVO.Item item = new ErpPurchaseOrderSaveReqVO.Item();
        item.setCatalogId(CATALOG_ID);
        item.setCount(BigDecimal.ONE);
        item.setPurchasePrice(new BigDecimal("100.00"));
        item.setTaxPercent(BigDecimal.ZERO);
        reqVO.setItems(List.of(item));

        assertThatThrownBy(() -> purchaseOrderService.createPurchaseOrder(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_ORDER_DISCOUNT_PRICE_INVALID.getCode());
        verify(purchaseOrderMapper, never()).insert(any(ErpPurchaseOrderDO.class));
    }

    @Test
    void createAndDelete_persistsAndDeletesSeparateAttachmentBizTypes() {
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_ORDER_NO_PREFIX)).thenReturn("CGDD0016");
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, WAREHOUSE_ID))
                .thenReturn(new ErpProjectWarehouseDO());
        when(purchaseOrderMapper.insert(any(ErpPurchaseOrderDO.class))).thenAnswer(invocation -> {
            ErpPurchaseOrderDO order = invocation.getArgument(0);
            order.setId(ORDER_ID);
            return 1;
        });

        ErpPurchaseOrderSaveReqVO reqVO = buildOrderReqVO();
        reqVO.setProofImages(List.of("https://oss.example.com/receipt.png"));
        reqVO.setPaymentProofImages(List.of("https://oss.example.com/pay.png"));
        purchaseOrderService.createPurchaseOrder(reqVO);

        verify(documentAttachmentService).replaceAll(eq(DocumentBizTypeConstants.PURCHASE_ORDER),
                eq(ORDER_ID), anyList());
        verify(documentAttachmentService).replaceAll(eq(DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF),
                eq(ORDER_ID), anyList());

        ErpPurchaseOrderDO existing = buildOrder(ErpAuditStatus.PROCESS.getStatus(), "CGDD0016");
        when(purchaseOrderMapper.selectByIds(List.of(ORDER_ID))).thenReturn(List.of(existing));
        purchaseOrderService.deletePurchaseOrder(List.of(ORDER_ID));

        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.PURCHASE_ORDER, ORDER_ID);
        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF, ORDER_ID);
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
