package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.PaymentStatusEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link DefaultPaymentReservationQuery} 单元测试：覆盖在途口径矩阵、有效付款批量查询与全库聚合。
 */
@ExtendWith(MockitoExtension.class)
class DefaultPaymentReservationQueryTest {

    @InjectMocks
    private DefaultPaymentReservationQuery query;

    @Mock
    private ErpFinPaymentMapper paymentMapper;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;

    @Test
    void hasPendingPayment_matchesOnlyDraftOrApproved() {
        when(paymentItemMapper.selectListByBiz(DocumentBizTypeConstants.REIMBURSE, 1L))
                .thenReturn(List.of(ErpFinPaymentItemDO.builder().paymentId(101L).build()));
        when(paymentMapper.selectBatchIds(Set.of(101L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(101L).status(PaymentStatusEnum.DRAFT.getStatus()).build()));
        assertThat(query.hasPendingPayment(DocumentBizTypeConstants.REIMBURSE, 1L)).isTrue();

        when(paymentMapper.selectBatchIds(Set.of(101L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(101L).status(PaymentStatusEnum.APPROVED.getStatus()).build()));
        assertThat(query.hasPendingPayment(DocumentBizTypeConstants.REIMBURSE, 1L)).isTrue();

        when(paymentMapper.selectBatchIds(Set.of(101L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(101L).status(PaymentStatusEnum.POSTED.getStatus()).build()));
        assertThat(query.hasPendingPayment(DocumentBizTypeConstants.REIMBURSE, 1L)).isFalse();

        when(paymentMapper.selectBatchIds(Set.of(101L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(101L).status(PaymentStatusEnum.FAILED.getStatus()).build()));
        assertThat(query.hasPendingPayment(DocumentBizTypeConstants.REIMBURSE, 1L)).isFalse();

        when(paymentMapper.selectBatchIds(Set.of(101L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(101L).status(PaymentStatusEnum.VOIDED.getStatus()).build()));
        assertThat(query.hasPendingPayment(DocumentBizTypeConstants.REIMBURSE, 1L)).isFalse();

        when(paymentItemMapper.selectListByBiz(DocumentBizTypeConstants.REIMBURSE, 2L))
                .thenReturn(Collections.emptyList());
        assertThat(query.hasPendingPayment(DocumentBizTypeConstants.REIMBURSE, 2L)).isFalse();
    }

    @Test
    void hasActivePayment_batchesLookupAndIncludesPosted() {
        when(paymentItemMapper.selectListByBiz(DocumentBizTypeConstants.MACHINE_SETTLEMENT, 10L))
                .thenReturn(List.of(
                        ErpFinPaymentItemDO.builder().paymentId(201L).build(),
                        ErpFinPaymentItemDO.builder().paymentId(202L).build()));
        when(paymentMapper.selectBatchIds(Set.of(201L, 202L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(201L).status(PaymentStatusEnum.FAILED.getStatus()).build(),
                ErpFinPaymentDO.builder().id(202L).status(PaymentStatusEnum.POSTED.getStatus()).build()));

        assertThat(query.hasActivePayment(DocumentBizTypeConstants.MACHINE_SETTLEMENT, 10L)).isTrue();
        verify(paymentMapper, times(1)).selectBatchIds(Set.of(201L, 202L));

        when(paymentMapper.selectBatchIds(Set.of(201L, 202L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(201L).status(PaymentStatusEnum.FAILED.getStatus()).build(),
                ErpFinPaymentDO.builder().id(202L).status(PaymentStatusEnum.VOIDED.getStatus()).build()));
        assertThat(query.hasActivePayment(DocumentBizTypeConstants.MACHINE_SETTLEMENT, 10L)).isFalse();
    }

    @Test
    void getPendingReservations_aggregatesDraftAndApprovedWithNoFallback() {
        when(paymentItemMapper.selectListByBizIds(DocumentBizTypeConstants.PAYROLL, Set.of(1L, 2L)))
                .thenReturn(List.of(
                        ErpFinPaymentItemDO.builder().id(1L).paymentId(10L).bizType("PAYROLL")
                                .bizId(1L).amount(new BigDecimal("100.00")).build(),
                        ErpFinPaymentItemDO.builder().id(2L).paymentId(11L).bizType("PAYROLL")
                                .bizId(1L).amount(new BigDecimal("50.00")).build(),
                        ErpFinPaymentItemDO.builder().id(3L).paymentId(12L).bizType("PAYROLL")
                                .bizId(2L).amount(new BigDecimal("80.00")).build()));
        when(paymentMapper.selectBatchIds(Set.of(10L, 11L, 12L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(10L).no("FK-10").status(PaymentStatusEnum.DRAFT.getStatus()).build(),
                ErpFinPaymentDO.builder().id(11L).no("").status(PaymentStatusEnum.APPROVED.getStatus()).build(),
                ErpFinPaymentDO.builder().id(12L).no("FK-12").status(PaymentStatusEnum.FAILED.getStatus()).build()));

        Map<Long, PendingPaymentReservation> map =
                query.getPendingReservations(DocumentBizTypeConstants.PAYROLL, Set.of(1L, 2L));
        assertThat(map).containsOnlyKeys(1L);
        PendingPaymentReservation res = map.get(1L);
        assertThat(res.absAmount()).isEqualByComparingTo("150.000000");
        assertThat(res.signedAmount()).isEqualByComparingTo("150.000000");
        assertThat(res.paymentNos()).containsExactly("FK-10", "#11");
    }

    @Test
    void getAllPendingReservations_preservesNegativePurchaseReturnAmounts() {
        when(paymentMapper.selectListPendingConfirm()).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(20L).no("FK-20").status(PaymentStatusEnum.DRAFT.getStatus()).build()));
        when(paymentItemMapper.selectListByPaymentIds(Set.of(20L))).thenReturn(List.of(
                ErpFinPaymentItemDO.builder().id(1L).paymentId(20L)
                        .bizType("PURCHASE_RETURN").bizId(5L).amount(new BigDecimal("-200")).build(),
                ErpFinPaymentItemDO.builder().id(2L).paymentId(20L)
                        .bizType("").bizId(6L).amount(new BigDecimal("10")).build()));

        Map<String, PendingPaymentReservation> map = query.getAllPendingReservations();
        assertThat(map).containsOnlyKeys("PURCHASE_RETURN:5");
        assertThat(map.get("PURCHASE_RETURN:5").signedAmount()).isEqualByComparingTo("-200.000000");
        assertThat(map.get("PURCHASE_RETURN:5").absAmount()).isEqualByComparingTo("200.000000");
        assertThat(map.get("PURCHASE_RETURN:5").paymentNos()).containsExactly("FK-20");
    }

    @Test
    void getPaymentRecords_includesFailedAndVoidedRecords() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        when(paymentItemMapper.selectListByBiz(DocumentBizTypeConstants.MACHINE_SETTLEMENT, 30L))
                .thenReturn(List.of(ErpFinPaymentItemDO.builder()
                        .id(1L).paymentId(300L).status(ErpFinPaymentItemMapper.STATUS_FAILED)
                        .amount(new BigDecimal("500")).failReason("账户冻结").build()));
        when(paymentMapper.selectBatchIds(Set.of(300L))).thenReturn(List.of(
                ErpFinPaymentDO.builder().id(300L).no("FK-300").paymentDate(date)
                        .status(PaymentStatusEnum.FAILED.getStatus()).build()));

        List<SourcePaymentRecord> records = query.getPaymentRecords(
                DocumentBizTypeConstants.MACHINE_SETTLEMENT, 30L);
        assertThat(records).singleElement().satisfies(record -> {
            assertThat(record.paymentId()).isEqualTo(300L);
            assertThat(record.paymentNo()).isEqualTo("FK-300");
            assertThat(record.paymentDate()).isEqualTo(date);
            assertThat(record.paymentStatus()).isEqualTo(PaymentStatusEnum.FAILED.getStatus());
            assertThat(record.itemStatus()).isEqualTo(ErpFinPaymentItemMapper.STATUS_FAILED);
            assertThat(record.amount()).isEqualByComparingTo("500.000000");
            assertThat(record.failReason()).isEqualTo("账户冻结");
        });
    }

}
