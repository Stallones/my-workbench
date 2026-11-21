package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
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
