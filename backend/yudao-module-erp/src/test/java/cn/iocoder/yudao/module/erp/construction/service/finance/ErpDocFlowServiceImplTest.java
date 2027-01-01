package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow.DocFlowStepVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.docflow.DocFlowTraceRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAccountOpeningDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinMeasurementDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinOwnerReceiptDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceiptAllocationDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReceivableDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimbursePurchaseInDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinRetentionDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpPayrollDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinAccountOpeningMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinOwnerReceiptMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceiptAllocationMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReceivableMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimbursePurchaseInMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinRetentionMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpPayrollMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.machine.ErpMachineShiftMapper;
import cn.iocoder.yudao.module.erp.construction.enums.MeasurementStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.OwnerReceiptStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentItemBizTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PayrollStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.PurchaseSettlementModeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceiptAllocationStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableSourceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReceivableStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.RetentionTypeEnum;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseReturnMapper;
import cn.iocoder.yudao.module.erp.enums.ErpAuditStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * {@link ErpDocFlowServiceImpl} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpDocFlowServiceImplTest {

    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpFinReimbursePurchaseInMapper reimbursePurchaseInMapper;
    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpPurchaseReturnMapper purchaseReturnMapper;
    @Mock
    private ErpMachineShiftMapper machineShiftMapper;
    @Mock
    private ErpPayrollMapper payrollMapper;
    @Mock
    private ErpFinMeasurementMapper measurementMapper;
    @Mock
    private ErpFinReceivableMapper receivableMapper;
    @Mock
    private ErpFinRetentionMapper retentionMapper;
    @Mock
    private ErpFinPaymentMapper paymentMapper;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Mock
    private ErpFinOwnerReceiptMapper ownerReceiptMapper;
    @Mock
    private ErpFinReceiptAllocationMapper receiptAllocationMapper;
    @Mock
    private ErpFinAccountOpeningMapper accountOpeningMapper;

    @InjectMocks
    private ErpDocFlowServiceImpl docFlowService;

    @Test
    void getTrace_regularReimburseWithDraftPayment() {
        ErpFinReimburseDO reimburse = new ErpFinReimburseDO();
        reimburse.setId(10L);
        reimburse.setNo("BX20261201000001");
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setPayWithSalary(false);
        reimburse.setApprovedAmount(new BigDecimal("1200.00"));
        reimburse.setLoanOffsetAmount(BigDecimal.ZERO);
        reimburse.setPaidAmount(BigDecimal.ZERO);
        when(reimburseMapper.selectById(10L)).thenReturn(reimburse);
        when(reimbursePurchaseInMapper.selectListByReimburseId(10L)).thenReturn(Collections.emptyList());

        ErpFinPaymentItemDO paymentItem = new ErpFinPaymentItemDO();
        paymentItem.setId(100L);
        paymentItem.setPaymentId(20L);
        paymentItem.setBizType(PaymentItemBizTypeEnum.REIMBURSE.getBizType());
        paymentItem.setBizId(10L);
        paymentItem.setAmount(new BigDecimal("1200.00"));
        when(paymentItemMapper.selectListByBiz(PaymentItemBizTypeEnum.REIMBURSE.getBizType(), 10L))
                .thenReturn(List.of(paymentItem));

        ErpFinPaymentDO payment = new ErpFinPaymentDO();
        payment.setId(20L);
        payment.setNo("FK20261201000001");
        payment.setStatus(PaymentStatusEnum.DRAFT.getStatus());
        when(paymentMapper.selectBatchIds(Set.of(20L))).thenReturn(List.of(payment));

        DocFlowTraceRespVO trace = docFlowService.getTrace("REIMBURSE", 10L);

        assertThat(trace.getLineType()).isEqualTo("REIMBURSE_AP");
        assertThat(trace.getSteps()).extracting(DocFlowStepVO::getStageKey)
                .containsExactly("REIMBURSE", "PAYABLE", "CASH_PAYMENT", "FUND_LEDGER");
        DocFlowStepVO payableStep = trace.getSteps().get(1);
        assertThat(payableStep.getStatusLabel()).isEqualTo("待出纳确认");
        DocFlowStepVO cashStep = trace.getSteps().get(2);
        assertThat(cashStep.getState()).isEqualTo("ACTIVE");
        assertThat(cashStep.getSubDocs()).hasSize(1);
        assertThat(cashStep.getSubDocs().get(0).getDocNo()).isEqualTo("FK20261201000001");
        assertThat(cashStep.getSubDocs().get(0).getRoutePath()).isEqualTo("/erp/finance/cash-settlement");
        assertThat(trace.getSteps().get(3).getState()).isEqualTo("PENDING");
    }

    @Test
    void getTrace_reimbursePayWithSalary() {
        ErpFinReimburseDO reimburse = new ErpFinReimburseDO();
        reimburse.setId(11L);
        reimburse.setNo("BX20261201000002");
        reimburse.setStatus(ReimburseStatusEnum.APPROVED.getStatus());
        reimburse.setPayWithSalary(true);
        reimburse.setPayrollId(30L);
        reimburse.setApprovedAmount(new BigDecimal("500.00"));
        when(reimburseMapper.selectById(11L)).thenReturn(reimburse);
        when(reimbursePurchaseInMapper.selectListByReimburseId(11L)).thenReturn(Collections.emptyList());

        ErpPayrollDO payroll = new ErpPayrollDO();
        payroll.setId(30L);
        payroll.setNo("GZ20261201000001");
        payroll.setStatus(PayrollStatusEnum.CONFIRMED.getStatus());
        payroll.setTotalNetAmount(new BigDecimal("8500.00"));
        payroll.setPaidAmount(BigDecimal.ZERO);
        when(payrollMapper.selectById(30L)).thenReturn(payroll);
        when(paymentItemMapper.selectListByBiz(PaymentItemBizTypeEnum.PAYROLL.getBizType(), 30L))
                .thenReturn(Collections.emptyList());

        DocFlowTraceRespVO trace = docFlowService.getTrace("REIMBURSE", 11L);

        assertThat(trace.getLineType()).isEqualTo("REIMBURSE_SALARY");
        assertThat(trace.getSteps()).extracting(DocFlowStepVO::getStageKey)
                .containsExactly("REIMBURSE", "PAYROLL", "PAYABLE", "CASH_PAYMENT", "FUND_LEDGER");
        DocFlowStepVO payrollStep = trace.getSteps().get(1);
        assertThat(payrollStep.getDocNo()).isEqualTo("GZ20261201000001");
        assertThat(payrollStep.getRoutePath()).isEqualTo("/erp/finance/payable-hub?tab=payroll");
    }

    @Test
    void getTrace_privateAdvancePurchaseInWithLinkedReimburse() {
        ErpPurchaseInDO in = new ErpPurchaseInDO();
        in.setId(40L);
        in.setNo("CGRK20261201000001");
        in.setStatus(ErpAuditStatus.APPROVE.getStatus());
        in.setSettlementMode(PurchaseSettlementModeEnum.PRIVATE_ADVANCE.getMode());
        in.setAdvanceReimburseId(12L);
        in.setTotalPrice(new BigDecimal("3200.00"));
        when(purchaseInMapper.selectById(40L)).thenReturn(in);

        ErpFinReimburseDO reimburse = new ErpFinReimburseDO();
        reimburse.setId(12L);
        reimburse.setNo("BX20261201000003");
        reimburse.setStatus(ReimburseStatusEnum.DRAFT.getStatus());
        reimburse.setPayWithSalary(false);
        reimburse.setTotalAmount(new BigDecimal("3200.00"));
        when(reimburseMapper.selectById(12L)).thenReturn(reimburse);

        DocFlowTraceRespVO trace = docFlowService.getTrace("PURCHASE_IN", 40L);

        assertThat(trace.getLineType()).isEqualTo("PURCHASE_IN_PRIVATE_ADVANCE");
        assertThat(trace.getSteps()).extracting(DocFlowStepVO::getStageKey)
                .containsExactly("PURCHASE_IN", "REIMBURSE", "PAYABLE", "CASH_PAYMENT", "FUND_LEDGER");
        assertThat(trace.getSteps().get(0).getState()).isEqualTo("DONE");
        assertThat(trace.getSteps().get(1).getDocNo()).isEqualTo("BX20261201000003");
        assertThat(trace.getSteps().get(2).getStatusLabel()).isEqualTo("待审批入应付");
    }

    @Test
    void getTrace_payrollWithPartialAndPendingPayment() {
        ErpPayrollDO payroll = new ErpPayrollDO();
        payroll.setId(31L);
        payroll.setNo("GZ20261201000002");
        payroll.setStatus(PayrollStatusEnum.CONFIRMED.getStatus());
        payroll.setTotalNetAmount(new BigDecimal("10000.00"));
        payroll.setPaidAmount(new BigDecimal("4000.00"));
        when(payrollMapper.selectById(31L)).thenReturn(payroll);

        ErpFinPaymentItemDO postedItem = new ErpFinPaymentItemDO();
        postedItem.setPaymentId(21L);
        postedItem.setBizType(PaymentItemBizTypeEnum.PAYROLL.getBizType());
        postedItem.setBizId(31L);
        postedItem.setAmount(new BigDecimal("4000.00"));

        ErpFinPaymentItemDO draftItem = new ErpFinPaymentItemDO();
        draftItem.setPaymentId(22L);
        draftItem.setBizType(PaymentItemBizTypeEnum.PAYROLL.getBizType());
        draftItem.setBizId(31L);
        draftItem.setAmount(new BigDecimal("3000.00"));

        when(paymentItemMapper.selectListByBiz(PaymentItemBizTypeEnum.PAYROLL.getBizType(), 31L))
                .thenReturn(List.of(postedItem, draftItem));

        ErpFinPaymentDO postedPayment = new ErpFinPaymentDO();
        postedPayment.setId(21L);
        postedPayment.setNo("FK20261201000010");
        postedPayment.setStatus(PaymentStatusEnum.POSTED.getStatus());

        ErpFinPaymentDO draftPayment = new ErpFinPaymentDO();
        draftPayment.setId(22L);
        draftPayment.setNo("FK20261201000011");
        draftPayment.setStatus(PaymentStatusEnum.DRAFT.getStatus());

        when(paymentMapper.selectBatchIds(Set.of(21L, 22L)))
                .thenReturn(List.of(postedPayment, draftPayment));

        DocFlowTraceRespVO trace = docFlowService.getTrace("PAYROLL", 31L);

        assertThat(trace.getLineType()).isEqualTo("PAYROLL_AP");
        assertThat(trace.getSteps()).hasSize(4);
        DocFlowStepVO payableStep = trace.getSteps().get(1);
        assertThat(payableStep.getStatusLabel()).isEqualTo("部分付款");
        assertThat(payableStep.getAmountSummary()).contains("3000.00");
        DocFlowStepVO cashStep = trace.getSteps().get(2);
        assertThat(cashStep.getSubDocs()).hasSize(2);
        assertThat(cashStep.getStatusLabel()).isEqualTo("待出纳确认");
        DocFlowStepVO ledgerStep = trace.getSteps().get(3);
        assertThat(ledgerStep.getState()).isEqualTo("ACTIVE");
        assertThat(ledgerStep.getStatusLabel()).isEqualTo("部分过账");
    }

    @Test
    void getTrace_measurementToReceivableAndPostedReceiptWithRetention() {
        ErpFinMeasurementDO measurement = new ErpFinMeasurementDO();
        measurement.setId(50L);
        measurement.setNo("JL20261201000001");
        measurement.setContractId(5L);
        measurement.setStatus(MeasurementStatusEnum.APPROVED.getStatus());
        measurement.setNetAmount(new BigDecimal("95000.00"));
        measurement.setDeductRetentionAmount(new BigDecimal("5000.00"));
        measurement.setReceivableId(60L);
        when(measurementMapper.selectById(50L)).thenReturn(measurement);

        ErpFinRetentionDO retention = new ErpFinRetentionDO();
        retention.setId(70L);
        retention.setNo("ZBJ20261201000001");
        retention.setStatus(RetentionStatusEnum.ACCRUING.getStatus());
        retention.setBalanceAmount(new BigDecimal("5000.00"));
        when(retentionMapper.selectByContractIdAndType(5L, RetentionTypeEnum.QUALITY.getRetentionType()))
                .thenReturn(retention);

        ErpFinReceivableDO receivable = new ErpFinReceivableDO();
        receivable.setId(60L);
        receivable.setNo("YS20261201000001");
        receivable.setAmount(new BigDecimal("95000.00"));
        receivable.setReceivedAmount(new BigDecimal("95000.00"));
        receivable.setStatus(ReceivableStatusEnum.RECEIVED.getStatus());
        when(receivableMapper.selectById(60L)).thenReturn(receivable);

        ErpFinReceiptAllocationDO alloc = new ErpFinReceiptAllocationDO();
        alloc.setId(80L);
        alloc.setReceiptId(90L);
        alloc.setReceivableId(60L);
        alloc.setAmount(new BigDecimal("95000.00"));
        alloc.setStatus(ReceiptAllocationStatusEnum.NORMAL.getStatus());
        when(receiptAllocationMapper.selectListByReceivableId(60L)).thenReturn(List.of(alloc));

        ErpFinOwnerReceiptDO receipt = new ErpFinOwnerReceiptDO();
        receipt.setId(90L);
        receipt.setNo("SK20261201000001");
        receipt.setStatus(OwnerReceiptStatusEnum.POSTED.getStatus());
        when(ownerReceiptMapper.selectBatchIds(Set.of(90L))).thenReturn(List.of(receipt));

        DocFlowTraceRespVO trace = docFlowService.getTrace("MEASUREMENT", 50L);

        assertThat(trace.getLineType()).isEqualTo("MEASUREMENT_AR");
        assertThat(trace.getSteps()).extracting(DocFlowStepVO::getStageKey)
                .containsExactly("MEASUREMENT", "RECEIVABLE", "CASH_RECEIPT", "FUND_LEDGER");
        DocFlowStepVO receivableStep = trace.getSteps().get(1);
        assertThat(receivableStep.getDocNo()).isEqualTo("YS20261201000001");
        assertThat(receivableStep.getSubDocs()).hasSize(1);
        assertThat(receivableStep.getSubDocs().get(0).getRoutePath())
                .isEqualTo("/erp/finance/receivable-hub?tab=retention");
        DocFlowStepVO receiptStep = trace.getSteps().get(2);
        assertThat(receiptStep.getState()).isEqualTo("DONE");
        assertThat(receiptStep.getDocNo()).isEqualTo("SK20261201000001");
        assertThat(trace.getSteps().get(3).getState()).isEqualTo("DONE");
    }

    @Test
    void getTrace_paymentReverseTrace() {
        ErpFinPaymentDO payment = new ErpFinPaymentDO();
        payment.setId(25L);
        payment.setNo("FK20261201000025");
        payment.setStatus(PaymentStatusEnum.POSTED.getStatus());
        payment.setTotalAmount(new BigDecimal("6800.00"));
        when(paymentMapper.selectById(25L)).thenReturn(payment);

        ErpFinPaymentItemDO item1 = new ErpFinPaymentItemDO();
        item1.setPaymentId(25L);
        item1.setBizType(PaymentItemBizTypeEnum.PURCHASE_IN.getBizType());
        item1.setBizId(41L);
        item1.setBizNo("CGRK20261201000002");
        item1.setAmount(new BigDecimal("5000.00"));

        ErpFinPaymentItemDO item2 = new ErpFinPaymentItemDO();
        item2.setPaymentId(25L);
        item2.setBizType(PaymentItemBizTypeEnum.REIMBURSE.getBizType());
        item2.setBizId(13L);
        item2.setBizNo("BX20261201000004");
        item2.setAmount(new BigDecimal("1800.00"));

        when(paymentItemMapper.selectListByPaymentId(25L)).thenReturn(List.of(item1, item2));

        DocFlowTraceRespVO trace = docFlowService.getTrace("PAYMENT", 25L);

        assertThat(trace.getLineType()).isEqualTo("PAYMENT_REVERSE");
        assertThat(trace.getSteps()).extracting(DocFlowStepVO::getStageKey)
                .containsExactly("UPSTREAM_SOURCE", "PAYABLE", "CASH_PAYMENT", "FUND_LEDGER");
        DocFlowStepVO upstream = trace.getSteps().get(0);
        assertThat(upstream.getSubDocs()).hasSize(2);
        assertThat(upstream.getSubDocs().get(0).getRoutePath()).isEqualTo("/erp/purchase/in");
        assertThat(upstream.getSubDocs().get(1).getRoutePath()).isEqualTo("/erp/reimburse");
        assertThat(trace.getSteps().get(2).getState()).isEqualTo("DONE");
        assertThat(trace.getSteps().get(3).getState()).isEqualTo("DONE");
    }

    @Test
    void getTrace_missingOrUnknownDocReturnsEmptyGracefully() {
        DocFlowTraceRespVO nullIdTrace = docFlowService.getTrace("REIMBURSE", null);
        assertThat(nullIdTrace.getSteps()).isEmpty();

        DocFlowTraceRespVO unknownTrace = docFlowService.getTrace("UNKNOWN_TYPE", 1L);
        assertThat(unknownTrace.getSteps()).isEmpty();

        when(reimburseMapper.selectById(99999L)).thenReturn(null);
        DocFlowTraceRespVO missingTrace = docFlowService.getTrace("reimburse", 99999L);
        assertThat(missingTrace.getDocType()).isEqualTo("REIMBURSE");
        assertThat(missingTrace.getSteps()).isEmpty();
    }

    @Test
    void getTrace_reimburseWithUpstreamPurchaseInLink() {
        ErpFinReimburseDO reimburse = new ErpFinReimburseDO();
        reimburse.setId(15L);
        reimburse.setNo("BX20261201000015");
        reimburse.setStatus(ReimburseStatusEnum.DRAFT.getStatus());
        reimburse.setPayWithSalary(false);
        reimburse.setTotalAmount(new BigDecimal("2100.00"));
        when(reimburseMapper.selectById(15L)).thenReturn(reimburse);

        ErpFinReimbursePurchaseInDO link = new ErpFinReimbursePurchaseInDO();
        link.setReimburseId(15L);
        link.setPurchaseInId(45L);
        link.setAmount(new BigDecimal("2100.00"));
        when(reimbursePurchaseInMapper.selectListByReimburseId(15L)).thenReturn(List.of(link));

        ErpPurchaseInDO in = new ErpPurchaseInDO();
        in.setId(45L);
        in.setNo("CGRK20261201000045");
        in.setStatus(ErpAuditStatus.APPROVE.getStatus());
        when(purchaseInMapper.selectBatchIds(Set.of(45L))).thenReturn(List.of(in));

        DocFlowTraceRespVO trace = docFlowService.getTrace("REIMBURSE", 15L);

        assertThat(trace.getSteps()).extracting(DocFlowStepVO::getStageKey)
                .containsExactly("PURCHASE_IN", "REIMBURSE", "PAYABLE", "CASH_PAYMENT", "FUND_LEDGER");
        assertThat(trace.getSteps().get(0).getDocNo()).isEqualTo("CGRK20261201000045");
        assertThat(trace.getSteps().get(2).getStatusLabel()).isEqualTo("待审批入应付");
    }

    @Test
    void getTrace_payrollWithPartialUnconfirmedDraft_showsPartialPendingInsteadOfPartialPaid() {
        ErpPayrollDO payroll = new ErpPayrollDO();
        payroll.setId(32L);
        payroll.setNo("GZ20261212000001");
        payroll.setStatus(PayrollStatusEnum.CONFIRMED.getStatus());
        payroll.setTotalNetAmount(new BigDecimal("10000.00"));
        payroll.setPaidAmount(BigDecimal.ZERO);
        when(payrollMapper.selectById(32L)).thenReturn(payroll);

        ErpFinPaymentItemDO draftItem = new ErpFinPaymentItemDO();
        draftItem.setPaymentId(23L);
        draftItem.setBizType(PaymentItemBizTypeEnum.PAYROLL.getBizType());
        draftItem.setBizId(32L);
        draftItem.setAmount(new BigDecimal("3000.00"));
        when(paymentItemMapper.selectListByBiz(PaymentItemBizTypeEnum.PAYROLL.getBizType(), 32L))
                .thenReturn(List.of(draftItem));

        ErpFinPaymentDO draftPayment = new ErpFinPaymentDO();
        draftPayment.setId(23L);
        draftPayment.setNo("FK20261212000001");
        draftPayment.setStatus(PaymentStatusEnum.DRAFT.getStatus());
        when(paymentMapper.selectBatchIds(Set.of(23L))).thenReturn(List.of(draftPayment));

        DocFlowTraceRespVO trace = docFlowService.getTrace("PAYROLL", 32L);

        DocFlowStepVO payableStep = trace.getSteps().get(1);
        assertThat(payableStep.getStatusLabel()).isEqualTo("部分待确认");
        assertThat(payableStep.getAmountSummary()).contains("3000.00").contains("7000.00");
        DocFlowStepVO ledgerStep = trace.getSteps().get(3);
        assertThat(ledgerStep.getState()).isEqualTo("PENDING");
        assertThat(ledgerStep.getStatusLabel()).isEqualTo("待过账");
    }

    @Test
    void getTrace_payrollWithPostedPaymentBeforeOpeningDate_showsExcludedWarning() {
        ErpPayrollDO payroll = new ErpPayrollDO();
        payroll.setId(33L);
        payroll.setNo("GZ20261212000001");
        payroll.setStatus(PayrollStatusEnum.CONFIRMED.getStatus());
        payroll.setTotalNetAmount(new BigDecimal("10000.00"));
        payroll.setPaidAmount(new BigDecimal("4000.00"));
        when(payrollMapper.selectById(33L)).thenReturn(payroll);

        ErpFinPaymentItemDO postedItem = new ErpFinPaymentItemDO();
        postedItem.setPaymentId(24L);
        postedItem.setBizType(PaymentItemBizTypeEnum.PAYROLL.getBizType());
        postedItem.setBizId(33L);
        postedItem.setAmount(new BigDecimal("4000.00"));
        when(paymentItemMapper.selectListByBiz(PaymentItemBizTypeEnum.PAYROLL.getBizType(), 33L))
                .thenReturn(List.of(postedItem));

        ErpFinPaymentDO postedPayment = new ErpFinPaymentDO();
        postedPayment.setId(24L);
        postedPayment.setNo("FK20261212000002");
        postedPayment.setStatus(PaymentStatusEnum.POSTED.getStatus());
        postedPayment.setAccountId(9L);
        postedPayment.setPaymentDate(LocalDate.of(2026, 12, 12));
        when(paymentMapper.selectBatchIds(Set.of(24L))).thenReturn(List.of(postedPayment));
        when(accountOpeningMapper.selectByAccountId(9L)).thenReturn(
                ErpFinAccountOpeningDO.builder()
                        .accountId(9L)
                        .openingDate(LocalDate.of(2026, 12, 15))
                        .build());

        DocFlowTraceRespVO trace = docFlowService.getTrace("PAYROLL", 33L);

        DocFlowStepVO ledgerStep = trace.getSteps().get(3);
        assertThat(ledgerStep.getState()).isEqualTo("VOIDED");
        assertThat(ledgerStep.getStatusLabel()).isEqualTo("早于期初未入账");
        assertThat(ledgerStep.getStatusColor()).isEqualTo("error");
        assertThat(ledgerStep.getAmountSummary()).contains("4000.00");
        assertThat(ledgerStep.getRoutePath()).isEqualTo("/erp/finance/account-ledger");
    }

}
