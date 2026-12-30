package cn.iocoder.yudao.module.erp.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectWarehouseDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectWarehouseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinInvoiceService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import cn.iocoder.yudao.module.erp.construction.service.finance.payable.ReimbursePurchaseAdvanceService;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInInvoiceSummaryRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInPageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInRegisterInvoiceReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.in.ErpPurchaseInSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseCatalogDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceStatusEnum;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpInvoiceTypeEnum;
import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockAuxConsumeService;
import cn.iocoder.yudao.module.erp.service.stock.ErpStockLedgerService;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpPreviousBStockRespVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.auxconsume.ErpStockAuxConsumeSaveReqVO;
import cn.iocoder.yudao.module.erp.enums.stock.ErpStockAuxConsumeOpTypeEnum;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.mockito.InOrder;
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

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_IN_INVOICE_STATUS_INVALID;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_IN_ITEM_IN_KEY_DUPLICATE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_IN_ORDER_ALREADY_EXISTS;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_IN_REFERENCED_BY_RETURN;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_NOT_APPROVE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_PROCESS_FAIL_EXISTS_IN;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_ORDER_PROCESS_FAIL_IN_APPROVED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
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

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpPurchaseInDO.class);
    }

    private static final Long IN_ID = 100L;
    private static final Long ORDER_ID = 9L;
    private static final Long PROJECT_ID = 7L;
    private static final LocalDate ARRIVAL_DATE = LocalDate.of(2026, 11, 20);

    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseInItemMapper purchaseInItemMapper;
    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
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
    private ErpPurchaseCatalogService purchaseCatalogService;
    @Mock
    private ErpProjectWarehouseMapper projectWarehouseMapper;
    @Mock
    private ErpStockAuxConsumeService stockAuxConsumeService;
    @Mock
    private ErpFinInvoiceService finInvoiceService;
    @Mock
    private ErpDocumentAttachmentService documentAttachmentService;
    @Mock
    private ReimbursePurchaseAdvanceService purchaseAdvanceService;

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
        verify(purchaseOrderService).validatePurchaseOrder(ORDER_ID);
        verify(stockLedgerService).post(any());
        verify(finInvoiceService).syncPurchaseInInvoice(purchaseIn);
    }

    @Test
    void approve_orderNotApproved_throws() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0,
                new BigDecimal("1000.00"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(purchaseOrderService.validatePurchaseOrder(ORDER_ID))
                .thenThrow(ServiceExceptionUtil.exception(PURCHASE_ORDER_NOT_APPROVE));

        assertThatThrownBy(() -> purchaseInService.updatePurchaseInStatus(
                IN_ID, ErpAuditStatus.APPROVE.getStatus()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_ORDER_NOT_APPROVE.getCode());
        verify(purchaseInMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockLedgerService, never()).post(any());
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
        assertThat(reqVO.getItems().get(0).getCatalogId()).isEqualTo(1L);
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
        verify(finInvoiceService).voidPurchaseInInvoice(IN_ID);
    }

    @Test
    void reverse_blockedWhenPurchaseReturnExists() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.APPROVE.getStatus(), 3,
                new BigDecimal("1000.00"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(purchaseReturnMapper.selectListByOrderId(ORDER_ID))
                .thenReturn(List.of(buildPurchaseReturn()));

        assertThatThrownBy(() -> purchaseInService.updatePurchaseInStatus(
                IN_ID, ErpAuditStatus.PROCESS.getStatus()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_IN_REFERENCED_BY_RETURN.getCode());
        verify(purchaseInMapper, never()).updateByIdAndStatus(any(), any(), any());
        verify(stockLedgerService, never()).reverse(any());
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
                .id(11L).catalogId(1L).purchasePrice(new BigDecimal("100"))
                .count(new BigDecimal("10")).build();
        ErpPurchaseCatalogDO catalog = new ErpPurchaseCatalogDO()
                .setId(1L).setCode("B001").setName("钢管").setUnit("t").setSpec("");
        when(purchaseOrderService.validatePurchaseOrder(ORDER_ID)).thenReturn(order);
        when(projectWarehouseMapper.selectByProjectIdAndWarehouseId(PROJECT_ID, 3L))
                .thenReturn(new ErpProjectWarehouseDO());
        when(purchaseOrderService.getPurchaseOrderItemListByOrderId(ORDER_ID))
                .thenReturn(List.of(orderItem));
        when(purchaseCatalogService.validatePurchaseCatalogUsable(1L)).thenReturn(catalog);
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
        reqItem.setCatalogId(1L);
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
        ArgumentCaptor<List<ErpPurchaseInItemDO>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(purchaseInItemMapper).insertBatch(itemsCaptor.capture());
        assertThat(itemsCaptor.getValue().get(0).getInKey()).isEqualTo("CGRK001-B001");
        verify(purchaseOrderService).updatePurchaseOrderInCount(eq(ORDER_ID), anyMap());
        verify(stockLedgerService, never()).post(any());
        verify(projectCostService, never()).addCost(any());
    }

    @Test
    void create_duplicateOrderPurchaseIn_rejected() {
        ErpPurchaseOrderDO order = ErpPurchaseOrderDO.builder()
                .id(ORDER_ID).no("CGDD009").status(ErpAuditStatus.APPROVE.getStatus())
                .projectId(PROJECT_ID).contractId(0L).warehouseId(3L).supplierId(5L).build();
        when(purchaseOrderService.validatePurchaseOrder(ORDER_ID)).thenReturn(order);
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(
                ErpPurchaseInDO.builder().id(88L).no("CGRK088").orderId(ORDER_ID).build()));

        ErpPurchaseInSaveReqVO reqVO = new ErpPurchaseInSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setWarehouseId(3L);
        reqVO.setOrderId(ORDER_ID);
        reqVO.setInTime(LocalDateTime.of(2026, 11, 21, 10, 0));

        assertThatThrownBy(() -> purchaseInService.createPurchaseIn(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_IN_ORDER_ALREADY_EXISTS.getCode());
        verify(purchaseInMapper, never()).insert(any(ErpPurchaseInDO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void createDraftFromApprovedOrder_creates1To1DraftWithInKey() {
        ErpPurchaseOrderDO order = ErpPurchaseOrderDO.builder()
                .id(ORDER_ID).no("CGDD009").status(ErpAuditStatus.APPROVE.getStatus())
                .projectId(PROJECT_ID).contractId(0L).warehouseId(3L).supplierId(5L)
                .accountId(6L).arrivalDate(ARRIVAL_DATE).truckNo("沪A12345")
                .discountPercent(BigDecimal.ZERO)
                .invoiceType(ErpInvoiceTypeEnum.SPECIAL.getType())
                .fileUrl("https://example.com/a.pdf").remark("订单备注").build();
        ErpPurchaseOrderItemDO item1 = ErpPurchaseOrderItemDO.builder()
                .id(11L).boqItemId(1L).itemCode("MAT01").itemName("钢管").unit("t")
                .purchasePrice(new BigDecimal("100")).count(new BigDecimal("2"))
                .totalPrice(new BigDecimal("200")).taxPercent(new BigDecimal("13"))
                .taxPrice(new BigDecimal("26")).build();
        ErpPurchaseOrderItemDO item2 = ErpPurchaseOrderItemDO.builder()
                .id(12L).catalogId(99L).itemCode("").itemName("辅材").unit("kg")
                .purchasePrice(new BigDecimal("10")).count(new BigDecimal("5"))
                .totalPrice(new BigDecimal("50")).taxPercent(BigDecimal.ZERO)
                .taxPrice(BigDecimal.ZERO).build();
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(Collections.emptyList());
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK001");
        when(purchaseInMapper.insert(any(ErpPurchaseInDO.class))).thenAnswer(invocation -> {
            ErpPurchaseInDO in = invocation.getArgument(0);
            in.setId(IN_ID);
            return 1;
        });

        Long inId = purchaseInService.createDraftFromApprovedOrder(order, List.of(item1, item2));

        assertThat(inId).isEqualTo(IN_ID);
        ArgumentCaptor<ErpPurchaseInDO> headerCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).insert(headerCaptor.capture());
        ErpPurchaseInDO draft = headerCaptor.getValue();
        assertThat(draft.getStatus()).isEqualTo(ErpAuditStatus.PROCESS.getStatus());
        assertThat(draft.getOrderId()).isEqualTo(ORDER_ID);
        assertThat(draft.getOrderNo()).isEqualTo("CGDD009");
        assertThat(draft.getInTime()).isEqualTo(ARRIVAL_DATE.atStartOfDay());
        assertThat(draft.getInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.SPECIAL.getType());
        assertThat(draft.getInvoiceStatus()).isEqualTo(ErpInvoiceStatusEnum.UNRECEIVED.getStatus());
        assertThat(draft.getPaymentPrice()).isEqualByComparingTo("0");
        assertThat(draft.getPostingVersion()).isZero();
        assertThat(draft.getTotalProductPrice()).isEqualByComparingTo("250");
        assertThat(draft.getTotalTaxPrice()).isEqualByComparingTo("26");
        assertThat(draft.getTotalPrice()).isEqualByComparingTo("276");

        ArgumentCaptor<List<ErpPurchaseInItemDO>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(purchaseInItemMapper).insertBatch(itemsCaptor.capture());
        assertThat(itemsCaptor.getValue()).hasSize(2);
        assertThat(itemsCaptor.getValue().get(0).getInId()).isEqualTo(IN_ID);
        assertThat(itemsCaptor.getValue().get(0).getOrderItemId()).isEqualTo(11L);
        assertThat(itemsCaptor.getValue().get(0).getInKey()).isEqualTo("CGRK001-MAT01");
        assertThat(itemsCaptor.getValue().get(1).getInKey()).isEqualTo("CGRK001-CAT99");
        verify(purchaseOrderService, never()).updatePurchaseOrderInCount(any(), anyMap());
    }

    @Test
    void createDraftFromApprovedOrder_nullAccountId_succeeds() {
        ErpPurchaseOrderDO order = ErpPurchaseOrderDO.builder()
                .id(ORDER_ID).no("CGDD010").status(ErpAuditStatus.APPROVE.getStatus())
                .projectId(PROJECT_ID).contractId(0L).warehouseId(3L).supplierId(5L)
                .accountId(null).invoiceType(ErpInvoiceTypeEnum.NONE.getType()).build();
        ErpPurchaseOrderItemDO item = ErpPurchaseOrderItemDO.builder()
                .id(11L).boqItemId(1L).itemCode("ZC0001").itemName("焊条").unit("kg")
                .purchasePrice(new BigDecimal("20")).count(new BigDecimal("30"))
                .totalPrice(new BigDecimal("600")).taxPercent(BigDecimal.ZERO)
                .taxPrice(BigDecimal.ZERO).build();
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(Collections.emptyList());
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK010");
        when(purchaseInMapper.insert(any(ErpPurchaseInDO.class))).thenAnswer(invocation -> {
            ErpPurchaseInDO in = invocation.getArgument(0);
            in.setId(IN_ID);
            return 1;
        });

        Long inId = purchaseInService.createDraftFromApprovedOrder(order, List.of(item));

        assertThat(inId).isEqualTo(IN_ID);
        ArgumentCaptor<ErpPurchaseInDO> captor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).insert(captor.capture());
        assertThat(captor.getValue().getAccountId()).isNull();
    }

    @Test
    void createDraftFromApprovedOrder_duplicateInKey_rejected() {
        ErpPurchaseOrderDO order = ErpPurchaseOrderDO.builder()
                .id(ORDER_ID).no("CGDD009").projectId(PROJECT_ID).warehouseId(3L).supplierId(5L).build();
        ErpPurchaseOrderItemDO item1 = ErpPurchaseOrderItemDO.builder()
                .id(11L).boqItemId(1L).itemCode("MAT01").count(BigDecimal.ONE).build();
        ErpPurchaseOrderItemDO item2 = ErpPurchaseOrderItemDO.builder()
                .id(12L).boqItemId(2L).itemCode("MAT01").count(BigDecimal.ONE).build();
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(Collections.emptyList());
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK001");

        assertThatThrownBy(() -> purchaseInService.createDraftFromApprovedOrder(order, List.of(item1, item2)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_IN_ITEM_IN_KEY_DUPLICATE.getCode());
        verify(purchaseInMapper, never()).insert(any(ErpPurchaseInDO.class));
    }

    @Test
    void deleteDraftByOrderIdOnOrderUnapprove_deletesDraftAndResetsInCount() {
        ErpPurchaseInDO draft = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0, new BigDecimal("1000"));
        draft.setInvoiceStatus(ErpInvoiceStatusEnum.UNRECEIVED.getStatus());
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(draft));

        purchaseInService.deleteDraftByOrderIdOnOrderUnapprove(ORDER_ID);

        verify(purchaseInItemMapper).deleteByInId(IN_ID);
        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN, IN_ID);
        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF, IN_ID);
        verify(purchaseInMapper).deleteById(IN_ID);
        verify(purchaseOrderService).updatePurchaseOrderInCount(ORDER_ID, Collections.emptyMap());
    }

    @Test
    void deleteDraftByOrderIdOnOrderUnapprove_approvedIn_rejected() {
        ErpPurchaseInDO approved = buildPurchaseIn(ErpAuditStatus.APPROVE.getStatus(), 1, new BigDecimal("1000"));
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(approved));

        assertThatThrownBy(() -> purchaseInService.deleteDraftByOrderIdOnOrderUnapprove(ORDER_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_ORDER_PROCESS_FAIL_IN_APPROVED.getCode());
        verify(purchaseInItemMapper, never()).deleteByInId(any());
        verify(purchaseInMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteDraftByOrderIdOnOrderUnapprove_receivedInvoice_rejected() {
        ErpPurchaseInDO draftWithInvoice = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0, new BigDecimal("1000"));
        draftWithInvoice.setInvoiceStatus(ErpInvoiceStatusEnum.RECEIVED.getStatus());
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(List.of(draftWithInvoice));

        assertThatThrownBy(() -> purchaseInService.deleteDraftByOrderIdOnOrderUnapprove(ORDER_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_ORDER_PROCESS_FAIL_EXISTS_IN.getCode());
        verify(purchaseInItemMapper, never()).deleteByInId(any());
        verify(purchaseInMapper, never()).deleteById(any(Long.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void registerInvoice_approved_onlyTouchesInvoiceFields() {
        ErpPurchaseInDO purchaseIn = ErpPurchaseInDO.builder()
                .id(IN_ID).no("CGRK001").status(ErpAuditStatus.APPROVE.getStatus())
                .invoiceType(ErpInvoiceTypeEnum.SPECIAL.getType())
                .invoiceNo("").totalPrice(new BigDecimal("1000")).build();
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        ErpPurchaseInDO reloaded = ErpPurchaseInDO.builder()
                .id(IN_ID).no("CGRK001").status(ErpAuditStatus.APPROVE.getStatus())
                .invoiceType(ErpInvoiceTypeEnum.SPECIAL.getType())
                .invoiceStatus(ErpInvoiceStatusEnum.RECEIVED.getStatus())
                .invoiceNo("FP001").build();
        when(purchaseInMapper.selectById(IN_ID)).thenReturn(reloaded);

        ErpPurchaseInRegisterInvoiceReqVO reqVO = new ErpPurchaseInRegisterInvoiceReqVO();
        reqVO.setId(IN_ID);
        reqVO.setInvoiceType(ErpInvoiceTypeEnum.SPECIAL.getType());
        reqVO.setInvoiceStatus(ErpInvoiceStatusEnum.RECEIVED.getStatus());
        reqVO.setInvoiceNo(" FP001 ");
        reqVO.setInvoiceDate(LocalDate.of(2026, 11, 20));
        reqVO.setInvoiceFileUrl("https://example.com/fp.pdf");

        purchaseInService.registerPurchaseInInvoice(reqVO);

        ArgumentCaptor<ErpPurchaseInDO> captor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).update(captor.capture(), any(LambdaUpdateWrapper.class));
        ErpPurchaseInDO update = captor.getValue();
        assertThat(update.getInvoiceType()).isEqualTo(ErpInvoiceTypeEnum.SPECIAL.getType());
        assertThat(update.getInvoiceStatus()).isEqualTo(ErpInvoiceStatusEnum.RECEIVED.getStatus());
        assertThat(update.getInvoiceNo()).isEqualTo("FP001");
        assertThat(update.getInvoiceDate()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(update.getInvoiceFileUrl()).isEqualTo("https://example.com/fp.pdf");
        // 库存、成本、金额字段不参与更新
        assertThat(update.getTotalPrice()).isNull();
        assertThat(update.getPaymentPrice()).isNull();
        verify(finInvoiceService).syncPurchaseInInvoice(reloaded);
        verify(stockLedgerService, never()).post(any());
        verify(projectCostService, never()).addCost(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void registerInvoice_unreceivedWithoutDate_clearsInvoiceDate() {
        ErpPurchaseInDO purchaseIn = ErpPurchaseInDO.builder()
                .id(IN_ID).no("CGRK001").status(ErpAuditStatus.APPROVE.getStatus())
                .invoiceType(ErpInvoiceTypeEnum.SPECIAL.getType())
                .invoiceStatus(ErpInvoiceStatusEnum.RECEIVED.getStatus())
                .invoiceNo("FP001").invoiceDate(LocalDate.of(2026, 11, 20))
                .totalPrice(new BigDecimal("1000")).build();
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        ErpPurchaseInDO reloaded = ErpPurchaseInDO.builder().id(IN_ID)
                .invoiceStatus(ErpInvoiceStatusEnum.UNRECEIVED.getStatus()).build();
        when(purchaseInMapper.selectById(IN_ID)).thenReturn(reloaded);

        ErpPurchaseInRegisterInvoiceReqVO reqVO = new ErpPurchaseInRegisterInvoiceReqVO();
        reqVO.setId(IN_ID);
        reqVO.setInvoiceType(ErpInvoiceTypeEnum.SPECIAL.getType());
        reqVO.setInvoiceStatus(ErpInvoiceStatusEnum.UNRECEIVED.getStatus());
        reqVO.setInvoiceNo("");
        reqVO.setInvoiceDate(null);

        purchaseInService.registerPurchaseInInvoice(reqVO);

        ArgumentCaptor<LambdaUpdateWrapper<ErpPurchaseInDO>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(purchaseInMapper).update(any(ErpPurchaseInDO.class), wrapperCaptor.capture());
        assertThat(wrapperCaptor.getValue().getSqlSet()).contains("invoice_date");
        verify(finInvoiceService).syncPurchaseInInvoice(reloaded);
    }

    @Test
    void registerInvoice_invoiceTypeWithNotRequiredStatus_throws() {
        ErpPurchaseInDO purchaseIn = ErpPurchaseInDO.builder()
                .id(IN_ID).no("CGRK001").status(ErpAuditStatus.APPROVE.getStatus())
                .invoiceType(ErpInvoiceTypeEnum.SPECIAL.getType()).build();
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);

        ErpPurchaseInRegisterInvoiceReqVO reqVO = new ErpPurchaseInRegisterInvoiceReqVO();
        reqVO.setId(IN_ID);
        reqVO.setInvoiceType(ErpInvoiceTypeEnum.SPECIAL.getType());
        reqVO.setInvoiceStatus(ErpInvoiceStatusEnum.NOT_REQUIRED.getStatus());

        assertThatThrownBy(() -> purchaseInService.registerPurchaseInInvoice(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_IN_INVOICE_STATUS_INVALID.getCode());
        verify(purchaseInMapper, never()).update(any(), any());
    }

    @Test
    void getPreviousBStock_deduplicatesDuplicateBoqItems() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0,
                new BigDecimal("1000"));
        when(purchaseInMapper.selectById(IN_ID)).thenReturn(purchaseIn);
        ErpPurchaseInItemDO item1 = buildItem();
        item1.setId(11L);
        ErpPurchaseInItemDO item2 = buildItem();
        item2.setId(12L);
        when(purchaseInItemMapper.selectListByInId(IN_ID)).thenReturn(List.of(item1, item2));
        when(stockLedgerService.getAvailable(PROJECT_ID, 3L, "B", "CATALOG", 1L))
                .thenReturn(new BigDecimal("5"));
        when(purchaseCatalogService.getPurchaseCatalog(1L))
                .thenReturn(new ErpPurchaseCatalogDO().setId(1L).setSpec("DN50"));

        List<ErpPreviousBStockRespVO> result = purchaseInService.getPreviousBStock(IN_ID);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getCatalogId()).isEqualTo(1L);
        assertThat(result.get(0).getSpec()).isEqualTo("DN50");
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

    @Test
    void returnPurchaseInToOrder_process_deletesDraftAndReopensOrder() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0, new BigDecimal("1000"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        stubOrderCountRecalculation();
        when(purchaseOrderService.getPurchaseOrder(ORDER_ID))
                .thenReturn(ErpPurchaseOrderDO.builder().id(ORDER_ID).status(ErpAuditStatus.APPROVE.getStatus()).build());

        purchaseInService.returnPurchaseInToOrder(IN_ID);

        verify(purchaseInItemMapper).deleteByInId(IN_ID);
        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN, IN_ID);
        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF, IN_ID);
        verify(purchaseInMapper).deleteById(IN_ID);
        verify(stockLedgerService, never()).reverse(any());
        verify(purchaseOrderService).updatePurchaseOrderStatus(ORDER_ID, ErpAuditStatus.PROCESS.getStatus());
    }

    @Test
    void returnPurchaseInToOrder_blockedWhenPurchaseReturnExists() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.APPROVE.getStatus(), 2,
                new BigDecimal("1000"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(purchaseReturnMapper.selectListByOrderId(ORDER_ID))
                .thenReturn(List.of(buildPurchaseReturn()));

        assertThatThrownBy(() -> purchaseInService.returnPurchaseInToOrder(IN_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_IN_REFERENCED_BY_RETURN.getCode());
        verify(stockLedgerService, never()).reverse(any());
        verify(purchaseInItemMapper, never()).deleteByInId(any());
        verify(purchaseInMapper, never()).deleteById(IN_ID);
    }

    @Test
    void deletePurchaseIn_softDeletesItemsBeforeHeader() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0,
                new BigDecimal("1000"));
        when(purchaseInMapper.selectByIds(List.of(IN_ID))).thenReturn(List.of(purchaseIn));
        stubOrderCountRecalculation();

        purchaseInService.deletePurchaseIn(List.of(IN_ID));

        InOrder inOrder = inOrder(purchaseInItemMapper, purchaseInMapper);
        inOrder.verify(purchaseInItemMapper).deleteByInId(IN_ID);
        inOrder.verify(purchaseInMapper).deleteById(IN_ID);
        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN, IN_ID);
        verify(documentAttachmentService).deleteByBiz(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF, IN_ID);
    }

    @Test
    void deletePurchaseIn_blockedWhenPurchaseReturnExists() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.PROCESS.getStatus(), 0,
                new BigDecimal("1000"));
        when(purchaseInMapper.selectByIds(List.of(IN_ID))).thenReturn(List.of(purchaseIn));
        when(purchaseReturnMapper.selectListByOrderId(ORDER_ID))
                .thenReturn(List.of(buildPurchaseReturn()));

        assertThatThrownBy(() -> purchaseInService.deletePurchaseIn(List.of(IN_ID)))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PURCHASE_IN_REFERENCED_BY_RETURN.getCode());
        verify(purchaseInItemMapper, never()).deleteByInId(any());
        verify(purchaseInMapper, never()).deleteById(IN_ID);
    }

    @Test
    void returnPurchaseInToOrder_approve_reversesAndReopensOrder() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.APPROVE.getStatus(), 2, new BigDecimal("1000"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(purchaseInItemMapper.selectListByInId(IN_ID)).thenReturn(List.of(buildItem()));
        when(purchaseInMapper.updateByIdAndStatus(eq(IN_ID),
                eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        stubOrderCountRecalculation();
        when(purchaseOrderService.getPurchaseOrder(ORDER_ID))
                .thenReturn(ErpPurchaseOrderDO.builder().id(ORDER_ID).status(ErpAuditStatus.APPROVE.getStatus()).build());

        purchaseInService.returnPurchaseInToOrder(IN_ID);

        verify(stockLedgerService).reverse(any());
        verify(projectCostService).reverseCost(DocumentBizTypeConstants.PURCHASE_IN, IN_ID, 2);
        verify(finInvoiceService).voidPurchaseInInvoice(IN_ID);
        verify(purchaseInItemMapper).deleteByInId(IN_ID);
        verify(purchaseInMapper).deleteById(IN_ID);
        verify(purchaseOrderService).updatePurchaseOrderStatus(ORDER_ID, ErpAuditStatus.PROCESS.getStatus());
    }

    @Test
    void returnPendingPurchaseInToOrder_approve_throwsMustUsePayable() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.APPROVE.getStatus(), 1, new BigDecimal("1000"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);

        assertThatThrownBy(() -> purchaseInService.returnPendingPurchaseInToOrder(IN_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYABLE_RETURN_MUST_USE_PAYABLE.getCode());
    }

    @Test
    void returnPurchaseInFromPayable_reversesToProcess() {
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.APPROVE.getStatus(), 2, new BigDecimal("1000"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(purchaseInItemMapper.selectListByInId(IN_ID)).thenReturn(List.of(buildItem()));
        when(purchaseInMapper.updateByIdAndStatus(eq(IN_ID),
                eq(ErpAuditStatus.APPROVE.getStatus()), any())).thenReturn(1);
        stubOrderCountRecalculation();

        purchaseInService.returnPurchaseInFromPayable(IN_ID, "单价待复核");

        verify(stockLedgerService).reverse(any());
        verify(projectCostService).reverseCost(DocumentBizTypeConstants.PURCHASE_IN, IN_ID, 2);
        verify(finInvoiceService).voidPurchaseInInvoice(IN_ID);
        verify(purchaseInMapper, never()).deleteById(IN_ID);
    }

    @Test
    void updatePurchaseInStatus_processWithPendingPayment_throws() {
        cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery query =
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.erp.construction.service.finance.payable.PaymentReservationQuery.class);
        org.springframework.test.util.ReflectionTestUtils.setField(purchaseInService, "paymentReservationQuery", query);
        ErpPurchaseInDO purchaseIn = buildPurchaseIn(ErpAuditStatus.APPROVE.getStatus(), 1, new BigDecimal("1000"));
        when(purchaseInMapper.selectByIdForUpdate(IN_ID)).thenReturn(purchaseIn);
        when(query.hasPendingPayment(DocumentBizTypeConstants.PURCHASE_IN, IN_ID)).thenReturn(true);

        assertThatThrownBy(() -> purchaseInService.updatePurchaseInStatus(IN_ID, ErpAuditStatus.PROCESS.getStatus()))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code",
                        cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.PURCHASE_IN_PROCESS_FAIL_PENDING_PAYMENT.getCode());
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

    @Test
    void createDraftFromApprovedOrder_propagatesExactDiscountPriceAndPaymentProofs() {
        ErpPurchaseOrderDO order = ErpPurchaseOrderDO.builder()
                .id(ORDER_ID).no("CGDD020").status(ErpAuditStatus.APPROVE.getStatus())
                .projectId(PROJECT_ID).contractId(0L).warehouseId(3L).supplierId(5L)
                .invoiceType(ErpInvoiceTypeEnum.NONE.getType())
                .discountPrice(new BigDecimal("38.50"))
                .discountPercent(new BigDecimal("3.11"))
                .build();
        ErpPurchaseOrderItemDO item = ErpPurchaseOrderItemDO.builder()
                .id(11L).catalogId(1L).itemCode("MAT01").itemName("水阀").unit("个")
                .purchasePrice(new BigDecimal("1238.50")).count(BigDecimal.ONE)
                .totalPrice(new BigDecimal("1238.50")).taxPercent(BigDecimal.ZERO)
                .taxPrice(BigDecimal.ZERO).build();
        when(purchaseInMapper.selectListByOrderId(ORDER_ID)).thenReturn(Collections.emptyList());
        when(noRedisDAO.generate(ErpNoRedisDAO.PURCHASE_IN_NO_PREFIX)).thenReturn("CGRK020");
        when(documentAttachmentService.listUrlsByBiz(DocumentBizTypeConstants.PURCHASE_ORDER, ORDER_ID))
                .thenReturn(List.of("https://oss.example.com/receipt.png"));
        when(documentAttachmentService.listUrlsByBiz(DocumentBizTypeConstants.PURCHASE_ORDER_PAYMENT_PROOF, ORDER_ID))
                .thenReturn(List.of("https://oss.example.com/pay.png"));
        when(purchaseInMapper.insert(any(ErpPurchaseInDO.class))).thenAnswer(invocation -> {
            ErpPurchaseInDO in = invocation.getArgument(0);
            in.setId(IN_ID);
            return 1;
        });

        Long inId = purchaseInService.createDraftFromApprovedOrder(order, List.of(item));

        assertThat(inId).isEqualTo(IN_ID);
        ArgumentCaptor<ErpPurchaseInDO> captor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).insert(captor.capture());
        assertThat(captor.getValue().getDiscountPrice()).isEqualByComparingTo("38.50");
        assertThat(captor.getValue().getTotalPrice()).isEqualByComparingTo("1200.00");
        verify(documentAttachmentService).replaceAll(eq(DocumentBizTypeConstants.PURCHASE_IN),
                eq(IN_ID), anyList());
        verify(documentAttachmentService).replaceAll(eq(DocumentBizTypeConstants.PURCHASE_IN_PAYMENT_PROOF),
                eq(IN_ID), anyList());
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
                .catalogId(1L)
                .unit("t")
                .count(new BigDecimal("10"))
                .purchasePrice(new BigDecimal("100"))
                .totalPrice(new BigDecimal("1000"))
                .taxPrice(BigDecimal.ZERO)
                .build();
    }

    private static ErpPurchaseReturnDO buildPurchaseReturn() {
        return ErpPurchaseReturnDO.builder()
                .id(200L)
                .no("CGTH001")
                .orderId(ORDER_ID)
                .build();
    }

}
