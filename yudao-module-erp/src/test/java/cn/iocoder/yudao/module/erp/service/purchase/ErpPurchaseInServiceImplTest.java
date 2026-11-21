package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpBoqItemService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinInvoiceService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInInvoiceSummaryRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInRegisterInvoiceReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceStatusEnum;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockAuxConsumeService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeSaveReqVO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockAuxConsumeOpTypeEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPurchaseInServiceImpl} 成本过账单元测试
 *
 * 覆盖：入库审核写 MATERIAL 成本、反审核按原版本反冲、改价重审写新版本、totalPrice=0 不写成本。
 */
@ExtendWith(MockitoExtension.class)
class ErpPurchaseInServiceImplTest {

    private static final Long IN_ID = 100L;
    private static final Long ORDER_ID = 9L;
    private static final Long PROJECT_ID = 7L;
    private static final LocalDate ARRIVAL_DATE = LocalDate.of(2026, 11, 20);

    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;
    @Mock
    private ErpAccountService accountService;
    @Mock
    private ErpBoqItemService boqItemService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpStockAuxConsumeService stockAuxConsumeService;
    @Mock
    private ErpFinInvoiceService finInvoiceService;

    @InjectMocks
    private ErpPurchaseInServiceImpl purchaseInService;

    @Test
    void approve_writesMaterialCostWithNextVersion() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0,
                new BigDecimal("1000.00"));
        stubApprove(purchaseIn);

        purchaseInService.updatePurchaseInStatus(IN_ID, ErpAuditStatus.APPROVE.getStatus());

        ArgumentCaptor<ProjectCostSaveReqVO> captor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).addCost(captor.capture());
        ProjectCostSaveReqVO cost = captor.getValue();
        assertThat(cost.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(cost.getCostType()).isEqualTo(CostTypeEnum.MATERIAL.getCostType());
        assertThat(cost.getCostCodeId()).isZero();
        assertThat(cost.getSourceType()).isEqualTo(DocumentBizTypeConstants.PURCHASE_IN);
        assertThat(cost.getSourceId()).isEqualTo(IN_ID);
        assertThat(cost.getSourceItemId()).isZero();
        assertThat(cost.getPostingVersion()).isEqualTo(1);
        assertThat(cost.getAmount()).isEqualByComparingTo("1000.00");
        assertThat(cost.getBusinessDate()).isEqualTo(ARRIVAL_DATE);
        assertThat(cost.getRemark()).isEqualTo("采购入库 CGRK001");
        verify(stockLedgerService).post(any());
    }

    @Test
    void approve_clearPreviousBStockBeforeNewBatchPosting() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0,
                new BigDecimal("1000.00"));
        stubApprove(purchaseIn);

        purchaseInService.updatePurchaseInStatus(IN_ID, ErpAuditStatus.APPROVE.getStatus(),
                List.of(1L));

        ArgumentCaptor<ErpStockAuxConsumeSaveReqVO> captor =
                ArgumentCaptor.forClass(ErpStockAuxConsumeSaveReqVO.class);
        verify(stockAuxConsumeService).createAuxConsume(captor.capture());
        ErpStockAuxConsumeSaveReqVO reqVO = captor.getValue();
        assertThat(reqVO.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(reqVO.getWarehouseId()).isEqualTo(3L);
        assertThat(reqVO.getOpType()).isEqualTo(ErpStockAuxConsumeOpTypeEnum.RESTOCK_CLEAR.getType());
        assertThat(reqVO.getSourcePurchaseInId()).isEqualTo(IN_ID);
        assertThat(reqVO.getItems()).hasSize(1);
        assertThat(reqVO.getItems().get(0).getBoqItemId()).isEqualTo(1L);
        assertThat(reqVO.getItems().get(0).getActualRemainCount()).isEqualByComparingTo("0");
        // 必须先核销旧结存，再让新批次入库
        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(
                stockAuxConsumeService, stockLedgerService);
        inOrder.verify(stockAuxConsumeService).createAuxConsume(any());
        inOrder.verify(stockLedgerService).post(any());
    }

    @Test
    void approve_clearBoqNotInPurchaseIn_throws() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0,
                new BigDecimal("1000.00"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(purchaseInItemMapper.selectListByInId(IN_ID)).thenReturn(List.of(buildItem()));
        when(purchaseInMapper.updateByIdAndStatus(eq(IN_ID),
                eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);

        assertThatThrownBy(() -> purchaseInService.updatePurchaseInStatus(
                IN_ID, ErpAuditStatus.APPROVE.getStatus(), List.of(999L)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants
                                .STOCK_AUX_CONSUME_ITEM_INVALID.getCode());
        verify(stockLedgerService, never()).post(any());
        verify(stockAuxConsumeService, never()).createAuxConsume(any());
    }

    @Test
    void reverse_writesSymmetricReversalWithOriginalVersion() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.APPROVE.getStatus(), 3,
                new BigDecimal("1000.00"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(purchaseInMapper.updateByIdAndStatus(eq(IN_ID),
                eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        stubOrderCountRecalculation();

        purchaseInService.updatePurchaseInStatus(IN_ID, ErpAuditStatus.PROCESS.getStatus());

        verify(stockLedgerService).reverse(any());
        // 反审核必须使用单据当前 postingVersion（审核时写入的版本），而非 nextVersion
        verify(projectCostService).reverseCost(DocumentBizTypeConstants.PURCHASE_IN, IN_ID, 3);
        verify(projectCostService, never()).addCost(any());
    }

    @Test
    void reapproveAfterPriceChange_writesNewVersionOrigin() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 1,
                new BigDecimal("1200.00"));
        stubApprove(purchaseIn);

        purchaseInService.updatePurchaseInStatus(IN_ID, ErpAuditStatus.APPROVE.getStatus());

        ArgumentCaptor<ProjectCostSaveReqVO> captor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).addCost(captor.capture());
        // 反审核后重审：v1 -> v2，写入全新版本原分录
        assertThat(captor.getValue().getPostingVersion()).isEqualTo(2);
        assertThat(captor.getValue().getAmount()).isEqualByComparingTo("1200.00");
    }

    @Test
    void approve_zeroTotalPrice_doesNotWriteCost() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0,
                BigDecimal.ZERO);
        stubApprove(purchaseIn);

        purchaseInService.updatePurchaseInStatus(IN_ID, ErpAuditStatus.APPROVE.getStatus());

        verify(stockLedgerService).post(any());
        verify(projectCostService, never()).addCost(any());
        verify(projectCostService, never()).addOffsetCost(any());
    }

    @Test
    void create_inheritsInvoiceTypeAndKeepsTaxInclusivePayable() {
        Long supplierId = 5L;
        ErpPurchaseOrderDO order = ErpPurchaseOrderDO.builder()
                .id(ORDER_ID).no("CGDD009").status(ErpAuditStatus.APPROVE.getStatus())
                .projectId(PROJECT_ID).contractId(0L).warehouseId(3L).supplierId(supplierId)
                .invoiceType(ErpInvoiceTypeEnum.SPECIAL.getType()).build();
        ErpPurchaseOrderItemDO orderItem = ErpPurchaseOrderItemDO.builder()
                .id(11L).boqItemId(1L).purchasePrice(new BigDecimal("100"))
                .count(new BigDecimal("10")).build();
        ErpBoqItemDO boqItem = ErpBoqItemDO.builder()
                .id(1L).itemCode("B001").itemName("钢管").unit("t").stockUnit("t").build();
        when(purchaseOrderService.validatePurchaseOrder(ORDER_ID)).thenReturn(order);
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, 3L))
                .thenReturn(new ErpProjectWarehouseDO());
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(ORDER_ID))
                .thenReturn(List.of(orderItem));
        when(boqItemService.validateStockItemForPurchaseB(1L, PROJECT_ID, 0L)).thenReturn(boqItem);
        when(boqItemService.resolveEffectiveStockUnit(boqItem)).thenReturn("t");
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK001");
        when(purchaseInMapper.insert(any(ErpPurchaseInDO.class))).thenAnswer(invocation -> {
            ErpPurchaseInDO purchaseIn = invocation.getArgument(0);
            purchaseIn.setId(IN_ID);
            return 1;
        });
        when(purchaseInMapper.selectListByOrderIdAndStatus(ORDER_ID,
                ErpAuditStatus.APPROVE.getStatus())).thenReturn(Collections.emptyList());
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(Collections.emptyList());
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(anyList()))
                .thenReturn(Collections.emptyMap());

        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWarehouseId(3L);
        reqVO.setOrderId(ORDER_ID);
        reqVO.setInTime(LocalDateTime.of(2026, 11, 21, 10, 0));
        reqVO.setDiscountPercent(BigDecimal.ZERO);
        ErpPurchaseInSaveReqVO.Item reqItem = new ErpPurchaseInSaveReqVO.Item();
        reqItem.setOrderItemId(11L);
        reqItem.setBoqItemId(1L);
        reqItem.setCount(new BigDecimal("2"));
        reqItem.setPurchasePrice(new BigDecimal("100"));
        reqItem.setTaxPercent(new BigDecimal("13"));
        reqVO.setItems(List.of(reqItem));

        Long id = purchaseInService.createPurchaseIn(reqVO);

        assertThat(id).isEqualTo(IN_ID);
        ArgumentCaptor<ErpPurchaseInDO> captor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).insert(captor.capture());
        ErpPurchaseInDO purchaseIn = captor.getValue();
        assertThat(purchaseIn.getOrderNo()).isEqualTo("CGDD009");
        assertThat(purchaseIn.getSupplierId()).isEqualTo(supplierId);
        // 发票类型为空时继承采购订单；专票未填发票号 → 待收票
        assertThat(purchaseIn.getInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.SPECIAL.getType());
        assertThat(purchaseIn.getInvoiceStatus()).isEqualTo(ErpInvoiceStatusEnum.UNRECEIVED.getStatus());
        // 应付仍为含税金额：200 未税 + 26 税额
        assertThat(purchaseIn.getTotalProductPrice()).isEqualByComparingTo("200");
        assertThat(purchaseIn.getTotalTaxPrice()).isEqualByComparingTo("26");
        assertThat(purchaseIn.getTotalPrice()).isEqualByComparingTo("226");
        verify(purchaseOrderService).updatePurchaseOrderInCount(eq(ORDER_ID), anyMap());
        verify(stockLedgerService, never()).post(any());
        verify(projectCostService, never()).addCost(any());
    }

    @Test
    void registerInvoice_approved_onlyTouchesInvoiceFields() {
        ErpPurchaseInDO purchaseIn = ErpPurchaseInDO.builder()
                .id(IN_ID).no("CGRK001").status(ErpAuditStatus.APPROVE.getStatus())
                .invoiceType(ErpInvoiceTypeEnum.SPECIAL.getType())
                .invoiceNo("").totalPrice(new BigDecimal("1000")).build();
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);

        ErpPurchaseInRegisterInvoiceReqVO reqVO = new ErpPurchaseInRegisterInvoiceReqVO();
        reqVO.setId(IN_ID);
        reqVO.setInvoiceType(ErpInvoiceTypeEnum.SPECIAL.getType());
        reqVO.setInvoiceStatus(ErpInvoiceStatusEnum.RECEIVED.getStatus());
        reqVO.setInvoiceNo(" FP001 ");
        reqVO.setInvoiceDate(LocalDate.of(2026, 11, 20));
        reqVO.setInvoiceFileUrl("https://example.com/fp.pdf");

        purchaseInService.registerPurchaseInInvoice(reqVO);

        ArgumentCaptor<ErpPurchaseInDO> captor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).updateById(captor.capture());
        ErpPurchaseInDO update = captor.getValue();
        assertThat(update.getInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.SPECIAL.getType());
        assertThat(update.getInvoiceStatus()).isEqualTo(ErpInvoiceStatusEnum.RECEIVED.getStatus());
        assertThat(update.getInvoiceNo()).isEqualTo("FP001");
        assertThat(update.getInvoiceDate()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(update.getInvoiceFileUrl()).isEqualTo("https://example.com/fp.pdf");
        // 库存、成本、金额字段不参与更新
        assertThat(update.getTotalPrice()).isNull();
        assertThat(update.getPaymentPrice()).isNull();
        verify(stockLedgerService, never()).post(any());
        verify(projectCostService, never()).addCost(any());
    }

    @Test
    void registerInvoice_unapproved_throws() {
        ErpPurchaseInDO purchaseIn = ErpPurchaseInDO.builder()
                .id(IN_ID).no("CGRK001").status(ErpAuditStatus.PROCESS.getStatus()).build();
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);

        ErpPurchaseInRegisterInvoiceReqVO reqVO = new ErpPurchaseInRegisterInvoiceReqVO();
        reqVO.setId(IN_ID);
        reqVO.setInvoiceNo("FP001");

        assertThatThrownBy(() -> purchaseInService.registerPurchaseInInvoice(reqVO))
                .isInstanceOf(ServiceException.class);
        verify(purchaseInMapper, never()).updateById((ErpPurchaseInDO) any());
    }

    @Test
    void summary_mapsAggregatedInvoiceAmounts() {
        ErpPurchaseInPageReqVO reqVO = new ErpPurchaseInPageReqVO();
        when(purchaseInMapper.selectInvoiceSummary(reqVO)).thenReturn(Map.of(
                "totalAmount", new BigDecimal("3000.00"),
                "deductibleTax", new BigDecimal("345.13"),
                "pendingInvoiceAmount", new BigDecimal("1200.00")));

        ErpPurchaseInInvoiceSummaryRespVO summary = purchaseInService.getPurchaseInInvoiceSummary(reqVO);

        assertThat(summary.getTotalAmount()).isEqualByComparingTo("3000.00");
        assertThat(summary.getDeductibleTax()).isEqualByComparingTo("345.13");
        assertThat(summary.getPendingInvoiceAmount()).isEqualByComparingTo("1200.00");
    }

    // ==================== helper ====================

    private void stubApprove(ErpPurchaseInDO purchaseIn) {
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(purchaseInItemMapper.selectListByInId(IN_ID)).thenReturn(List.of(buildItem()));
        when(purchaseInMapper.updateByIdAndStatus(eq(IN_ID),
                eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        stubOrderCountRecalculation();
    }

    private void stubOrderCountRecalculation() {
        when(purchaseInMapper.selectListByOrderIdAndStatus(ORDER_ID,
                ErpAuditStatus.APPROVE.getStatus())).thenReturn(Collections.emptyList());
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(Collections.emptyList());
        when(purchaseInItemMapper.selectOrderItemCountSumMapByInIds(anyList()))
                .thenReturn(Collections.emptyMap());
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(ORDER_ID))
                .thenReturn(Collections.emptyList());
    }

    private static ErpPurchaseInDO buildPurchaseIn(Integer status, Integer postingVersion,
                                                   BigDecimal totalPrice) {
        return ErpPurchaseInDO.builder()
                .id(IN_ID)
                .no("CGRK001")
                .status(status)
                .projectId(PROJECT_ID)
                .contractId(0L)
                .warehouseId(3L)
                .orderId(ORDER_ID)
                .arrivalDate(ARRIVAL_DATE)
                .inTime(LocalDateTime.of(2026, 11, 20, 10, 0))
                .postingVersion(postingVersion)
                .totalPrice(totalPrice)
                .paymentPrice(BigDecimal.ZERO)
                .build();
    }

    private static ErpPurchaseInItemDO buildItem() {
        return ErpPurchaseInItemDO.builder()
                .id(11L)
                .inId(IN_ID)
                .boqItemId(1L)
                .unit("t")
                .count(new BigDecimal("10"))
                .purchasePrice(new BigDecimal("100"))
                .totalPrice(new BigDecimal("1000"))
                .taxPrice(BigDecimal.ZERO)
                .build();
    }

}
