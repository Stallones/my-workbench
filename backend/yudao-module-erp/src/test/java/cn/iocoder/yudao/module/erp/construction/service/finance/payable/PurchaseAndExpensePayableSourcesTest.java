package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payable.PayableRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.payment.PaymentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseReturnDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpFinLoanService;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpProjectCostService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_LOAN_AMOUNT_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_PROJECT_REQUIRED_FOR_COST;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_PURCHASE_SUPPLIER_MISMATCH;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_SOURCE_NOT_PAYABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 采购入/退、借支、直接成本（税金/其他）及直通型 {@link PayableSource} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class PurchaseAndExpensePayableSourcesTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpPurchaseInDO.class);
        TableInfoHelper.initTableInfo(assistant, ErpPurchaseReturnDO.class);
    }

    private static final Long PAYMENT_ID = 800L;
    private static final Long SUPPLIER_ID = 99L;
    private static final LocalDate PAYMENT_DATE = LocalDate.of(2026, 11, 18);

    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ReimbursePurchaseAdvanceService purchaseAdvanceService;
    @Mock
    private ErpFinLoanService finLoanService;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private PaymentAllocationWriter allocationWriter;

    @Test
    void purchaseInSource_snapshotPostReverseAndPrivateAdvanceBehavior() {
        PurchaseInPayableSource source = new PurchaseInPayableSource(
                purchaseInMapper, purchaseAdvanceService, allocationWriter);

        ErpPurchaseInDO privateAdvance = ErpPurchaseInDO.builder()
                .id(11L).status(ErpAuditStatus.APPROVE.getStatus()).settlementMode("PRIVATE_ADVANCE")
                .totalPrice(new BigDecimal("1000")).paymentPrice(BigDecimal.ZERO).build();
        when(purchaseInMapper.selectById(11L)).thenReturn(privateAdvance);
        assertThatThrownBy(() -> source.resolveSnapshot(11L, new BigDecimal("100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_SOURCE_NOT_PAYABLE.getCode());

        ErpPurchaseInDO normal = ErpPurchaseInDO.builder()
                .id(10L).no("CGRK-10").status(ErpAuditStatus.APPROVE.getStatus())
                .supplierId(SUPPLIER_ID).projectId(1L).settlementMode("PAYABLE")
                .totalPrice(new BigDecimal("1000")).paymentPrice(new BigDecimal("100"))
                .inTime(LocalDateTime.of(2026, 11, 25, 10, 0)).build();
        when(purchaseInMapper.selectById(10L)).thenReturn(normal);
        PayableSourceSnapshot snapshot = source.resolveSnapshot(10L, new BigDecimal("400"));
        assertThat(snapshot.payableAmount()).isEqualByComparingTo("1000.000000");
        assertThat(snapshot.paidAmount()).isEqualByComparingTo("100.000000");
        assertThat(snapshot.supplierId()).isEqualTo(SUPPLIER_ID);

        PaymentSaveReqVO mismatchReq = new PaymentSaveReqVO();
        mismatchReq.setPayeeId(SUPPLIER_ID + 1);
        PaymentItemSaveReqVO reqItem = new PaymentItemSaveReqVO();
        reqItem.setBizId(10L);
        assertThatThrownBy(() -> source.validatePayeeOnDraft(mismatchReq, reqItem, snapshot))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PURCHASE_SUPPLIER_MISMATCH.getCode());

        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(PAYMENT_ID).payeeId(SUPPLIER_ID).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(1L).bizType("PURCHASE_IN").bizId(10L).amount(new BigDecimal("400")).build();
        when(purchaseInMapper.selectByIdForUpdate(10L)).thenReturn(normal);

        source.post(payment, item);
        ArgumentCaptor<ErpPurchaseInDO> updateCaptor = ArgumentCaptor.forClass(ErpPurchaseInDO.class);
        verify(purchaseInMapper).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getPaymentPrice()).isEqualByComparingTo("500.000000");
        verify(allocationWriter).writeExactAllocation(payment, item, 1L);

        normal.setPaymentPrice(new BigDecimal("400"));
        source.reverse(payment, item);
        verify(purchaseInMapper, org.mockito.Mockito.times(2)).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getPaymentPrice()).isEqualByComparingTo("0.000000");

        when(purchaseAdvanceService.resolvePendingTransfers(null))
                .thenReturn(Map.of(10L, new BigDecimal("150")));
        when(purchaseInMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(normal, privateAdvance));
        List<PayableRespVO> rows = source.loadPayableRows(null);
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getPaidAmount()).isEqualByComparingTo("550.000000");
        assertThat(rows.get(1).getSourceTypeName()).isEqualTo("采购入库（私户垫付）");
        assertThat(rows.get(1).getStatusName()).isEqualTo("待私户报销");

        Map<Long, BigDecimal> byProject = new LinkedHashMap<>();
        byProject.put(1L, BigDecimal.ZERO);
        source.accumulateUnpaidByProject(List.of(1L), byProject, new LinkedHashSet<>());
        assertThat(byProject.get(1L)).isEqualByComparingTo("450.000000");
    }

    @Test
    void purchaseReturnSource_postReverseAndUnpaidOffset() {
        PurchaseReturnPayableSource source = new PurchaseReturnPayableSource(
                purchaseReturnMapper, allocationWriter);
        ErpPurchaseReturnDO ret = ErpPurchaseReturnDO.builder()
                .id(20L).no("CTH-20").status(ErpAuditStatus.APPROVE.getStatus())
                .supplierId(SUPPLIER_ID).projectId(2L)
                .totalPrice(new BigDecimal("500")).refundPrice(BigDecimal.ZERO).build();
        when(purchaseReturnMapper.selectByIdForUpdate(20L)).thenReturn(ret);
        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(PAYMENT_ID).payeeId(SUPPLIER_ID).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(2L).bizType("PURCHASE_RETURN").bizId(20L).amount(new BigDecimal("-200")).build();

        source.post(payment, item);
        ArgumentCaptor<ErpPurchaseReturnDO> captor = ArgumentCaptor.forClass(ErpPurchaseReturnDO.class);
        verify(purchaseReturnMapper).updateById(captor.capture());
        assertThat(captor.getValue().getRefundPrice()).isEqualByComparingTo("200.000000");
        verify(allocationWriter).writeExactAllocation(payment, item, 2L);

        ret.setRefundPrice(new BigDecimal("200"));
        source.reverse(payment, item);
        verify(purchaseReturnMapper, org.mockito.Mockito.times(2)).updateById(captor.capture());
        assertThat(captor.getValue().getRefundPrice()).isEqualByComparingTo("0.000000");

        ret.setRefundPrice(new BigDecimal("100"));
        when(purchaseReturnMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(ret));
        Map<Long, BigDecimal> byProject = new LinkedHashMap<>();
        byProject.put(2L, new BigDecimal("1000"));
        source.accumulateUnpaidByProject(List.of(2L), byProject, new LinkedHashSet<>());
        assertThat(byProject.get(2L)).isEqualByComparingTo("600.000000");
    }

    @Test
    void loanSource_requiresExactMatchAndReverseCallsService() {
        LoanPayableSource source = new LoanPayableSource(finLoanService);
        when(finLoanService.validateLoanExists(30L)).thenReturn(
                ErpFinLoanDO.builder().id(30L).no("JZ-30").status(LoanStatusEnum.PENDING.getStatus())
                        .amount(new BigDecimal("1000")).build());

        assertThatThrownBy(() -> source.resolveSnapshot(30L, new BigDecimal("100")))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_LOAN_AMOUNT_MISMATCH.getCode());

        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(PAYMENT_ID).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(3L).bizType("LOAN").bizId(30L).amount(new BigDecimal("1000")).build();
        when(finLoanService.getLoanForUpdate(30L)).thenReturn(
                ErpFinLoanDO.builder().id(30L).status(LoanStatusEnum.PENDING.getStatus())
                        .amount(new BigDecimal("1000")).build());

        source.post(payment, item);
        verify(finLoanService).payLoanWithPayment(30L, PAYMENT_ID);

        source.reverse(payment, item);
        verify(finLoanService).reverseLoanPayment(30L, PAYMENT_ID);
    }

    @Test
    void directCostAndPassthroughSources_writeAndReverseCostsCorrectly() {
        DirectCostPayableSource taxSource = new DirectCostPayableSource(
                PaymentItemBizTypeEnum.TAX.getBizType(), CostTypeEnum.TAX.getCostType(),
                projectCostService, allocationWriter);

        ErpFinPaymentDO noProjectPayment = ErpFinPaymentDO.builder().id(PAYMENT_ID).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(9L).bizType("TAX").amount(new BigDecimal("50")).build();
        assertThatThrownBy(() -> taxSource.post(noProjectPayment, item))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_PROJECT_REQUIRED_FOR_COST.getCode());

        ErpFinPaymentDO payment = ErpFinPaymentDO.builder()
                .id(PAYMENT_ID).no("FK-1").projectId(1L).paymentDate(PAYMENT_DATE).build();
        taxSource.post(payment, item);
        taxSource.reverse(payment, item);

        InOrder ordered = inOrder(projectCostService, allocationWriter);
        ordered.verify(projectCostService).reactivateCost(DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, 9L);
        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor = ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        ordered.verify(projectCostService).addCost(costCaptor.capture());
        assertThat(costCaptor.getValue().getCostType()).isEqualTo("TAX");
        assertThat(costCaptor.getValue().getSourceItemId()).isEqualTo(9L);
        ordered.verify(allocationWriter).writeExactAllocation(payment, item, 1L);
        ordered.verify(projectCostService).reverseCostBySourceItem(DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, 9L);

        PassthroughPayableSource prepaySource = new PassthroughPayableSource("PREPAY");
        ErpFinPaymentItemDO prepayItem = ErpFinPaymentItemDO.builder()
                .id(10L).bizType("PREPAY").amount(new BigDecimal("200")).build();
        prepaySource.post(payment, prepayItem);
        prepaySource.reverse(payment, prepayItem);
        assertThat(prepayItem.getPayableAmount()).isEqualByComparingTo("200.000000");
        assertThat(prepayItem.getPaidAmount()).isEqualByComparingTo("0.000000");
        verifyNoMoreInteractions(projectCostService);
    }

}
