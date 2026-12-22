package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostOffsetSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockBatchItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockRecordDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockBatchMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.ErpStockRecordMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockSourceTypeEnum;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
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
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpPurchaseReturnServiceImpl} 成本过账单元测试
 *
 * 覆盖（Spike 2）：退货按原批次成本冲减 MATERIAL、退货价差单列 OTHER、反审核对称反冲两个 sourceType。
 */
@ExtendWith(MockitoExtension.class)
class ErpPurchaseReturnServiceImplTest {

    private static final Long RETURN_ID = 200L;
    private static final Long ORDER_ID = 9L;
    private static final Long PROJECT_ID = 7L;
    private static final Long IN_ID = 100L;
    private static final Long SOURCE_IN_ITEM_ID = 11L;
    private static final LocalDate RETURN_DATE = LocalDate.of(2026, 11, 21);
    private static final BigDecimal BATCH_COST = new BigDecimal("400.00");

    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ErpPurchaseReturnItemMapper purchaseReturnItemMapper;
    @Mock
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Mock
    private ErpStockBatchMapper stockBatchMapper;
    @Mock
    private ErpStockBatchItemMapper stockBatchItemMapper;
    @Mock
    private ErpStockRecordMapper stockRecordMapper;
    @Mock
    private ErpStockLedgerService stockLedgerService;
    @Mock
    private ErpPurchaseOrderService purchaseOrderService;
    @Mock
    private ErpProjectCostService projectCostService;

    @InjectMocks
    private ErpPurchaseReturnServiceImpl purchaseReturnService;

    @Test
    void approve_negativePriceDiff_writesMaterialOffsetAndOtherIncrease() {
        // 原批次成本 400，退货单金额 360：MATERIAL -400，价差 -40 记 OTHER 增加
        ErpPurchaseReturnDO purchaseReturn = stubApprove(new BigDecimal("360.00"));
        when(stockRecordMapper.selectListForReverse(
                ErpStockRecordBizTypeEnum.PURCHASE_RETURN.getType(), RETURN_ID, 1))
                .thenReturn(List.of(buildRecord("-200.00"), buildRecord("-200.00")));

        purchaseReturnService.updatePurchaseReturnStatus(RETURN_ID, ErpAuditStatus.APPROVE.getStatus());

        ArgumentCaptor<ProjectCostOffsetSaveReqVO> offsetCaptor =
                ArgumentCaptor.forClass(ProjectCostOffsetSaveReqVO.class);
        verify(projectCostService).addOffsetCost(offsetCaptor.capture());
        ProjectCostOffsetSaveReqVO material = offsetCaptor.getValue();
        assertThat(material.getProjectId()).isEqualTo(PROJECT_ID);
        assertThat(material.getCostType()).isEqualTo(CostTypeEnum.MATERIAL.getCostType());
        assertThat(material.getSourceType()).isEqualTo(DocumentBizTypeConstants.PURCHASE_RETURN);
        assertThat(material.getSourceId()).isEqualTo(RETURN_ID);
        assertThat(material.getSourceItemId()).isZero();
        assertThat(material.getPostingVersion()).isEqualTo(1);
        // 入参正数，落库由 addOffsetCost 转为负金额
        assertThat(material.getAmount()).isEqualByComparingTo("400.00");
        assertThat(material.getBusinessDate()).isEqualTo(RETURN_DATE);
        assertThat(material.getRemark()).isEqualTo("采购退货 CTH001");

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor =
                ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).addCost(costCaptor.capture());
        ProjectCostSaveReqVO diff = costCaptor.getValue();
        assertThat(diff.getCostType()).isEqualTo(CostTypeEnum.OTHER.getCostType());
        assertThat(diff.getSourceType()).isEqualTo(DocumentBizTypeConstants.PURCHASE_RETURN_DIFF);
        assertThat(diff.getSourceId()).isEqualTo(RETURN_ID);
        assertThat(diff.getPostingVersion()).isEqualTo(1);
        assertThat(diff.getAmount()).isEqualByComparingTo("40.00");
        assertThat(diff.getBusinessDate()).isEqualTo(RETURN_DATE);
    }

    @Test
    void approve_positivePriceDiff_writesBothAsOtherOffsets() {
        // 原批次成本 400，退货单金额 450：MATERIAL -400，价差 +50 记 OTHER 冲减
        ErpPurchaseReturnDO purchaseReturn = stubApprove(new BigDecimal("450.00"));
        when(stockRecordMapper.selectListForReverse(
                ErpStockRecordBizTypeEnum.PURCHASE_RETURN.getType(), RETURN_ID, 1))
                .thenReturn(List.of(buildRecord("-400.00")));

        purchaseReturnService.updatePurchaseReturnStatus(RETURN_ID, ErpAuditStatus.APPROVE.getStatus());

        ArgumentCaptor<ProjectCostOffsetSaveReqVO> captor =
                ArgumentCaptor.forClass(ProjectCostOffsetSaveReqVO.class);
        verify(projectCostService, times(2)).addOffsetCost(captor.capture());
        List<ProjectCostOffsetSaveReqVO> reqVOList = captor.getAllValues();
        assertThat(reqVOList.get(0).getCostType()).isEqualTo(CostTypeEnum.MATERIAL.getCostType());
        assertThat(reqVOList.get(0).getAmount()).isEqualByComparingTo("400.00");
        assertThat(reqVOList.get(1).getCostType()).isEqualTo(CostTypeEnum.OTHER.getCostType());
        assertThat(reqVOList.get(1).getSourceType())
                .isEqualTo(DocumentBizTypeConstants.PURCHASE_RETURN_DIFF);
        assertThat(reqVOList.get(1).getAmount()).isEqualByComparingTo("50.00");
        verify(projectCostService, never()).addCost(any());
    }

    @Test
    void reverse_reversesBothMaterialAndDiffWithOriginalVersion() {
        ErpPurchaseReturnDO purchaseReturn = buildPurchaseReturn(ErpAuditStatus.APPROVE.getStatus(),
                new BigDecimal("360.00"), 4);
        when(purchaseReturnMapper.selectByIdForUpdate(RETURN_ID)).thenReturn(purchaseReturn);
        when(purchaseReturnMapper.updateByIdAndStatus(eq(RETURN_ID),
                eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        stubOrderReturnCountRecalculation();

        purchaseReturnService.updatePurchaseReturnStatus(RETURN_ID, ErpAuditStatus.PROCESS.getStatus());

        verify(stockLedgerService).reverse(any());
        verify(projectCostService).reverseCost(
                DocumentBizTypeConstants.PURCHASE_RETURN, RETURN_ID, 4);
        verify(projectCostService).reverseCost(
                DocumentBizTypeConstants.PURCHASE_RETURN_DIFF, RETURN_ID, 4);
        verify(projectCostService, never()).addCost(any());
        verify(projectCostService, never()).addOffsetCost(any());
    }

    @Test
    void approve_zeroBatchCostAndZeroTotal_writesNoCost() {
        ErpPurchaseReturnDO purchaseReturn = stubApprove(BigDecimal.ZERO);
        when(stockRecordMapper.selectListForReverse(
                ErpStockRecordBizTypeEnum.PURCHASE_RETURN.getType(), RETURN_ID, 1))
                .thenReturn(Collections.emptyList());

        purchaseReturnService.updatePurchaseReturnStatus(RETURN_ID, ErpAuditStatus.APPROVE.getStatus());

        verify(projectCostService, never()).addOffsetCost(any());
        verify(projectCostService, never()).addCost(any());
    }

    @Test
    void delete_softDeletesItemsBeforeHeader() {
        ErpPurchaseReturnDO purchaseReturn = buildPurchaseReturn(
                ErpAuditStatus.PROCESS.getStatus(), BigDecimal.ZERO, 1);
        when(purchaseReturnMapper.selectByIds(List.of(RETURN_ID)))
                .thenReturn(List.of(purchaseReturn));

        purchaseReturnService.deletePurchaseReturn(List.of(RETURN_ID));

        InOrder inOrder = inOrder(purchaseReturnItemMapper, purchaseReturnMapper);
        inOrder.verify(purchaseReturnItemMapper).deleteByReturnId(RETURN_ID);
        inOrder.verify(purchaseReturnMapper).deleteById(RETURN_ID);
        verify(purchaseOrderService).updatePurchaseOrderReturnCount(eq(ORDER_ID), anyMap());
    }

    @Test
    void returnPurchaseReturnFromPayable_withPendingPayment_throws() {
        cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery query =
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery.class);
        org.springframework.test.util.ReflectionTestUtils.setField(purchaseReturnService, "paymentReservationQuery", query);
        ErpPurchaseReturnDO purchaseReturn = buildPurchaseReturn(ErpAuditStatus.APPROVE.getStatus(),
                new BigDecimal("400"), 1);
        when(purchaseReturnMapper.selectByIdForUpdate(RETURN_ID)).thenReturn(purchaseReturn);
        when(query.hasPendingPayment(DocumentBizTypeConstants.PURCHASE_RETURN, RETURN_ID)).thenReturn(true);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> purchaseReturnService.returnPurchaseReturnFromPayable(RETURN_ID, "退货量有误"))
                .isInstanceOf(cn.iocoder.yudao.framework.common.exception.ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_RETURN_PROCESS_FAIL_PENDING_PAYMENT.getCode());
    }

    // ==================== helper ====================

    private ErpPurchaseReturnDO stubApprove(BigDecimal totalPrice) {
        ErpPurchaseReturnDO purchaseReturn = buildPurchaseReturn(ErpAuditStatus.PROCESS.getStatus(),
                totalPrice, 0);
        when(purchaseReturnMapper.selectByIdForUpdate(RETURN_ID)).thenReturn(purchaseReturn);
        when(purchaseReturnItemMapper.selectListByReturnId(RETURN_ID))
                .thenReturn(List.of(buildReturnItem()));
        when(purchaseReturnMapper.updateByIdAndStatus(eq(RETURN_ID),
                eq(ErpAuditStatus.PROCESS.getStatus()), any())).thenReturn(1);
        // 80 流水扣减原入库批次
        ErpPurchaseInItemDO sourceItem = ErpPurchaseInItemDO.builder()
                .id(SOURCE_IN_ITEM_ID).inId(IN_ID).catalogId(1L).build();
        when(purchaseInItemMapper.selectById(SOURCE_IN_ITEM_ID)).thenReturn(sourceItem);
        when(stockBatchMapper.selectActiveBySource(
                ErpStockSourceTypeEnum.PURCHASE_IN.getType(), IN_ID))
                .thenReturn(ErpStockBatchDO.builder().id(5L).build());
        when(stockBatchItemMapper.selectByBatchIdAndItemKey(5L, "CATALOG", 1L))
                .thenReturn(ErpStockBatchItemDO.builder().id(6L).itemSource("CATALOG").itemId(1L).build());
        stubOrderReturnCountRecalculation();
        return purchaseReturn;
    }

    private void stubOrderReturnCountRecalculation() {
        when(purchaseReturnMapper.selectListByOrderId(ORDER_ID)).thenReturn(Collections.emptyList());
        when(purchaseReturnItemMapper.selectOrderItemCountSumMapByReturnIds(anyList()))
                .thenReturn(Collections.emptyMap());
    }

    private static ErpPurchaseReturnDO buildPurchaseReturn(Integer status, BigDecimal totalPrice,
                                                           Integer postingVersion) {
        return ErpPurchaseReturnDO.builder()
                .id(RETURN_ID)
                .no("CTH001")
                .status(status)
                .projectId(PROJECT_ID)
                .contractId(0L)
                .warehouseId(3L)
                .orderId(ORDER_ID)
                .returnTime(LocalDateTime.of(2026, 11, 21, 9, 0))
                .postingVersion(postingVersion)
                .totalPrice(totalPrice)
                .refundPrice(BigDecimal.ZERO)
                .build();
    }

    private static ErpPurchaseReturnItemDO buildReturnItem() {
        return ErpPurchaseReturnItemDO.builder()
                .id(21L)
                .returnId(RETURN_ID)
                .sourcePurchaseInItemId(SOURCE_IN_ITEM_ID)
                .catalogId(1L)
                .unit("t")
                .count(new BigDecimal("4"))
                .purchasePrice(new BigDecimal("100"))
                .totalPrice(new BigDecimal("400"))
                .taxPrice(BigDecimal.ZERO)
                .build();
    }

    private static ErpStockRecordDO buildRecord(String amountTaxIncl) {
        return ErpStockRecordDO.builder()
                .bizType(ErpStockRecordBizTypeEnum.PURCHASE_RETURN.getType())
                .bizId(RETURN_ID)
                .batchItemId(6L)
                .amountTaxIncl(new BigDecimal(amountTaxIncl))
                .build();
    }

}
